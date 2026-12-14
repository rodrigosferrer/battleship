package com.battleship.theme.naval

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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.battleship.theme.BattleOutcome
import com.battleship.theme.ShotOutcome
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import com.battleship.theme.naval.NavalPalette as P

/*
 * Efectos del tema. Reglas comunes:
 * - Sin pointerInput ni clickable: el toque atraviesa el efecto hacia el tablero.
 * - Duración fija; onFinished se llama una sola vez, al terminar la animación.
 * - Capa propia (graphicsLayer) y lectura del progreso sólo al dibujar.
 * - Las partículas son fijas (semillas constantes): cada reproducción es idéntica.
 * - El sonido y la vibración los dispara quien muestra el efecto, vía Feedback, que
 *   respeta los ajustes del jugador; el tema nunca llama al audio ni al vibrador.
 *
 * Efectos de tiro: reciben el área de 3×3 celdas centrada en la celda del impacto. Todo se
 * mide en celdas (u = lado del área / 3) para leerse igual en mi flota (~12 dp) que en la
 * batalla grande, y nada pasa de REACH celdas desde el centro (el borde del área está a
 * 1,5). El núcleo de cada efecto queda dentro de su celda, así una salva de tiros
 * contiguos sigue mostrando un foco por celda.
 */

internal const val MISS_MS = 850
internal const val HIT_MS = 1_200
// El juego muestra el efecto 280 ms después del tiro y pasa al fin de partida a los 2200 ms:
// el hundido (el tiro que gana) tiene que terminar antes, con margen.
internal const val SUNK_MS = 1_800
internal const val VICTORY_MS = 2_600
internal const val DEFEAT_MS = 2_600

/** Alcance máximo de un efecto de tiro, en celdas desde el centro de la celda impactada. */
private const val REACH = 1.42f

private class Particle(val angle: Float, val speed: Float, val size: Float, val delay: Float, val spin: Float)

private fun particles(seed: Int, count: Int, jitter: Float = .35f): List<Particle> {
    val random = Random(seed)
    return List(count) { i ->
        Particle(
            angle = (i + random.nextFloat() * jitter) / count * 2 * PI.toFloat(),
            speed = .55f + random.nextFloat() * .45f,
            size = .6f + random.nextFloat() * .4f,
            delay = random.nextFloat(),
            spin = random.nextFloat() * 2 - 1,
        )
    }
}

private fun phase(t: Float, start: Float, end: Float) = ((t - start) / (end - start)).coerceIn(0f, 1f)
private fun easeOut(x: Float) = 1 - (1 - x).pow(3)
private fun easeIn(x: Float) = x * x
private fun easeInOut(x: Float) = if (x < .5f) 4 * x * x * x else 1 - (-2 * x + 2).pow(3) / 2
private fun bump(x: Float) = sin(x * PI.toFloat()).coerceAtLeast(0f)
private fun dir(angle: Float) = Offset(cos(angle), sin(angle))
private fun live(x: Float) = x > 0f && x < 1f

/** Medida proporcional a la celda, con un mínimo en dp para que no desaparezca en celdas chicas. */
private fun DrawScope.px(u: Float, k: Float, minDp: Float) = max(u * k, minDp.dp.toPx())

@Composable
private fun TimedEffect(
    durationMillis: Int,
    modifier: Modifier,
    onFinished: () -> Unit,
    clip: Boolean,
    draw: DrawScope.(t: Float) -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis, easing = LinearEasing))
        finish()
    }
    Spacer(modifier.graphicsLayer().drawBehind {
        // Red de seguridad: un efecto de tiro nunca pinta fuera de su área.
        if (clip) clipRect { draw(progress.value) } else draw(progress.value)
    })
}

private val missDrops = particles(11, 14)
private val hitSparks = particles(23, 12)
private val hitDebris = particles(27, 6, jitter = .9f)
private val hitSmoke = particles(29, 6, jitter = .8f)
private val sunkSparks = particles(31, 16)
private val sunkDebris = particles(33, 8, jitter = .9f)
private val sunkSmoke = particles(37, 7, jitter = .8f)
private val sunkSecondary = particles(39, 8)
private val sunkBubbles = particles(41, 16, jitter = 1f)

internal fun shotDuration(outcome: ShotOutcome) = when (outcome) {
    ShotOutcome.Miss -> MISS_MS
    ShotOutcome.Hit -> HIT_MS
    ShotOutcome.Sunk -> SUNK_MS
}

