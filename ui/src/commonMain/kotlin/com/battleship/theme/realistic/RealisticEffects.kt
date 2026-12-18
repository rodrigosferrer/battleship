package com.battleship.theme.realistic

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.battleship.rememberReducedMotion
import com.battleship.res.*
import com.battleship.theme.BattleOutcome
import com.battleship.theme.ShotOutcome
import com.battleship.theme.SpecialKind
import org.jetbrains.compose.resources.DrawableResource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import com.battleship.theme.realistic.RealisticPalette as P

/*
 * Efectos del tema Realista, vistos desde el avión como el resto del tablero. Siguen las reglas
 * de los efectos de Naval:
 * - Sin pointerInput ni clickable: el toque atraviesa el efecto hacia el tablero.
 * - Duración fija; onFinished se llama una sola vez, al terminar la animación.
 * - Las partículas son fijas (semillas constantes): cada reproducción es idéntica.
 * - El tema nunca llama al audio ni al vibrador.
 *
 * Los efectos de tiro se miden en celdas (u = lado del área / 3) y nada pasa de REACH celdas
 * desde el centro. El núcleo de cada efecto queda dentro de su celda: en una salva de tiros
 * contiguos se sigue viendo un resultado por celda. Al terminar, el efecto ya es transparente y
 * debajo queda la casilla con su estado final: el agua, el fuego o el casco hundido.
 *
 * Las fotos (explosión, columna de agua, fuego y humo) se mueven con escala, giro y opacidad.
 */

internal const val MISS_MS = 1_000
internal const val HIT_MS = 1_400
// El juego muestra el efecto 280 ms después del tiro y pasa al fin de partida a los 2600 ms:
// el hundido (el tiro que gana) tiene que terminar antes, con margen.
internal const val SUNK_MS = 2_000
// Un tiro especial no dura más que el hundido, el tiro más largo.
internal const val SPECIAL_MS = 1_600
internal const val VICTORY_MS = 2_600
internal const val DEFEAT_MS = 2_600

// Con movimiento reducido, cada efecto es un cuadro quieto que se apaga en este tiempo.
private const val STILL_MS = 900

/** Alcance máximo de un efecto de tiro, en celdas desde el centro de la celda impactada. */
private const val REACH = 1.42f

/** Las imágenes que sólo usan los efectos. El fuego y el humo son marcas de casilla. */
internal enum class FxImage { Blast, Column }

internal val effectImages: Map<FxImage, DrawableResource> = mapOf(
    FxImage.Blast to Res.drawable.realistic_fx_blast,
    FxImage.Column to Res.drawable.realistic_fx_column,
)

private class Particle(val angle: Float, val distance: Float, val size: Float, val delay: Float, val spin: Float)

private fun particles(seed: Int, count: Int): List<Particle> {
    val random = Random(seed)
    return List(count) { i ->
        Particle(
            angle = (i + random.nextFloat() * .8f) / count * 2 * PI.toFloat(),
            distance = random.nextFloat(),
            size = .6f + random.nextFloat() * .4f,
            delay = random.nextFloat(),
            spin = random.nextFloat() * 2 - 1,
        )
    }
}

private fun phase(t: Float, start: Float, end: Float) = ((t - start) / (end - start)).coerceIn(0f, 1f)
private fun easeOut(x: Float) = 1 - (1 - x).pow(3)
private fun bump(x: Float) = sin(x * PI.toFloat()).coerceAtLeast(0f)
private fun dir(angle: Float) = Offset(cos(angle), sin(angle))

/** Sube en [rise] y baja hasta 0 entre [fade] y [end]. */
private fun envelope(t: Float, rise: Float, fade: Float, end: Float) = phase(t, 0f, rise) * (1 - phase(t, fade, end))

/** Medida proporcional a la celda, con un mínimo en dp para que no desaparezca en celdas chicas. */
private fun DrawScope.px(u: Float, k: Float, minDp: Float) = max(u * k, minDp.dp.toPx())

@Composable
private fun TimedEffect(
    durationMillis: Int,
    still: Float,
    modifier: Modifier,
    onFinished: () -> Unit,
    draw: DrawScope.(t: Float) -> Unit,
) {
    val reduced = rememberReducedMotion()
    val progress = remember { Animatable(0f) }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(if (reduced) STILL_MS else durationMillis, easing = LinearEasing))
        finish()
    }
    Spacer(modifier.graphicsLayer().drawBehind {
        val t = progress.value
        // Red de seguridad: el efecto nunca pinta fuera de su área.
        clipRect {
            if (reduced) {
                // El cuadro más claro del efecto, quieto, que se apaga al final.
                val alpha = 1 - phase(t, .6f, 1f)
                if (alpha > 0f) {
                    drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { this.alpha = alpha })
                    draw(still)
                    drawContext.canvas.restore()
                }
            } else {
                draw(t)
            }
        }
    })
}

