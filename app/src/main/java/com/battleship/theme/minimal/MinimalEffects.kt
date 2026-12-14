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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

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

// Shot effects live in the 3×3-cell area the board gives them: the target cell's centre is the
// canvas centre and one cell is a third of the canvas. Everything stays within 1.4 cells of the
// centre, so nothing is cut by the area's edge. The strong shapes sit inside the target cell and
// whatever travels outward is thin and fading, so contiguous shots in a salvo stay apart.
// Each effect ends on the same mark the cell shows underneath, so the hand-off is seamless.

internal const val MISS_MILLIS = 600
internal const val HIT_MILLIS = 600
internal const val SUNK_MILLIS = 860

/** Size of one board cell inside a shot-effect canvas. */
private val DrawScope.cell get() = size.minDimension / 3f

/** A proportional stroke that never gets thinner than [floor] on small boards. */
private fun DrawScope.stroke(fraction: Float, floor: Float = 1f) =
    max(cell * fraction, floor.dp.toPx())

private fun polar(radius: Float, degrees: Float) = (degrees * PI.toFloat() / 180f).let {
    Offset(cos(it) * radius, sin(it) * radius)
}

/** Water: a splash puff, two rings and a crown of drops open from the cell and fade. */
@Composable
internal fun MissSplash(modifier: Modifier, onFinished: () -> Unit) =
    Timeline(MISS_MILLIS, modifier, onFinished) { drawMissSplash(it) }

internal fun DrawScope.drawMissSplash(t: Float) {
    val p = MinimalPalette
    val u = cell
    val puff = Standard.transform(window(t, 0f, .25f))
    val puffAlpha = 1f - window(t, .15f, .55f)
    if (puffAlpha > 0f) {
        drawCircle(p.line.copy(alpha = puffAlpha), u * .55f * puff, center)
        drawCircle(p.white.copy(alpha = puffAlpha), u * .3f * puff, center)
    }
    // Outer ring leads, inner ring follows.
    val outer = Standard.transform(window(t, 0f, .8f))
    if (outer in 0.001f..0.999f) {
        drawCircle(
            p.muted.copy(alpha = (1f - outer) * .85f),
            radius = u * (.2f + outer * 1.12f),
            center = center,
            style = Stroke(stroke(.02f + .06f * (1f - outer))),
        )
    }
    val inner = Standard.transform(window(t, .18f, 1f))
    if (inner in 0.001f..0.999f) {
        drawCircle(
            p.dot.copy(alpha = (1f - inner) * .7f),
            radius = u * (.15f + inner * .8f),
            center = center,
            style = Stroke(stroke(.05f * (1f - inner) + .015f)),
        )
    }
    // Six drops on two radii, offset so they never line up with a neighbour's.
    val fly = Standard.transform(window(t, .04f, .75f))
    val dropAlpha = 1f - window(t, .5f, .85f)
    if (fly > 0f && dropAlpha > 0f) {
        repeat(6) { i ->
            val far = i % 2 == 0
            val reach = if (far) 1.12f else .82f
            val distance = u * (.25f + fly * (reach - .25f))
            val radius = max(u * (if (far) .085f else .065f) * (1f - fly * .6f), .9.dp.toPx())
            drawCircle(p.muted.copy(alpha = dropAlpha), radius, center + polar(distance, 30f + i * 60f))
        }
    }
}

/** Hit: a flash, coral shards burst outward with a ring, and the hit mark pops in. */
@Composable
internal fun HitBurst(modifier: Modifier, onFinished: () -> Unit) =
    Timeline(HIT_MILLIS, modifier, onFinished) { drawHitBurst(it) }

internal fun DrawScope.drawHitBurst(t: Float) {
    val p = MinimalPalette
    val u = cell
    flash(t, u * .55f, .18f, .45f)
    val ring = Standard.transform(window(t, .08f, .7f))
    if (ring in 0.001f..0.999f) {
        drawCircle(
            p.accent.copy(alpha = (1f - ring) * .9f),
            radius = u * (.42f + ring * .9f),
            center = center,
            style = Stroke(stroke(.09f * (1f - ring) + .01f)),
        )
    }
    val burst = Standard.transform(window(t, .04f, .66f))
    val shardAlpha = 1f - window(t, .5f, .82f)
    if (burst > 0f && shardAlpha > 0f) {
        repeat(8) { i ->
            val long = i % 2 == 0
            val angle = i * 45f
            val base = u * (.36f + burst * (if (long) .74f else .5f))
            val length = u * (if (long) .34f else .22f) * (1f - burst * .5f)
            val width = max(u * (if (long) .17f else .12f) * (1f - burst * .3f), 2.dp.toPx())
            shard(if (long) p.accent else p.slate, angle, base, length, width, shardAlpha)
        }
    }
    hitMark(Overshoot.transform(window(t, .1f, .38f)), window(t, .3f, .5f))
}

