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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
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
 * - Las partículas se calculan una vez por reproducción.
 * - El sonido y la vibración los dispara quien muestra el efecto, vía Feedback, que
 *   respeta los ajustes del jugador; el tema nunca llama al audio ni al vibrador.
 */

internal const val MISS_MS = 900
internal const val HIT_MS = 1_300
internal const val SUNK_MS = 2_000
internal const val VICTORY_MS = 2_600
internal const val DEFEAT_MS = 2_600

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
private fun easeInOut(x: Float) = if (x < .5f) 4 * x * x * x else 1 - (-2 * x + 2).pow(3) / 2
private fun bump(x: Float) = sin(x * PI.toFloat()).coerceAtLeast(0f)
private fun dir(angle: Float) = Offset(cos(angle), sin(angle))

@Composable
private fun TimedEffect(
    durationMillis: Int,
    modifier: Modifier,
    onFinished: () -> Unit,
    draw: DrawScope.(t: Float, radius: Float) -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis, easing = LinearEasing))
        finish()
    }
    Spacer(modifier.graphicsLayer().drawWithCache {
        // Radio del efecto: la mitad del área que da el contrato (3×3 celdas para un tiro,
        // el tablero para el final), sin mínimo para no salirse de esa área en tableros
        // chicos, con tope para que el final no tape la pantalla.
        val radius = (size.minDimension / 2).coerceAtMost(118.dp.toPx())
        onDrawBehind { draw(progress.value, radius) }
    })
}

@Composable
internal fun NavalShotEffect(outcome: ShotOutcome, modifier: Modifier, onFinished: () -> Unit) {
    when (outcome) {
        ShotOutcome.Miss -> {
            val drops = remember { particles(11, 18) }
            TimedEffect(MISS_MS, modifier, onFinished) { t, r -> splash(t, r, drops) }
        }
        ShotOutcome.Hit -> {
            val sparks = remember { particles(23, 16) }
            val smoke = remember { particles(29, 7, jitter = .8f) }
            TimedEffect(HIT_MS, modifier, onFinished) { t, r ->
                explosion(t, r, center, sparks, smoke, residual = true)
            }
        }
        ShotOutcome.Sunk -> {
            val sparks = remember { particles(31, 20) }
            val smoke = remember { particles(37, 8, jitter = .8f) }
            val bubbles = remember { particles(41, 22, jitter = 1f) }
            TimedEffect(SUNK_MS, modifier, onFinished) { t, r -> sinking(t, r, sparks, smoke, bubbles) }
        }
    }
}

@Composable
internal fun NavalBattleEffect(outcome: BattleOutcome, modifier: Modifier, onFinished: () -> Unit) {
    when (outcome) {
        BattleOutcome.Victory -> {
            val bursts = remember { List(3) { particles(50 + it, 26) } }
            TimedEffect(VICTORY_MS, modifier, onFinished) { t, r -> victory(t, r, bursts) }
        }
        BattleOutcome.Defeat -> {
            val bubbles = remember { particles(61, 26, jitter = 1f) }
            TimedEffect(DEFEAT_MS, modifier, onFinished) { t, r -> defeat(t, r, bubbles) }
        }
    }
}

// ---------------------------------------------------------------- agua

private fun DrawScope.splash(t: Float, r: Float, drops: List<Particle>) {
    val c = center
    val flash = phase(t, 0f, .12f)
    if (flash < 1f) drawCircle(P.Foam, r * .22f * easeOut(flash), c, alpha = 1 - flash)
    for (i in 0 until 3) {
        val ring = phase(t, i * .13f, .75f + i * .08f)
        if (ring > 0f && ring < 1f) {
            drawCircle(
                P.Ice, r * (.12f + .85f * easeOut(ring)), c, alpha = (1 - ring) * .9f,
                style = Stroke((3.5f - i).dp.toPx() * (1 - ring * .6f)),
            )
        }
    }
    val crown = phase(t, .04f, .62f)
    if (crown < 1f) {
        drawCircle(P.Foam, r * .26f * bump(crown), c, alpha = .85f * (1 - crown))
        drawCircle(P.Ice, r * .16f * bump(crown), c, alpha = .9f * (1 - crown))
    }
    drops.forEach { d ->
        val life = phase(t, .03f + d.delay * .08f, .62f + d.delay * .12f)
        if (life <= 0f || life >= 1f) return@forEach
        val distance = r * (.18f + .62f * d.speed * easeOut(life))
        // Vista cenital: la gota "sube y baja" creciendo y achicándose.
        val height = bump(life)
        val p = c + dir(d.angle) * distance
        drawCircle(P.Foam, (1.6f + 3.2f * d.size * height).dp.toPx(), p, alpha = .95f - life * .5f)
    }
}

// ---------------------------------------------------------------- impacto