/** Una foto del tema centrada en [at], de [side] píxeles de lado, girada [degrees]. */
private fun DrawScope.photo(key: Any, at: Offset, side: Float, alpha: Float, degrees: Float = 0f) {
    if (alpha <= 0f || side < 1f) return
    val image = image(key, side) ?: return
    val whole = side.roundToInt()
    rotate(degrees, at) {
        drawImage(
            image,
            dstOffset = IntOffset((at.x - side / 2).roundToInt(), (at.y - side / 2).roundToInt()),
            dstSize = IntSize(whole, whole),
            alpha = alpha.coerceIn(0f, 1f),
            filterQuality = FilterQuality.Low,
        )
    }
}

internal fun shotDuration(outcome: ShotOutcome) = when (outcome) {
    ShotOutcome.Miss -> MISS_MS
    ShotOutcome.Hit -> HIT_MS
    ShotOutcome.Sunk -> SUNK_MS
}

/** El cuadro que se muestra quieto con movimiento reducido. */
private fun stillFrame(outcome: ShotOutcome) = when (outcome) {
    ShotOutcome.Miss -> .3f
    ShotOutcome.Hit -> .3f
    ShotOutcome.Sunk -> .35f
}

/**
 * Un cuadro del efecto de tiro en el progreso [t] (0 a 1), sobre el área de 3×3 celdas que
 * ocupa el DrawScope. Lo usan la animación y el arnés de capturas.
 */
internal fun DrawScope.drawRealisticShotFrame(outcome: ShotOutcome, t: Float) {
    val u = size.minDimension / 3
    when (outcome) {
        ShotOutcome.Miss -> waterColumn(t, u)
        ShotOutcome.Hit -> explosion(t, u, big = false)
        ShotOutcome.Sunk -> sinking(t, u)
    }
}

@Composable
internal fun RealisticShotEffect(outcome: ShotOutcome, modifier: Modifier, onFinished: () -> Unit) {
    TimedEffect(shotDuration(outcome), stillFrame(outcome), modifier, onFinished) { t -> drawRealisticShotFrame(outcome, t) }
}

// ---------------------------------------------------------------- agua

private val sprayDrops = particles(11, 14)

/**
 * Columna de agua vista desde arriba: sube blanca, se abre en una corona de espuma, las gotas caen
 * alrededor y queda un anillo que se ensancha. Sólo tonos fríos: nunca se confunde con fuego.
 */
private fun DrawScope.waterColumn(t: Float, u: Float) {
    val c = center
    // La sombra de la columna en el agua.
    val rise = easeOut(phase(t, 0f, .35f))
    val body = envelope(t, .08f, .45f, 1f)
    drawCircle(P.Deep, u * (.2f + .45f * rise), c + Offset(u * .12f, u * .14f), alpha = body * .45f)
    photo(FxImage.Column, c, u * (.35f + 1.25f * rise), body, degrees = 25f + 30f * t)
    // Anillos de la ola que abre la columna al caer.
    for (i in 0..1) {
        val x = phase(t, .25f + i * .18f, .95f)
        if (x > 0f && x < 1f) {
            drawCircle(P.Foam, u * (.5f + .85f * easeOut(x)), c, alpha = (1 - x) * .55f, style = Stroke(px(u, .05f, 1f)))
        }
    }
    // Gotas que vuelven a caer alrededor.
    sprayDrops.forEach { p ->
        val x = phase(t, .15f + p.delay * .15f, .6f + p.delay * .25f)
        if (x > 0f && x < 1f) {
            val reach = u * (.35f + .85f * p.distance) * easeOut(x)
            drawCircle(P.Foam, px(u, .05f * p.size, 1f), c + dir(p.angle) * reach, alpha = (1 - x) * .9f)
        }
    }
}

// ---------------------------------------------------------------- fuego

private val hitSparks = particles(23, 12)
private val hitSmoke = particles(29, 4)
private val sunkSparks = particles(31, 16)
private val sunkSmoke = particles(37, 6)
private val sunkBubbles = particles(41, 14)