/**
 * Un cuadro del efecto de tiro en el progreso [t] (0 a 1), sobre el área de 3×3 celdas que
 * ocupa el DrawScope. Lo usan la animación y el arnés de capturas.
 */
internal fun DrawScope.drawNavalShotFrame(outcome: ShotOutcome, t: Float) {
    val u = size.minDimension / 3
    when (outcome) {
        ShotOutcome.Miss -> splash(t, u)
        ShotOutcome.Hit -> explosion(t, u, center, 1f, hitSparks, hitDebris, hitSmoke, ember = true)
        ShotOutcome.Sunk -> sinking(t, u)
    }
}

@Composable
internal fun NavalShotEffect(outcome: ShotOutcome, modifier: Modifier, onFinished: () -> Unit) {
    TimedEffect(shotDuration(outcome), modifier, onFinished, clip = true) { t -> drawNavalShotFrame(outcome, t) }
}

/** Tiros especiales: dura menos que el hundido, así no hace falta esperar más tras la jugada. */
internal const val SPECIAL_MS = 1_000

/**
 * Sonar: pulsos verdes que se abren hasta el borde del cuadrado de 3×3, cuyo marco se enciende y
 * se apaga. Bomba: una cruz de fuego que se abre del centro a las cuatro vecinas y se disipa,
 * mientras cada celda muestra su propio tiro.
 */
@Composable
internal fun NavalSpecialEffect(bomb: Boolean, modifier: Modifier, onFinished: () -> Unit) {
    TimedEffect(SPECIAL_MS, modifier, onFinished, clip = true) { t ->
        val u = size.minDimension / 3
        if (bomb) bombCross(t, u) else sonarPing(t, u)
    }
}

private fun DrawScope.sonarPing(t: Float, u: Float) {
    repeat(3) { i ->
        val x = phase(t, i * .18f, .62f + i * .18f)
        if (live(x)) {
            drawCircle(P.Sonar, u * (.15f + easeOut(x) * 1.3f), center, alpha = (1 - x) * .85f,
                style = Stroke(px(u, .06f, 1.2f)))
        }
    }
    val frame = phase(t, 0f, .15f) * (1 - phase(t, .55f, 1f))
    if (frame > 0f) {
        val inset = u * .05f
        drawRect(P.Sonar.copy(alpha = frame * .18f), Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset))
        drawRect(P.Sonar.copy(alpha = frame * .9f), Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset),
            style = Stroke(px(u, .05f, 1f)))
    }
}

private fun DrawScope.bombCross(t: Float, u: Float) {
    val reach = u * (.45f + easeOut(phase(t, 0f, .35f)) * 1f)
    val heat = 1 - phase(t, .4f, 1f)
    if (heat <= 0f) return
    val half = u * .34f
    for (horizontal in listOf(true, false)) {
        val (w, h) = if (horizontal) reach to half else half to reach
        drawRect(Brush.radialGradient(listOf(P.Ember, P.Flare, P.Blaze.copy(alpha = 0f)), center, reach),
            center - Offset(w, h), Size(w * 2, h * 2), alpha = heat * .75f)
        drawRect(P.Flare, center - Offset(w, h), Size(w * 2, h * 2), alpha = heat, style = Stroke(px(u, .05f, 1f)))
    }
}

@Composable
internal fun NavalBattleEffect(outcome: BattleOutcome, modifier: Modifier, onFinished: () -> Unit) {
    when (outcome) {
        BattleOutcome.Victory -> {
            val bursts = remember { List(3) { particles(50 + it, 26) } }
            TimedEffect(VICTORY_MS, modifier, onFinished, clip = false) { t -> victory(t, battleRadius(), bursts) }
        }
        BattleOutcome.Defeat -> {
            val bubbles = remember { particles(61, 26, jitter = 1f) }
            TimedEffect(DEFEAT_MS, modifier, onFinished, clip = false) { t -> defeat(t, battleRadius(), bubbles) }
        }
    }
}

// Victoria y derrota cubren el tablero entero: radio proporcional, con límites legibles.
private fun DrawScope.battleRadius() = (size.minDimension / 2).coerceIn(52.dp.toPx(), 118.dp.toPx())

// ---------------------------------------------------------------- agua