/** Sunk: a larger blast with a shockwave and debris; brackets lock on and the sunk mark lands. */
@Composable
internal fun SunkBlast(modifier: Modifier, onFinished: () -> Unit) =
    Timeline(SUNK_MILLIS, modifier, onFinished) { drawSunkBlast(it) }

internal fun DrawScope.drawSunkBlast(t: Float) {
    val p = MinimalPalette
    val u = cell
    flash(t, u * .8f, .16f, .42f)
    val wave = Standard.transform(window(t, .05f, .62f))
    if (wave in 0.001f..0.999f) {
        drawCircle(
            p.accent.copy(alpha = (1f - wave) * .95f),
            radius = u * (.5f + wave * .86f),
            center = center,
            style = Stroke(stroke(.13f * (1f - wave) + .015f, 1.2f)),
        )
    }
    val echo = Standard.transform(window(t, .2f, .88f))
    if (echo in 0.001f..0.999f) {
        drawCircle(
            p.ink.copy(alpha = (1f - echo) * .6f),
            radius = u * (.45f + echo * .8f),
            center = center,
            style = Stroke(stroke(.035f)),
        )
    }
    // Spinning debris: alternating ink and coral squares.
    val fly = Standard.transform(window(t, .06f, .74f))
    val debrisAlpha = 1f - window(t, .52f, .88f)
    if (fly > 0f && debrisAlpha > 0f) {
        repeat(8) { i ->
            val far = i % 2 == 0
            val at = center + polar(u * (.4f + fly * (if (far) .84f else .6f)), 22.5f + i * 45f)
            val side = max(u * (if (far) .16f else .12f) * (1f - fly * .55f), 1.5.dp.toPx())
            rotate(i * 25f + fly * 200f, at) {
                drawRect(
                    (if (far) p.ink else p.accent).copy(alpha = debrisAlpha),
                    topLeft = at - Offset(side / 2, side / 2),
                    size = Size(side, side),
                )
            }
        }
    }
    // Four corner brackets close in from the edge of the area onto the cell.
    val lock = Standard.transform(window(t, .38f, .72f))
    val lockAlpha = window(t, .38f, .5f) * (1f - window(t, .82f, 1f))
    if (lockAlpha > 0f) {
        val reach = u * (1.3f - lock * .68f)
        val arm = u * .28f
        val width = stroke(.07f, 1.2f)
        val color = p.ink.copy(alpha = lockAlpha)
        for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
            val corner = center + Offset(sx * reach, sy * reach)
            drawLine(color, corner, corner - Offset(sx * arm, 0f), width, StrokeCap.Round)
            drawLine(color, corner, corner - Offset(0f, sy * arm), width, StrokeCap.Round)
        }
    }
    sunkMark(Overshoot.transform(window(t, .1f, .42f)), window(t, .34f, .54f))
}

internal const val SPECIAL_MILLIS = 760

/**
 * Special shots over their 3×3 area. Sonar: two slate rings sweep out to the edge of the square,
 * whose dashed outline blinks in and fades. Bomb: a coral cross opens from the centre into the
 * four neighbours and fades, while each cell plays its own shot effect.
 */
@Composable
internal fun SpecialSweep(bomb: Boolean, modifier: Modifier, onFinished: () -> Unit) =
    Timeline(SPECIAL_MILLIS, modifier, onFinished) { if (bomb) drawBombCross(it) else drawSonarSweep(it) }

internal fun DrawScope.drawSonarSweep(t: Float) {
    val p = MinimalPalette
    val u = cell
    repeat(2) { i ->
        val ring = Standard.transform(window(t, i * .22f, .7f + i * .22f))
        if (ring in 0.001f..0.999f) {
            drawCircle(p.slate.copy(alpha = (1f - ring) * .8f), u * (.2f + ring * 1.25f), center, style = Stroke(stroke(.06f)))
        }
    }
    val box = window(t, 0f, .2f) * (1f - window(t, .6f, 1f))
    if (box > 0f) {
        val inset = u * .06f
        drawRect(
            p.slate.copy(alpha = box * .7f),
            topLeft = Offset(inset, inset),
            size = Size(size.width - 2 * inset, size.height - 2 * inset),
            style = Stroke(stroke(.05f)),
        )
    }
}