/** El viento lleva el humo hacia arriba a la derecha, igual en todo el tablero. */
private val WIND = Offset(.75f, -.65f)

/**
 * Explosión con fuego y humo: un destello, la bola de fuego que se abre, chispas, el fuego que queda
 * en la casilla y el humo que se lleva el viento. [big] es la del hundido: más grande y más larga.
 */
private fun DrawScope.explosion(t: Float, u: Float, big: Boolean) {
    val c = center
    val scale = if (big) 1.25f else 1f
    val sparks = if (big) sunkSparks else hitSparks
    val smoke = if (big) sunkSmoke else hitSmoke
    // Humo, debajo del fuego.
    smoke.forEachIndexed { i, p ->
        val x = phase(t, .12f + p.delay * .15f, 1f)
        if (x > 0f && x < 1f) {
            val drift = (WIND * (.15f + .35f * p.distance) + dir(p.angle) * .1f) * u * easeOut(x) * scale
            val side = u * (.6f + .5f * x) * scale
            photo(Mark.Smoke, c + drift, side, bump(x) * .85f, degrees = i * 70f + p.spin * 40f * x)
        }
    }
    // Fuego que queda en la casilla.
    val burn = envelope(t, .3f, .55f, 1f)
    val flicker = 1 + .08f * sin(t * 40f)
    photo(Mark.Fire, c, u * .95f * flicker, burn)
    // Destello.
    val flash = 1 - phase(t, 0f, .12f)
    if (flash > 0f) {
        drawCircle(
            Brush.radialGradient(listOf(P.Flash, P.Flame.copy(alpha = .6f), Color.Transparent), c, u * .9f * scale),
            u * .9f * scale, c, alpha = flash,
        )
    }
    // Bola de fuego.
    val blast = phase(t, 0f, .35f)
    photo(FxImage.Blast, c, u * (.4f + 1.5f * easeOut(blast)) * scale, 1 - phase(t, .2f, .5f), degrees = 140f * blast)
    // Chispas y esquirlas.
    sparks.forEach { p ->
        val x = phase(t, p.delay * .08f, .45f + p.delay * .1f)
        if (x > 0f && x < 1f) {
            val at = c + dir(p.angle) * (u * (.3f + .8f * p.distance) * easeOut(x) * scale)
            drawCircle(P.Flame, px(u, .04f * p.size, 1f), at, alpha = 1 - x)
        }
    }
}

/**
 * Hundido: una explosión grande, otra menor un instante después, y el agua que se cierra sobre el
 * casco: el mar oscurece la casilla, una mancha de petróleo se abre, el remolino gira y suben
 * burbujas. Al final todo se aclara y queda el casco hundido de la casilla.
 */
private fun DrawScope.sinking(t: Float, u: Float) {
    val c = center
    val under = phase(t, .4f, 1f)
    // El mar que se cierra sobre la casilla.
    val veil = bump(under) * .6f
    if (veil > 0f) {
        drawRect(P.Deep, c - Offset(u / 2, u / 2), Size(u, u), alpha = veil)
        drawCircle(
            Brush.radialGradient(listOf(P.Oil, P.Oil.copy(alpha = 0f)), c, u * (.3f + .6f * easeOut(under))),
            u * (.3f + .6f * easeOut(under)), c, alpha = bump(under) * .7f,
        )
        // Remolino: dos arcos de espuma que giran y se cierran.
        val r = u * (.45f - .25f * under)
        for (i in 0..1) {
            drawArc(
                P.Foam, startAngle = i * 180f + under * 540f, sweepAngle = 110f, useCenter = false,
                topLeft = c - Offset(r, r), size = Size(r * 2, r * 2), alpha = bump(under) * .7f,
                style = Stroke(px(u, .04f, 1f)),
            )
        }
        sunkBubbles.forEach { p ->
            val x = phase(under, p.delay * .6f, p.delay * .6f + .35f)
            if (x > 0f && x < 1f) {
                val at = c + dir(p.angle) * (u * .42f * p.distance)
                drawCircle(P.Foam, px(u, .035f * p.size, 1f) * (.6f + x), at, alpha = bump(x) * .8f, style = Stroke(1.dp.toPx()))
            }
        }
    }
    explosion(phase(t, 0f, .75f), u, big = true)
    // La segunda explosión, la del pañol.
    val second = phase(t, .16f, .5f)
    if (second > 0f && second < 1f) {
        photo(FxImage.Blast, c + Offset(u * .12f, -u * .1f), u * (.3f + 1.1f * easeOut(second)), 1 - phase(second, .4f, 1f), degrees = -60f - 90f * second)
    }
}