/**
 * Salpicadura vista desde arriba, con una leve perspectiva: lo que sube se corre hacia
 * arriba de la pantalla y deja su sombra en el agua.
 * Destello → columna con corona de espuma → gotas que suben y caen (cada una abre su
 * anillito al volver al agua) → anillos que se abren → espuma que se disipa.
 * Paleta fría (hielo y espuma) y formas huecas: nunca se confunde con fuego.
 */
private fun DrawScope.splash(t: Float, u: Float) {
    val c = center
    val lift = u * .3f

    // Agua revuelta: un disco más oscuro bajo la columna.
    val stir = phase(t, 0f, .7f)
    if (live(stir)) drawCircle(P.Abyss, u * (.35f + .25f * easeOut(stir)), c, alpha = .45f * bump(stir))

    // Anillos que se abren hasta casi el borde del área, cada vez más finos.
    for (i in 0 until 3) {
        val ring = phase(t, .08f + i * .12f, .72f + i * .09f)
        if (!live(ring)) continue
        val radius = u * (.32f + (REACH - .42f) * easeOut(ring))
        drawCircle(
            if (i == 0) P.Foam else P.Ice, radius, c, alpha = (1 - ring) * (.9f - i * .18f),
            style = Stroke(px(u, .09f * (1 - .55f * ring), .8f)),
        )
    }

    // Espuma que queda flotando y se disipa en la celda.
    val foam = phase(t, .28f, 1f)
    if (live(foam)) {
        for (i in 0 until 7) {
            val a = i * 2.4f + .3f
            val p = c + dir(a) * u * (.12f + .07f * (i % 3) + .12f * easeOut(foam))
            val radius = u * (.13f - .02f * (i % 3)) * (1 - .6f * foam)
            drawCircle(P.Foam, radius, p, alpha = .6f * (1 - foam) * min(1f, foam * 5))
        }
    }

    // Columna de agua: sube, se ensancha y cae sobre sí misma.
    val column = phase(t, .02f, .5f)
    if (live(column)) {
        val h = bump(column)
        val top = c - Offset(0f, lift * h)
        drawCircle(P.Abyss, u * (.16f + .14f * h), c + Offset(u * .06f, u * .1f) * h, alpha = .5f * h)
        drawCircle(Brush.radialGradient(
            listOf(P.Foam, P.Ice, P.Ice.copy(alpha = 0f)), top - Offset(u * .05f, u * .05f), u * (.18f + .2f * h),
        ), u * (.14f + .2f * h), top, alpha = min(1f, h * 1.6f))
    }

    // Corona: un aro de puntas de espuma que se abre alrededor de la columna.
    val crown = phase(t, .02f, .42f)
    if (live(crown)) {
        val rr = u * (.2f + .42f * easeOut(crown))
        val spike = u * .2f * bump(crown)
        val up = Offset(0f, -lift * .5f * bump(crown))
        drawCircle(P.Foam, rr, c + up * .5f, alpha = .75f * (1 - crown), style = Stroke(px(u, .07f, .8f)))
        for (k in 0 until 10) {
            val d = dir(k * PI.toFloat() / 5 + .2f)
            drawLine(P.Foam, c + d * rr, c + d * (rr + spike) + up, px(u, .075f, .9f), StrokeCap.Round,
                alpha = 1 - crown)
        }
    }

    // Gotas: salen de la corona, suben y caen; al tocar el agua abren un anillito.
    missDrops.forEach { d ->
        val start = .05f + d.delay * .1f
        val end = .52f + d.delay * .18f
        val life = phase(t, start, end)
        val ground = c + dir(d.angle) * u * (.25f + .82f * d.speed * easeOut(life))
        if (live(life)) {
            val h = bump(life)
            drawCircle(P.Abyss, px(u, .05f, .7f), ground, alpha = .45f * h)
            drawCircle(P.Foam, px(u, .045f + .045f * d.size * (.5f + h), .9f), ground - Offset(0f, lift * h * d.size),
                alpha = .95f)
        }
        val ripple = phase(t, end, end + .2f)
        if (live(ripple)) {
            drawCircle(P.Ice, u * (.05f + .14f * easeOut(ripple)), ground, alpha = .8f * (1 - ripple),
                style = Stroke(px(u, .035f, .6f)))
        }
    }

    // Destello del impacto.
    val flash = phase(t, 0f, .1f)
    if (live(flash)) drawCircle(P.Foam, u * .45f * easeOut(flash), c, alpha = 1 - flash)
}