private fun DrawScope.explosion(
    t: Float,
    r: Float,
    c: Offset,
    sparks: List<Particle>,
    smoke: List<Particle>,
    residual: Boolean,
) {
    // Humo primero, para quedar detrás del fuego.
    smoke.forEach { s ->
        val life = phase(t, .16f + s.delay * .1f, 1f)
        if (life <= 0f || life >= 1f) return@forEach
        val drift = dir(s.angle) * r * (.12f + .45f * easeOut(life) * s.speed) + Offset(r * .1f, -r * .18f) * life
        val radius = r * (.12f + .22f * easeOut(life)) * (.7f + .5f * s.size)
        drawCircle(P.Smoke, radius, c + drift, alpha = .62f * bump(min(1f, life * 1.4f + .15f)) * (1 - life))
    }
    val shock = phase(t, 0f, .42f)
    if (shock < 1f) {
        drawCircle(P.Ember, r * (.2f + .85f * easeOut(shock)), c, alpha = (1 - shock) * .8f,
            style = Stroke(4.dp.toPx() * (1 - shock) + 1f))
    }
    val ball = phase(t, 0f, .7f)
    if (ball < 1f) {
        val grow = easeOut(phase(t, 0f, .16f))
        val radius = r * (.18f + .4f * grow) * (1 - .55f * easeInOut(phase(t, .25f, .7f)))
        val alpha = 1 - easeInOut(phase(t, .4f, .7f))
        drawCircle(Brush.radialGradient(
            0f to P.Foam, .22f to P.Ember, .55f to P.Flare, .85f to P.Blaze.copy(alpha = .7f), 1f to Color.Transparent,
            center = c, radius = radius,
        ), radius, c, alpha = alpha)
    }
    sparks.forEach { s ->
        val life = phase(t, s.delay * .05f, .45f + s.delay * .15f)
        if (life <= 0f || life >= 1f) return@forEach
        val head = c + dir(s.angle) * r * (.15f + .85f * s.speed * easeOut(life))
        val tail = c + dir(s.angle) * r * (.1f + .85f * s.speed * easeOut(max(0f, life - .18f)))
        drawLine(P.Ember, tail, head, 2.4f.dp.toPx() * s.size, StrokeCap.Round, alpha = 1 - life)
    }
    val flash = phase(t, 0f, .1f)
    if (flash < 1f) drawCircle(P.Foam, r * .5f * easeOut(flash), c, alpha = (1 - flash) * .9f)
    if (residual) {
        // Fuego residual que titila y se apaga al final del efecto.
        val fire = phase(t, .3f, 1f)
        if (fire > 0f && fire < 1f) {
            for (i in 0 until 4) {
                val flicker = .75f + .25f * sin(t * 60f + i * 2.1f)
                val p = c + dir(i * 1.7f + .4f) * r * (.08f + .05f * i)
                val radius = r * (.09f - .012f * i) * flicker
                drawCircle(Brush.radialGradient(
                    listOf(P.Ember, P.Flare, Color.Transparent), p, radius,
                ), radius, p, alpha = (1 - fire) * .95f)
            }
        }
    }
}

// ---------------------------------------------------------------- hundido

private fun DrawScope.sinking(t: Float, r: Float, sparks: List<Particle>, smoke: List<Particle>, bubbles: List<Particle>) {
    val c = center
    val shipLength = 4f
    val unit = r * 1.8f / shipLength
    val sink = phase(t, .12f, .88f)
    if (sink < 1f) {
        val angle = 16f * easeInOut(sink)
        val shrink = 1 - .32f * easeInOut(sink)
        val frame = HullFrame(Offset(-shipLength * unit / 2, -unit / 2), unit, horizontal = true)
        translate(c.x, c.y + r * .06f * sink) {
            rotate(angle, Offset.Zero) {
                scale(shrink, shrink, Offset.Zero) {
                    // Estela de espuma alrededor del casco mientras se hunde.
                    drawPath(frame.genericHull(shipLength), P.Foam, alpha = .55f * bump(sink),
                        style = Stroke(6.dp.toPx() * (1 - sink) + 1f))
                    drawNavalShip(4, frame)
                    // El agua lo cubre: se tiñe del color del mar.
                    drawPath(frame.genericHull(shipLength), P.Water, alpha = easeInOut(phase(sink, .05f, 1f)))
                    // Fuego en cubierta, que el agua apaga.
                    val fire = 1 - phase(sink, 0f, .55f)
                    if (fire > 0f) {
                        listOf(.9f to .45f, 2.1f to .55f, 3.1f to .48f).forEachIndexed { i, (a, cc) ->
                            val p = frame.p(a, cc)
                            val radius = unit * (.32f + .06f * sin(t * 55f + i * 2f))
                            drawCircle(Brush.radialGradient(
                                listOf(P.Ember, P.Flare, Color.Transparent), p, radius,
                            ), radius, p, alpha = fire)
                        }
                    }
                }
            }
        }
    }
    for (i in 0 until 3) {
        val ring = phase(t, .35f + i * .15f, .9f + i * .05f)
        if (ring > 0f && ring < 1f) {
            drawCircle(P.Ice, r * (.35f + .65f * easeOut(ring)), c, alpha = (1 - ring) * .7f,
                style = Stroke(2.5f.dp.toPx()))
        }
    }
    bubbles.forEach { b ->
        val life = phase(t, .35f + b.delay * .5f, .55f + b.delay * .45f)
        if (life <= 0f || life >= 1f) return@forEach
        val p = c + Offset(cos(b.angle) * r * .75f * b.speed, sin(b.angle) * r * .22f * b.speed)
        drawCircle(P.Foam, (2f + 3f * b.size * life).dp.toPx(), p, alpha = (1 - life) * .9f,
            style = Stroke(1.4f.dp.toPx()))
    }
    explosion(phase(t, 0f, .55f), r, c, sparks, smoke, residual = false)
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
