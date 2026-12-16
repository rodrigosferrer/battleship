package com.battleship.theme.naval

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import com.battleship.theme.naval.NavalPalette as P

/**
 * Fondo: océano profundo con una pantalla de sonar tenue y un barrido lento, más ondas
 * suaves que se desplazan. Vive en su propia capa y sólo lee la animación en la fase de
 * dibujo, así el resto de la pantalla no se recompone ni se vuelve a grabar por cuadro.
 */
@Composable
internal fun NavalBackground(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "naval-background")
    val sweep = transition.animateFloat(
        0f, 360f, infiniteRepeatable(tween(11_000, easing = LinearEasing)), label = "sweep",
    )
    val drift = transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Restart), label = "drift",
    )
    Spacer(modifier.graphicsLayer().drawWithCache {
        val ringGap = 64.dp.toPx()
        val origin = Offset(size.width * .82f, size.height * .86f)
        val reach = hypot(origin.x, origin.y) + ringGap
        val base = Brush.verticalGradient(listOf(Color(0xFF07202F), P.Deep, P.Abyss))
        val glow = Brush.radialGradient(
            listOf(P.SonarDeep.copy(alpha = .28f), Color.Transparent), origin, reach * .7f,
        )
        val beam = Brush.sweepGradient(
            0f to Color.Transparent,
            .86f to Color.Transparent,
            .995f to P.Sonar.copy(alpha = .085f),
            1f to Color.Transparent,
            center = Offset.Zero,
        )
        val waveStep = 4.dp.toPx()
        val waveStroke = 1.dp.toPx()
        val waveSpacing = 92.dp.toPx()
        fun wave(phase: Float, y0: Float): Path = Path().apply {
            var x = -waveStep
            moveTo(x, y0)
            while (x <= size.width + waveStep) {
                val y = y0 + sin(x / size.width * 2 * PI.toFloat() * 1.5f + phase) * 7.dp.toPx() +
                    sin(x / size.width * 2 * PI.toFloat() * 3.7f - phase * 1.3f) * 3.dp.toPx()
                lineTo(x, y)
                x += waveStep
            }
        }
        onDrawBehind {
            drawRect(base)
            drawRect(glow)
            var r = ringGap
            while (r < reach) {
                drawCircle(P.Sonar, r, origin, alpha = .045f, style = Stroke(1.dp.toPx()))
                r += ringGap
            }
            for (i in 0 until 12) {
                val angle = i * PI.toFloat() / 6
                drawLine(P.Sonar, origin, origin + Offset(cos(angle), sin(angle)) * reach, 1f, alpha = .03f)
            }
            translate(origin.x, origin.y) {
                rotate(sweep.value, Offset.Zero) {
                    drawCircle(beam, reach, Offset.Zero)
                }
            }
            val phase = drift.value * 2 * PI.toFloat()
            var y = waveSpacing * .6f
            var index = 0
            while (y < size.height) {
                drawPath(wave(phase + index * 1.7f, y), P.Ice, alpha = .035f, style = Stroke(waveStroke))
                y += waveSpacing
                index++
            }
        }
    })
}