// ---------------------------------------------------------------- impacto

/**
 * Explosión en la celda: destello en cruz → bola de fuego con lóbulos → onda expansiva,
 * chispas con estela y esquirlas oscuras que giran → humo que sube con el viento → brasa
 * que titila en la celda hasta el final. [scale] agranda la explosión del hundido sin
 * pasar del alcance máximo.
 */
private fun DrawScope.explosion(
    t: Float,
    u: Float,
    c: Offset,
    scale: Float,
    sparks: List<Particle>,
    debris: List<Particle>,
    smoke: List<Particle>,
    ember: Boolean,
) {
    val wind = Offset(u * .14f, -u * .26f)

    // Quemadura en el agua.
    val scorch = phase(t, .06f, 1f)
    if (live(scorch)) drawCircle(P.Char, u * .48f * scale, c, alpha = .55f * min(1f, scorch * 4) * (1 - easeIn(scorch)))

    // Humo, detrás del fuego: bocanadas que se abren y se van con el viento.
    smoke.forEach { s ->
        val life = phase(t, .16f + s.delay * .12f, 1f)
        if (!live(life)) return@forEach
        val radius = u * (.2f + .2f * easeOut(life)) * (.8f + .3f * s.size) * scale
        val room = REACH * u - radius - wind.getDistance()
        val p = c + dir(s.angle) * min(u * (.12f + .5f * s.speed * easeOut(life)) * scale, room) + wind * life
        val alpha = .75f * min(1f, life * 5) * (1 - life)
        drawCircle(P.Smoke, radius, p, alpha = alpha)
        drawCircle(P.HullDark, radius * .55f, p + Offset(-radius * .2f, radius * .15f), alpha = alpha * .6f)
    }

    // Onda expansiva.
    val shock = phase(t, 0f, .32f)
    if (live(shock)) {
        drawCircle(P.Ember, u * (.35f + (REACH * min(1f, .7f * scale) - .4f) * easeOut(shock)), c,
            alpha = (1 - shock) * .6f, style = Stroke(px(u, .12f * (1 - shock), .8f)))
    }

    // Bola de fuego irregular: núcleo blanco y lóbulos que se encogen y se oscurecen.
    val ball = phase(t, 0f, .58f)
    if (live(ball)) {
        val grow = easeOut(phase(t, 0f, .14f))
        val radius = u * (.22f + .28f * grow * scale) * (1 - .55f * easeInOut(phase(t, .2f, .58f)))
        val alpha = 1 - easeInOut(phase(t, .32f, .58f))
        sparks.take(5).forEach { lobe ->
            val p = c + dir(lobe.angle) * radius * .45f
            drawCircle(Brush.radialGradient(
                listOf(P.Flare, P.Blaze.copy(alpha = .8f), Color.Transparent), p, radius * .7f,
            ), radius * .7f, p, alpha = alpha)
        }
        drawCircle(Brush.radialGradient(
            0f to P.Foam, .25f to P.Ember, .6f to P.Flare, .88f to P.Blaze.copy(alpha = .7f), 1f to Color.Transparent,
            center = c, radius = radius,
        ), radius, c, alpha = alpha)
    }

    // Esquirlas del casco: fragmentos oscuros que giran y caen cerca.
    debris.forEach { d ->
        val life = phase(t, .02f, .48f + d.delay * .22f)
        if (!live(life)) return@forEach
        val p = c + dir(d.angle) * u * (.2f + .85f * scale * d.speed * easeOut(life)).coerceAtMost(REACH - .1f)
        val side = px(u, .11f * d.size, 1.4f)
        rotate(d.spin * 540f * life, p) {
            drawRect(P.HullDark, p - Offset(side / 2, side / 3), Size(side, side * .66f), alpha = 1 - easeIn(life))
            drawRect(P.Ember, p - Offset(side / 2, side / 3), Size(side * .4f, side * .66f),
                alpha = (1 - life) * .8f)
        }
    }

    // Chispas con estela.
    sparks.forEach { s ->
        val life = phase(t, s.delay * .04f, .38f + s.delay * .16f)
        if (!live(life)) return@forEach
        val reach = min(.2f + 1.05f * scale * s.speed, REACH - .05f)
        val head = c + dir(s.angle) * u * (.15f + (reach - .15f) * easeOut(life))
        val tail = c + dir(s.angle) * u * (.12f + (reach - .15f) * easeOut(max(0f, life - .2f)))
        drawLine(P.Ember, tail, head, px(u, .07f * s.size, .9f), StrokeCap.Round, alpha = 1 - life)
        drawCircle(P.Foam, px(u, .035f, .6f), head, alpha = 1 - life)
    }

    // Destello en cruz.
    val flash = phase(t, 0f, .12f)
    if (live(flash)) {
        val arm = u * (.35f + .45f * min(1f, scale)) * easeOut(flash)
        val w = px(u, .06f, .8f)
        drawLine(P.Foam, c - Offset(arm, 0f), c + Offset(arm, 0f), w, StrokeCap.Round, alpha = 1 - flash)
        drawLine(P.Foam, c - Offset(0f, arm), c + Offset(0f, arm), w, StrokeCap.Round, alpha = 1 - flash)
        drawCircle(P.Foam, u * .4f * easeOut(flash), c, alpha = (1 - flash) * .95f)
    }

    // Brasa que queda en la celda: resplandor y llamitas que titilan hasta el final.
    if (ember) {
        val fire = phase(t, .3f, 1f)
        if (live(fire)) {
            val alpha = min(1f, fire * 4) * (1 - easeIn(phase(fire, .75f, 1f)))
            drawCircle(Brush.radialGradient(listOf(P.Blaze.copy(alpha = .55f), Color.Transparent), c, u * .5f),
                u * .5f, c, alpha = alpha)
            for (i in 0 until 3) {
                val flicker = .75f + .25f * sin(t * 70f + i * 2.1f)
                val p = c + dir(i * 2.1f + .5f) * u * .12f - Offset(0f, u * .04f * flicker)
                val radius = u * (.2f - .03f * i) * flicker
                drawCircle(Brush.radialGradient(
                    listOf(P.Foam, P.Ember, P.Flare, Color.Transparent), p, radius,
                ), radius, p, alpha = alpha)
            }
        }
    }
}

