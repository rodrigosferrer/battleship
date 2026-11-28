package com.battleship.theme.minimal

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp

private val Standard = CubicBezierEasing(.2f, 0f, 0f, 1f)
private val Overshoot = CubicBezierEasing(.34f, 1.56f, .64f, 1f)

/** Runs [draw] with a linear 0..1 clock over [durationMillis] and finishes exactly once. */
@Composable
private fun Timeline(
    durationMillis: Int,
    modifier: Modifier,
    onFinished: () -> Unit,
    draw: DrawScope.(Float) -> Unit,
) {
    val clock = remember { Animatable(0f) }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(Unit) {
        clock.animateTo(1f, tween(durationMillis, easing = LinearEasing))
        finish()
    }
    Canvas(modifier) { draw(clock.value) }
}

/** Maps [t] into 0..1 over the window [from, to]. */
private fun window(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)

private fun DrawScope.veil(alpha: Float) =
    drawRect(MinimalPalette.paper.copy(alpha = alpha.coerceIn(0f, 1f)))

/** Water: three thin rings spread from the centre and fade, leaving the miss dot. */
@Composable
internal fun MissRipple(modifier: Modifier, onFinished: () -> Unit) =
    Timeline(680, modifier, onFinished) { t ->
        val unit = size.minDimension
        repeat(3) { ring ->
            val phase = Standard.transform(window(t, ring * .14f, ring * .14f + .72f))
            if (phase > 0f) {
                drawCircle(
                    MinimalPalette.muted.copy(alpha = (1f - phase) * .9f),
                    radius = unit * (.03f + phase * .26f),
                    style = Stroke((2.5f - phase * 1.5f).dp.toPx()),
                )
            }
        }
        val dot = Overshoot.transform(window(t, 0f, .35f)) * (1f - window(t, .8f, 1f))
        drawCircle(MinimalPalette.dot, unit * .022f * dot)
    }

/** Impact: a coral disc pops in with a slight overshoot while a ring pulses out. */
@Composable
internal fun HitPulse(modifier: Modifier, onFinished: () -> Unit) =
    Timeline(620, modifier, onFinished) { t ->
        val unit = size.minDimension
        val fade = 1f - window(t, .7f, 1f)
        val pop = Overshoot.transform(window(t, 0f, .38f))
        drawCircle(MinimalPalette.accent.copy(alpha = fade), unit * .07f * pop)
        val ring = Standard.transform(window(t, .08f, .9f))
        drawCircle(
            MinimalPalette.accent.copy(alpha = (1f - ring) * .85f),
            radius = unit * (.07f + ring * .2f),
            style = Stroke(3.dp.toPx() * (1f - ring * .6f)),
        )
        val c = center
        val half = unit * .026f * pop
        val stroke = 2.5.dp.toPx()
        val white = MinimalPalette.white.copy(alpha = fade)
        drawLine(white, c + Offset(-half, -half), c + Offset(half, half), stroke, StrokeCap.Round)
        drawLine(white, c + Offset(half, -half), c + Offset(-half, half), stroke, StrokeCap.Round)
    }

/** Sunk: a hull collapses into a point and fades; a coral ring marks the spot. */
@Composable
internal fun SunkCollapse(modifier: Modifier, onFinished: () -> Unit) =
    Timeline(900, modifier, onFinished) { t ->
        val unit = size.minDimension
        val collapse = Standard.transform(window(t, .18f, .7f))
        val height = unit * .085f
        val width = unit * .42f * (1f - collapse) + height * collapse
        val alpha = 1f - window(t, .55f, .9f)
        val drop = unit * .05f * collapse
        drawRoundRect(
            MinimalPalette.slate.copy(alpha = alpha),
            topLeft = Offset(center.x - width / 2, center.y - height / 2 + drop),
            size = Size(width, height),
            cornerRadius = CornerRadius(height / 2),
        )
        val spots = 4
        repeat(spots) { i ->
            val x = center.x + (i - (spots - 1) / 2f) * (width / spots)
            drawCircle(MinimalPalette.white.copy(alpha = alpha), height * .22f * (1f - collapse), Offset(x, center.y + drop))
        }
        val ring = Standard.transform(window(t, .5f, 1f))
        if (ring > 0f) {
            drawCircle(
                MinimalPalette.accent.copy(alpha = 1f - ring),
                radius = unit * (.02f + ring * .16f),
                center = center + Offset(0f, drop),
                style = Stroke(2.dp.toPx()),
            )
        }
    }