internal fun DrawScope.drawBombCross(t: Float) {
    val p = MinimalPalette
    val u = cell
    val reach = u * (.5f + Standard.transform(window(t, 0f, .4f)) * .95f)
    val alpha = 1f - window(t, .45f, 1f)
    if (alpha <= 0f) return
    val half = u * .3f
    for (horizontal in listOf(true, false)) {
        val (w, h) = if (horizontal) reach to half else half to reach
        drawRoundRect(
            p.accent.copy(alpha = alpha * .35f),
            topLeft = center - Offset(w, h),
            size = Size(w * 2, h * 2),
            cornerRadius = CornerRadius(half),
        )
        drawRoundRect(
            p.accent.copy(alpha = alpha),
            topLeft = center - Offset(w, h),
            size = Size(w * 2, h * 2),
            cornerRadius = CornerRadius(half),
            style = Stroke(stroke(.06f)),
        )
    }
}

/** A soft coral flash with a white core that grows over [grow] and is gone by [gone]. */
private fun DrawScope.flash(t: Float, radius: Float, grow: Float, gone: Float) {
    val alpha = 1f - window(t, grow * .7f, gone)
    if (alpha <= 0f) return
    val r = radius * Standard.transform(window(t, 0f, grow))
    drawCircle(MinimalPalette.accentSoft.copy(alpha = alpha), r, center)
    drawCircle(MinimalPalette.white.copy(alpha = alpha), r * .58f, center)
}

/** A flat triangle pointing outward at [angle], its base [base] away from the centre. */
private fun DrawScope.shard(color: Color, angle: Float, base: Float, length: Float, width: Float, alpha: Float) {
    val dir = polar(1f, angle)
    val side = Offset(-dir.y, dir.x) * (width / 2)
    val b = center + dir * base
    val path = Path().apply {
        moveTo(b.x + side.x, b.y + side.y)
        lineTo(b.x - side.x, b.y - side.y)
        val tip = b + dir * length
        lineTo(tip.x, tip.y)
        close()
    }
    drawPath(path, color.copy(alpha = alpha))
}

/** The cell's hit mark (coral disc, white cross) at [scale], its cross drawn up to [cross]. */
private fun DrawScope.hitMark(scale: Float, cross: Float) {
    val u = cell
    if (scale <= 0f) return
    drawCircle(MinimalPalette.accent, u * .37f * scale, center)
    markCross(MinimalPalette.white, u * .15f * scale, u * .085f, cross)
}

/** The cell's sunk mark (ink tile, coral cross) spinning in to rest at [scale]. */
private fun DrawScope.sunkMark(scale: Float, cross: Float) {
    val u = cell
    if (scale <= 0f) return
    val side = u * (1f - 2 * TILE_GAP) * scale
    rotate(45f * (1f - window(scale, 0f, 1f)), center) {
        drawRoundRect(
            MinimalPalette.ink,
            topLeft = center - Offset(side / 2, side / 2),
            size = Size(side, side),
            cornerRadius = CornerRadius(u * TILE_CORNER * scale),
        )
    }
    markCross(MinimalPalette.accent, u * .26f * scale, u * .085f, cross)
}

private fun DrawScope.markCross(color: Color, half: Float, width: Float, progress: Float) {
    if (progress <= 0f) return
    val first = window(progress, 0f, .5f)
    val second = window(progress, .5f, 1f)
    val a = center + Offset(-half, -half)
    drawLine(color, a, a + Offset(2 * half, 2 * half) * first, width, StrokeCap.Round)
    if (second > 0f) {
        val b = center + Offset(half, -half)
        drawLine(color, b, b + Offset(-2 * half, 2 * half) * second, width, StrokeCap.Round)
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

private fun DrawScope.trace(path: Path, progress: Float, color: Color, width: Float) {
    if (progress <= 0f) return
    val measure = PathMeasure().apply { setPath(path, false) }
    val partial = Path()
    measure.getSegment(0f, measure.length * progress, partial, true)
    drawPath(partial, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