// ---------------------------------------------------------------- hundido

/**
 * Hundido: más grande y largo que el tocado. Explosión mayor con una segunda detonación,
 * doble anillo de alerta rojo, y después el hundimiento: el agua se oscurece, se forma un
 * remolino que se cierra sobre la celda y suben burbujas que revientan.
 */
private fun DrawScope.sinking(t: Float, u: Float) {
    val c = center

    // Agua oscura y mancha de aceite donde se va el casco.
    val dark = phase(t, .3f, 1f)
    if (live(dark)) {
        val alpha = min(1f, dark * 3) * (1 - easeIn(phase(dark, .7f, 1f)))
        drawCircle(Brush.radialGradient(
            listOf(P.Abyss, P.Abyss.copy(alpha = .6f), Color.Transparent), c, u * (.4f + .55f * easeOut(dark)),
        ), u * (.4f + .55f * easeOut(dark)), c, alpha = alpha)
    }

    // Doble anillo de alerta.
    for (i in 0 until 2) {
        val ring = phase(t, .04f + i * .08f, .42f + i * .08f)
        if (!live(ring)) continue
        drawCircle(P.Rust, u * (.45f + (REACH - .5f) * easeOut(ring)), c, alpha = (1 - ring) * .95f,
            style = Stroke(px(u, .1f * (1 - .5f * ring), 1f)))
    }

    explosion(phase(t, 0f, .55f), u, c, 1.25f, sunkSparks, sunkDebris, sunkSmoke, ember = false)
    // Segunda detonación, corrida y más chica.
    val second = phase(t, .1f, .42f)
    if (live(second)) {
        explosion(second, u, c + Offset(u * .22f, -u * .14f), .6f, sunkSecondary, emptyList(), emptyList(), ember = false)
    }

    // Remolino: tres brazos que giran y se cierran sobre la celda.
    val vortex = phase(t, .36f, .94f)
    if (live(vortex)) {
        val outer = u * (1.15f - .55f * easeInOut(vortex))
        val spin = vortex * 2.6f * PI.toFloat()
        val alpha = .9f * min(1f, vortex * 4) * (1 - easeIn(phase(vortex, .7f, 1f)))
        for (arm in 0 until 3) {
            val path = Path()
            for (k in 0..16) {
                val f = k / 16f
                val p = c + dir(spin + arm * 2 * PI.toFloat() / 3 + f * 2.6f) * (outer * (1 - f) + u * .1f * f)
                if (k == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            drawPath(path, if (arm == 0) P.Foam else P.Ice, alpha = alpha,
                style = Stroke(px(u, .08f, .9f), cap = StrokeCap.Round))
        }
    }

    // Burbujas que suben desde el casco y revientan.
    sunkBubbles.forEach { b ->
        val start = .42f + b.delay * .36f
        val life = phase(t, start, start + .2f)
        val pop = phase(t, start + .2f, start + .28f)
        val p = c + dir(b.angle) * u * (.1f + .7f * b.speed * (1 - .4f * b.delay)) +
            Offset(sin(life * 9f + b.spin * 4) * u * .05f, 0f)
        if (live(life)) {
            drawCircle(P.Foam, px(u, .05f + .08f * b.size * life, 1f), p, alpha = .95f,
                style = Stroke(px(u, .035f, .7f)))
        } else if (live(pop)) {
            drawCircle(P.Foam, px(u, .13f + .12f * pop, 1.4f), p, alpha = .7f * (1 - pop),
                style = Stroke(px(u, .025f, .5f)))
        }
    }
}

// ---------------------------------------------------------------- victoria y derrota

private fun DrawScope.sonarScope(c: Offset, r: Float, color: Color, alpha: Float) {
    for (i in 1..4) drawCircle(color, r * i / 4f, c, alpha = alpha * .5f, style = Stroke(1.dp.toPx()))
    drawLine(color, c - Offset(r, 0f), c + Offset(r, 0f), 1.dp.toPx(), alpha = alpha * .35f)
    drawLine(color, c - Offset(0f, r), c + Offset(0f, r), 1.dp.toPx(), alpha = alpha * .35f)
}

private fun DrawScope.sweepBeam(c: Offset, r: Float, angle: Float, color: Color, alpha: Float) {
    val beam = Brush.sweepGradient(
        0f to Color.Transparent, .8f to Color.Transparent, .995f to color.copy(alpha = alpha), 1f to Color.Transparent,
        center = c,
    )
    rotate(angle, c) { drawCircle(beam, r, c) }
    drawLine(color, c, c + dir(angle * PI.toFloat() / 180f) * r, 2.dp.toPx(), alpha = alpha)
}

private fun DrawScope.victory(t: Float, r: Float, bursts: List<List<Particle>>) {
    val c = center
    val fade = 1 - phase(t, .85f, 1f)
    drawRect(Brush.radialGradient(
        listOf(P.Sonar.copy(alpha = .22f), Color.Transparent), c, size.maxDimension * .6f,
    ), alpha = bump(phase(t, 0f, 1f)))
    val scopeR = r * 1.05f
    sonarScope(c, scopeR, P.Sonar, fade * easeOut(phase(t, 0f, .15f)))
    sweepBeam(c, scopeR, -90f + 360f * easeInOut(phase(t, 0f, .55f)), P.Sonar, .55f * fade)
    // Contactos enemigos que se apagan uno a uno al pasar el barrido.
    for (i in 0 until 5) {
        val a = -90f + 360f * (i + .5f) / 5
        val p = c + dir(a * PI.toFloat() / 180f) * scopeR * (.45f + .1f * (i % 3))
        val reached = phase(t, .55f * (i + .5f) / 5, .55f * (i + .5f) / 5 + .12f)
        if (reached > 0f) {
            val size = 7.dp.toPx()
            drawLine(P.Ember, p - Offset(size, size), p + Offset(size, size), 2.5f.dp.toPx(), StrokeCap.Round, alpha = fade)
            drawLine(P.Ember, p - Offset(size, -size), p + Offset(size, -size), 2.5f.dp.toPx(), StrokeCap.Round, alpha = fade)
            drawCircle(P.Ember, size * 1.6f * (1 + reached), p, alpha = (1 - reached) * fade, style = Stroke(2.dp.toPx()))
        }
    }
    // Bengalas que suben y estallan.
    val colors = listOf(P.Sonar, P.Ember, P.Ice)
    bursts.forEachIndexed { i, sparks ->
        val start = .3f + i * .14f
        val origin = c + Offset((i - 1) * r * .7f, r * .9f)
        val apex = c + Offset((i - 1) * r * .55f, -r * (.35f + .2f * (i % 2)))
        val rise = phase(t, start, start + .12f)
        if (rise > 0f && rise < 1f) {
            val p = origin + (apex - origin) * easeOut(rise)
            drawLine(colors[i], origin + (apex - origin) * max(0f, easeOut(rise) - .25f), p, 2.dp.toPx(),
                StrokeCap.Round, alpha = .7f)
            drawCircle(P.Foam, 3.dp.toPx(), p)
        }
        val pop = phase(t, start + .12f, start + .52f)
        if (pop > 0f && pop < 1f) {
            if (pop < .15f) drawCircle(P.Foam, r * .26f * (pop / .15f), apex, alpha = 1 - pop / .15f)
            sparks.forEach { s ->
                val d = r * .75f * s.speed * easeOut(pop)
                val p = apex + dir(s.angle) * d + Offset(0f, r * .3f * pop * pop)
                val tail = apex + dir(s.angle) * d * .82f + Offset(0f, r * .3f * pop * pop * .8f)
                drawLine(colors[i], tail, p, 2.2f.dp.toPx() * s.size, StrokeCap.Round, alpha = (1 - pop) * .7f)
                drawCircle(colors[i], 3.4f.dp.toPx() * s.size * (1 - pop * .5f), p, alpha = 1 - pop)
                drawCircle(P.Foam, 1.4f.dp.toPx() * s.size, p, alpha = (1 - pop) * .8f)
            }
        }
    }
}

private fun DrawScope.defeat(t: Float, r: Float, bubbles: List<Particle>) {
    val c = center
    val fade = 1 - phase(t, .82f, 1f)
    val dim = easeOut(phase(t, 0f, .25f)) * fade
    drawRect(Brush.radialGradient(
        0f to Color.Transparent, .45f to Color(0x55200606), 1f to Color(0xCC1A0404),
        center = c, radius = size.maxDimension * .75f,
    ), alpha = dim)
    // El agua inunda desde abajo.
    val flood = easeInOut(phase(t, .1f, .8f)) * fade
    if (flood > 0f) {
        val level = size.height * (1 - .55f * flood)
        val wave = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, size.height)
            var x = 0f
            val step = 6.dp.toPx()
            while (x <= size.width + step) {
                lineTo(x, level + sin(x / size.width * 4 * PI.toFloat() + t * 14f) * 5.dp.toPx())
                x += step
            }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(wave, Brush.verticalGradient(listOf(P.Shelf.copy(alpha = .75f), P.Abyss.copy(alpha = .9f)), level, size.height),
            alpha = fade)
        drawPath(wave, P.Ice, alpha = .35f * fade, style = Stroke(1.5f.dp.toPx()))
    }
    // El sonar pierde la señal: barrido que se frena y anillos que titilan.
    val scopeR = r * 1.05f
    val flicker = if (sin(t * 70f) > .2f || t < .3f) 1f else .35f
    sonarScope(c, scopeR, P.Rust, fade * flicker * (1 - .6f * phase(t, .3f, .8f)))
    sweepBeam(c, scopeR, -90f + 250f * easeOut(phase(t, 0f, .7f)), P.Rust, .5f * fade * (1 - phase(t, .55f, .8f)))
    // Traza plana con los últimos latidos.
    val trace = phase(t, .05f, .6f)
    if (trace > 0f) {
        val path = androidx.compose.ui.graphics.Path()
        val left = c.x - scopeR
        val width = scopeR * 2 * trace
        var x = 0f
        val step = 3.dp.toPx()
        path.moveTo(left, c.y)
        while (x <= width) {
            val k = x / (scopeR * 2)
            val beat = if (k < .5f) sin(k * 40f).pow(9) * (1 - k * 2) else 0f
            path.lineTo(left + x, c.y - beat * r * .35f)
            x += step
        }
        drawPath(path, P.Rust, alpha = fade, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
    bubbles.forEach { b ->
        val life = phase(t, .15f + b.delay * .55f, .45f + b.delay * .5f)
        if (life <= 0f || life >= 1f) return@forEach
        val x = size.width * ((b.angle / (2 * PI.toFloat())) % 1f)
        val y = size.height * (1.02f - .6f * life * b.speed)
        drawCircle(P.Foam, (2f + 3.5f * b.size).dp.toPx(), Offset(x + sin(life * 12f + b.spin * 5) * 4.dp.toPx(), y),
            alpha = (1 - life) * .7f * fade, style = Stroke(1.4f.dp.toPx()))
    }
}