// ---------------------------------------------------------------- tiros especiales

/** El cuadro que se muestra quieto con movimiento reducido. */
private const val SPECIAL_STILL = .45f

/**
 * Sonar: la pantalla verde de un ASDIC con el barrido que da una vuelta y el pulso que se abre.
 * Bomba: la sombra de un bombardero cruza el cuadrado, la bomba cae al centro y la onda llega a la
 * cruz de cinco celdas, mientras cada celda muestra su propio tiro.
 */
internal fun DrawScope.drawRealisticSpecialFrame(kind: SpecialKind, t: Float) {
    val u = size.minDimension / 3
    when (kind) {
        SpecialKind.Sonar -> asdic(t, u)
        SpecialKind.Bomb -> bombRun(t, u)
    }
}

@Composable
internal fun RealisticSpecialEffect(kind: SpecialKind, modifier: Modifier, onFinished: () -> Unit) {
    TimedEffect(SPECIAL_MS, SPECIAL_STILL, modifier, onFinished) { t -> drawRealisticSpecialFrame(kind, t) }
}

private fun DrawScope.asdic(t: Float, u: Float) {
    val c = center
    val on = envelope(t, .1f, .8f, 1f)
    if (on <= 0f) return
    val r = u * REACH
    drawCircle(P.ScopeDark, r, c, alpha = on * .55f)
    for (k in 1..3) drawCircle(P.Phosphor, r * k / 3, c, alpha = on * .35f, style = Stroke(1.dp.toPx()))
    drawLine(P.Phosphor, c - Offset(r, 0f), c + Offset(r, 0f), 1.dp.toPx(), alpha = on * .3f)
    drawLine(P.Phosphor, c - Offset(0f, r), c + Offset(0f, r), 1.dp.toPx(), alpha = on * .3f)
    // El barrido deja una estela de fósforo.
    val angle = phase(t, .05f, .85f) * 360f - 90f
    rotate(angle, c) {
        drawArc(
            Brush.sweepGradient(listOf(Color.Transparent, Color.Transparent, P.Phosphor.copy(alpha = .55f)), c),
            startAngle = -80f, sweepAngle = 80f, useCenter = true, topLeft = c - Offset(r, r), size = Size(r * 2, r * 2),
            alpha = on,
        )
        drawLine(P.Phosphor, c, c + Offset(r, 0f), px(u, .03f, 1.5f), alpha = on)
    }
    // El pulso.
    val ping = phase(t, .1f, .7f)
    if (ping > 0f && ping < 1f) {
        drawCircle(P.Phosphor, r * easeOut(ping), c, alpha = (1 - ping) * on, style = Stroke(px(u, .05f, 1.5f)))
    }
}

private fun DrawScope.bombRun(t: Float, u: Float) {
    val c = center
    // El bombardero pasa en diagonal: su sombra cruza el cuadrado.
    val pass = phase(t, 0f, .45f)
    if (pass > 0f && pass < 1f) {
        val at = Offset(-u, -u) + Offset(size.width + 2 * u, size.height + 2 * u) * pass
        bomberShadow(at, u * 1.3f, alpha = bump(pass) * .45f)
    }
    // La bomba cae: su sombra se achica hasta el centro.
    val fall = phase(t, .2f, .42f)
    if (fall > 0f && fall < 1f) {
        drawCircle(P.Deep, u * (.28f - .2f * fall), c, alpha = .2f + .5f * fall)
    }
    // La onda llega a la cruz: el centro y las cuatro vecinas.
    val wave = phase(t, .42f, .9f)
    if (wave > 0f && wave < 1f) {
        val reach = u * (.4f + 1.05f * easeOut(wave))
        val half = u * .4f
        for (horizontal in listOf(true, false)) {
            val (w, h) = if (horizontal) reach to half else half to reach
            drawRect(P.Flash, c - Offset(w, h), Size(w * 2, h * 2), alpha = (1 - wave) * .35f)
        }
        drawCircle(P.Foam, reach, c, alpha = (1 - wave) * .6f, style = Stroke(px(u, .05f, 1f)))
        for (k in 0..3) {
            val at = c + dir(k * PI.toFloat() / 2) * u * easeOut(wave)
            photo(Mark.Smoke, at, u * (.5f + .4f * wave), bump(wave) * .7f, degrees = k * 90f + 40f * wave)
        }
    }
}