/** Victory: staggered rounded squares open outward, then a check mark is drawn. */
@Composable
internal fun VictorySequence(modifier: Modifier, onFinished: () -> Unit) =
    Timeline(1600, modifier, onFinished) { t ->
        val unit = size.minDimension
        val out = 1f - window(t, .84f, 1f)
        veil(.82f * window(t, 0f, .15f) * out)
        val colors = listOf(MinimalPalette.accent, MinimalPalette.ink, MinimalPalette.accent)
        colors.forEachIndexed { i, color ->
            val phase = Standard.transform(window(t, i * .1f, i * .1f + .55f))
            if (phase > 0f) {
                val side = unit * (.1f + phase * (.36f + i * .1f))
                rotate(45f * (1f - phase)) {
                    drawRoundRect(
                        color.copy(alpha = out * (1f - phase * .55f)),
                        topLeft = center - Offset(side / 2, side / 2),
                        size = Size(side, side),
                        cornerRadius = CornerRadius(side * .22f),
                        style = Stroke(3.dp.toPx()),
                    )
                }
            }
        }
        val disc = Overshoot.transform(window(t, .3f, .55f))
        drawCircle(MinimalPalette.ink.copy(alpha = out), unit * .12f * disc)
        val tick = Path().apply {
            moveTo(center.x - unit * .055f, center.y + unit * .002f)
            lineTo(center.x - unit * .012f, center.y + unit * .045f)
            lineTo(center.x + unit * .062f, center.y - unit * .04f)
        }
        trace(tick, Standard.transform(window(t, .45f, .7f)), MinimalPalette.white.copy(alpha = out), 4.dp.toPx())
    }

/** Defeat: a hull tilts and sinks below a level line, which then fades. */
@Composable
internal fun DefeatSequence(modifier: Modifier, onFinished: () -> Unit) =
    Timeline(1600, modifier, onFinished) { t ->
        val unit = size.minDimension
        val out = 1f - window(t, .84f, 1f)
        veil(.82f * window(t, 0f, .15f) * out)
        val level = center.y + unit * .02f
        val sink = Standard.transform(window(t, .2f, .78f))
        val hullWidth = unit * .36f
        val hullHeight = unit * .085f
        val hullAlpha = (1f - window(t, .55f, .8f)) * out
        // The level line hides whatever has gone under it.
        clipRect(bottom = level) {
            rotate(-14f * sink, center) {
                drawRoundRect(
                    MinimalPalette.slate.copy(alpha = hullAlpha),
                    topLeft = Offset(center.x - hullWidth / 2, level - hullHeight - unit * .01f + sink * unit * .12f),
                    size = Size(hullWidth, hullHeight),
                    cornerRadius = CornerRadius(hullHeight / 2),
                )
            }
        }
        val lineHalf = unit * .3f * Standard.transform(window(t, .05f, .4f))
        drawLine(
            MinimalPalette.ink.copy(alpha = out),
            Offset(center.x - lineHalf, level), Offset(center.x + lineHalf, level),
            3.dp.toPx(), StrokeCap.Round,
        )
        repeat(3) { i ->
            val bubble = window(t, .45f + i * .08f, .8f + i * .05f)
            if (bubble in 0.001f..0.999f) {
                drawCircle(
                    MinimalPalette.muted.copy(alpha = (1f - bubble) * out),
                    unit * (.012f + i * .004f),
                    Offset(center.x + (i - 1) * unit * .06f, level + unit * .1f - bubble * unit * .09f),
                )
            }
        }
    }

private fun DrawScope.trace(path: Path, progress: Float, color: androidx.compose.ui.graphics.Color, width: Float) {
    if (progress <= 0f) return
    val measure = PathMeasure().apply { setPath(path, false) }
    val partial = Path()
    measure.getSegment(0f, measure.length * progress, partial, true)
    drawPath(partial, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