/** Silueta de un bombardero bimotor, vista desde arriba, con la proa hacia abajo a la derecha. */
private fun DrawScope.bomberShadow(at: Offset, span: Float, alpha: Float) {
    val s = span / 2
    val plane = Path().apply {
        // Fuselaje.
        moveTo(0f, -s); lineTo(s * .08f, -s * .85f); lineTo(s * .07f, s * .8f); lineTo(s * .3f, s * .9f)
        lineTo(s * .3f, s); lineTo(-s * .3f, s); lineTo(-s * .3f, s * .9f); lineTo(-s * .07f, s * .8f)
        lineTo(-s * .08f, -s * .85f); close()
        // Alas.
        moveTo(-s, -s * .2f); lineTo(s, -s * .2f); lineTo(s, -s * .02f); lineTo(-s, -s * .02f); close()
    }
    translate(at.x, at.y) {
        rotate(-45f, Offset.Zero) { drawPath(plane, Color.Black, alpha = alpha) }
    }
}

// ---------------------------------------------------------------- fin de partida

private val flares = particles(51, 5)
private val fires = particles(61, 7)
private val smokeBank = particles(67, 9)

@Composable
internal fun RealisticBattleEffect(outcome: BattleOutcome, modifier: Modifier, onFinished: () -> Unit) {
    val duration = if (outcome == BattleOutcome.Victory) VICTORY_MS else DEFEAT_MS
    TimedEffect(duration, if (outcome == BattleOutcome.Victory) .45f else .65f, modifier, onFinished) { t ->
        drawRealisticBattleFrame(outcome, t)
    }
}

/**
 * Victoria: bengalas de iluminación que caen despacio y doran el tablero, como sobre un puerto
 * tomado. Derrota: el humo negro de la flota en llamas cubre el tablero, con el resplandor rojo
 * de los incendios debajo.
 */
internal fun DrawScope.drawRealisticBattleFrame(outcome: BattleOutcome, t: Float) {
    when (outcome) {
        BattleOutcome.Victory -> victory(t)
        BattleOutcome.Defeat -> defeat(t)
    }
}

private fun DrawScope.victory(t: Float) {
    val m = size.minDimension
    val glow = envelope(t, .2f, .7f, 1f)
    drawRect(P.Brass, alpha = glow * .16f)
    flares.forEachIndexed { i, p ->
        val x = phase(t, p.delay * .3f, .7f + p.delay * .3f)
        if (x <= 0f || x >= 1f) return@forEachIndexed
        val start = Offset(size.width * (.12f + .76f * i / (flares.size - 1)), size.height * (.1f + .2f * p.distance))
        val at = start + Offset(m * .04f * p.spin * x, m * .35f * x)
        val light = bump(x)
        // La estela de humo de la bengala.
        drawLine(P.Foam, start, at, max(2f, m * .006f), alpha = light * .3f)
        drawCircle(
            Brush.radialGradient(listOf(P.Flash, P.Brass.copy(alpha = .35f), Color.Transparent), at, m * .22f),
            m * .22f, at, alpha = light,
        )
        drawCircle(P.Flash, max(2f, m * .012f), at, alpha = light)
    }
}

private fun DrawScope.defeat(t: Float) {
    val m = size.minDimension
    val cover = envelope(t, .45f, .75f, 1f)
    drawRect(Color.Black, alpha = cover * .45f)
    // Resplandor de los incendios, que late debajo del humo.
    fires.forEach { p ->
        val at = Offset(size.width * (.1f + .8f * p.distance), size.height * (.15f + .7f * p.delay))
        val pulse = .75f + .25f * sin(t * 18f + p.angle * 3)
        drawCircle(
            Brush.radialGradient(listOf(P.Flame.copy(alpha = .7f), P.Ember.copy(alpha = .3f), Color.Transparent), at, m * .18f),
            m * .18f, at, alpha = cover * pulse,
        )
    }
    // El humo entra con el viento y tapa el tablero.
    smokeBank.forEachIndexed { i, p ->
        val x = phase(t, p.delay * .3f, 1f)
        if (x <= 0f) return@forEachIndexed
        val from = Offset(size.width * (.05f + .9f * p.distance), size.height * (.2f + .7f * ((i * .37f) % 1f)))
        val at = from + WIND * (m * .2f * x)
        photo(Mark.Smoke, at, m * (.35f + .25f * x), bump(x) * .9f, degrees = i * 47f + 30f * x)
    }
}
