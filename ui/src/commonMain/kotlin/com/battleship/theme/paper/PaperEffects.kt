package com.battleship.theme.paper

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.battleship.res.*
import com.battleship.theme.BattleOutcome
import com.battleship.theme.ShotOutcome
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Effect timings follow their sounds (see tools/paper_sounds.py) so the pen and the audio move together.
private const val MISS_MS = 560
private const val HIT_MS = 720
private const val SUNK_MS = 1150
private const val VICTORY_MS = 1650
private const val DEFEAT_MS = 1800

@Composable
private fun rememberProgress(durationMs: Int, onFinished: () -> Unit): Animatable<Float, *> {
    val progress = remember { Animatable(0f) }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMs, easing = LinearEasing))
        finish()
    }
    return progress
}

/** Fades the drawing out over the last part of the animation. */
private fun fadeOut(progress: Float, start: Float = .82f) =
    if (progress < start) 1f else (1f - (progress - start) / (1f - start)).coerceIn(0f, 1f)

/** Soft paper wash so the mark reads on top of a busy board. */
private fun washBrush(center: Offset, radius: Float) = Brush.radialGradient(
    0f to PaperInk.paper.copy(alpha = .92f), .7f to PaperInk.paper.copy(alpha = .75f), 1f to Color.Transparent,
    center = center, radius = radius,
)

/** 0→1 over [from]..[to] of the animation, eased out (fast start, soft landing). */
private fun phase(progress: Float, from: Float, to: Float): Float {
    val t = ((progress - from) / (to - from)).coerceIn(0f, 1f)
    return 1f - (1f - t) * (1f - t)
}

private fun linear(progress: Float, from: Float, to: Float) = ((progress - from) / (to - from)).coerceIn(0f, 1f)

/** Visible while [progress] is inside [from]..[to], fading out over the last [tail] of the window. */
private fun window(progress: Float, from: Float, to: Float, tail: Float = .5f): Float {
    if (progress <= from || progress >= to) return 0f
    val fadeStart = to - (to - from) * tail
    return if (progress < fadeStart) 1f else (to - progress) / (to - fadeStart)
}

private fun direction(angle: Float) = Offset(cos(angle), sin(angle))

/** Jagged star for an explosion: [points] spikes between [inner] and [outer], uneven like a quick sketch. */
private fun starburst(center: Offset, inner: Float, outer: Float, points: Int, seed: Int): Path {
    val path = Path()
    for (i in 0 until points * 2) {
        val angle = (i + .3f * noise(seed, i)) * PI.toFloat() / points - PI.toFloat() / 2
        val r = if (i % 2 == 0) outer * (.82f + .18f * noise(seed + 1, i)) else inner * (1f + .15f * noise(seed + 2, i))
        val p = center + direction(angle) * r
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    path.close()
    return path
}

/** Small smoke curl: a loose spiral, the doodle for a puff of smoke. */
private fun curl(center: Offset, radius: Float, seed: Int, clockwise: Boolean): List<Offset> = (0..26).map {
    val t = it / 26f
    val turn = (if (clockwise) 1 else -1) * t * 1.6f * 2 * PI.toFloat() + noise(seed, 0) * 3f
    center + direction(turn) * (radius * (.25f + .75f * t))
}

/** A ripple or shock ring drawn in a few broken arcs, so it reads as pencil and not as a circle tool. */
private fun DrawScope.brokenRing(center: Offset, radius: Float, seed: Int, color: Color, width: Float, arcs: Int = 5) {
    if (radius <= 0f || color.alpha <= 0f) return
    val step = 2 * PI.toFloat() / arcs
    repeat(arcs) { i ->
        val points = ellipse(center, radius, radius, i * step + .35f * noise(seed, i), step * (.6f + .15f * noise(seed + 1, i)),
            seed + i, 8)
        val path = Path().apply {
            moveTo(points[0].x, points[0].y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Short radial strokes flying out of the impact. */
private fun DrawScope.shockDashes(
    center: Offset, count: Int, seed: Int, from: Float, to: Float, length: Float, color: Color, width: Float,
) {
    if (color.alpha <= 0f) return
    repeat(count) { i ->
        val dir = direction((i + .35f * noise(seed, i)) * 2 * PI.toFloat() / count)
        val reach = 1f - .18f * (i % 2)
        drawLine(color, center + dir * (from * reach), center + dir * ((from + length) * reach), width, StrokeCap.Round)
        drawLine(color.copy(alpha = color.alpha * .38f), center + dir * (from * reach) + Offset(width * .3f, -width * .25f),
            center + dir * ((from + length) * reach) + Offset(width * .3f, -width * .25f), width * .5f, StrokeCap.Round)
    }
}

/** Red-pencil explosion core: outlined jagged star with crossed shading, popping in at [scale]. */
private fun DrawScope.burstCore(burst: Path, center: Offset, scale: Float, alpha: Float, width: Float, spacing: Float) {
    if (scale <= 0f || alpha <= 0f) return
    scale(scale, center) {
        drawPath(burst, PaperInk.paper.copy(alpha = .85f * alpha))
        hatch(burst, PaperInk.redPencil.copy(alpha = .7f * alpha), spacing, width * .55f, crossed = true)
        pencil(burst, PaperInk.redPencil.copy(alpha = alpha), width)
    }
}

private val smokeAngles = listOf(-1.95f, -.6f, 2.6f, -2.9f, .9f)

private const val SPECIAL_MS = 900

/**
 * Special shots over their 3×3 area. Sonar: three pencil circles drawn outward from the centre,
 * then the square they swept is boxed in, and all fades. Bomb: the outline of the five-cell cross
 * is inked around the centre and fades, while each cell plays its own shot effect.
 */
@Composable
internal fun PaperSpecialEffect(bomb: Boolean, modifier: Modifier, onFinished: () -> Unit) {
    val progress = rememberProgress(SPECIAL_MS, onFinished)
    Spacer(modifier.drawWithCache {
        val cell = size.minDimension / 3f
        val center = Offset(size.width / 2, size.height / 2)
        val w = pencilWidth(cell).coerceAtLeast(1.dp.toPx())
        val strokes = if (bomb) {
            val a = cell * .42f
            val b = cell * 1.42f
            val outline = listOf(
                Offset(-a, -b), Offset(a, -b), Offset(a, -a), Offset(b, -a), Offset(b, a), Offset(a, a),
                Offset(a, b), Offset(-a, b), Offset(-a, a), Offset(-b, a), Offset(-b, -a), Offset(-a, -a), Offset(-a, -b),
            ).map { center + it }
            listOf(InkStroke(handPath(outline, 81, cell * .015f, pinEnds = false), 0f, .45f, PaperInk.redPencil, w * 1.3f))
        } else {
            List(3) { i ->
                val r = cell * (.5f + i * .45f)
                InkStroke(handPath(ellipse(center, r, r, -1.6f, 2 * PI.toFloat(), 82 + i, 32), 85 + i, cell * .01f, pinEnds = false),
                    i * .15f, .3f + i * .15f, PaperInk.graphite, w)
            } + InkStroke(
                handPath(listOf(Offset(.08f, .08f), Offset(2.92f, .08f), Offset(2.92f, 2.92f), Offset(.08f, 2.92f), Offset(.08f, .08f))
                    .map { Offset(it.x * cell, it.y * cell) }, 88, cell * .012f, pinEnds = false),
                .45f, .7f, PaperInk.ink, w,
            )
        }
        onDrawBehind {
            val p = progress.value
            val alpha = fadeOut(p, .7f)
            strokes.forEach { with(it) { draw(p, alpha) } }
        }
    })
}

/**
 * Hand-drawn shot effects. The area is the contract's 3×3 cells centred on the impact, never clipped, so
 * everything stays within 1.5 cells of the centre. The filled core stays within half a cell, so the effects
 * of a salvo on contiguous cells keep a gap between them; what goes further out is thin and fades.
 * Each effect ends on the same mark the cell keeps afterwards (see [missMark], [hitCross]).
 */
@Composable
internal fun PaperShotEffect(outcome: ShotOutcome, modifier: Modifier, onFinished: () -> Unit) {
    val duration = when (outcome) {
        ShotOutcome.Miss -> MISS_MS
        ShotOutcome.Hit -> HIT_MS
        ShotOutcome.Sunk -> SUNK_MS
    }
    val progress = rememberProgress(duration, onFinished)
    Spacer(modifier.drawWithCache {
        val cell = size.minDimension / 3f
        val center = Offset(size.width / 2, size.height / 2)
        val minWidth = 1.dp.toPx()
        val w = pencilWidth(cell).coerceAtLeast(minWidth)
        val thin = (w * .7f).coerceAtLeast(minWidth * .8f)
        val strokes = mutableListOf<InkStroke>()
        val smoke = mutableListOf<Pair<InkStroke, Offset>>()
        fun smokeCurls(count: Int, at: Float, drift: Float, from: Float, to: Float) = repeat(count) { i ->
            val dir = direction(smokeAngles[i])
            val path = handPath(curl(center + dir * cell * at, cell * .13f, 140 + i, i % 2 == 0), 150 + i,
                cell * .01f, pinEnds = false)
            smoke += InkStroke(path, from + i * .03f, to + i * .03f, PaperInk.graphite, thin) to dir * (cell * drift)
        }
        val burst = starburst(center, cell * .2f, cell * .5f, 8, 160)
        val bigBurst = starburst(center, cell * .5f, cell * .92f, 11, 170)
        when (outcome) {
            ShotOutcome.Miss -> {
                strokes += InkStroke(handPath(dotSpiral(center, cell * .17f, 3), 4, cell * .01f, pinEnds = false),
                    0f, .2f, PaperInk.ink, w * 2f)
                // Crown of the splash: short curved strokes thrown outwards.
                for (i in 0 until 8) {
                    val angle = i * PI.toFloat() / 4 + .25f * noise(120, i)
                    val dir = direction(angle)
                    val side = direction(angle + PI.toFloat() / 2) * (cell * (if (i % 2 == 0) .06f else -.06f))
                    val r1 = cell * (.56f + .08f * noise(121, i))
                    strokes += InkStroke(handPath(quad(center + dir * cell * .25f, center + dir * cell * .42f + side,
                        center + dir * r1), 122 + i, cell * .006f), .04f + i * .012f, .26f + i * .012f, PaperInk.ink, thin)
                }
            }
            ShotOutcome.Hit -> {
                hitCross(center, cell).forEachIndexed { i, path ->
                    val from = .2f + i * .14f
                    strokes += InkStroke(path, from, from + .14f, PaperInk.ink, w * 1.7f)
                }
                smokeCurls(3, .56f, .3f, .26f, .52f)
            }
            ShotOutcome.Sunk -> {
                strokes += InkStroke(handPath(loop(center, cell * .64f, cell * .6f, 175), 176, cell * .02f, pinEnds = false),
                    .5f, .7f, PaperInk.redPencil, w * 1.2f)
                hitCross(center, cell).forEachIndexed { i, path ->
                    val from = .34f + i * .08f
                    strokes += InkStroke(path, from, from + .08f, PaperInk.redPencil, w * 1.7f)
                }
                // The water closes over it: wavy lines below the cell.
                listOf(.72f to .62f, .9f to .42f, 1.06f to .24f).forEachIndexed { i, (dy, half) ->
                    val y = center.y + cell * dy
                    val points = (0..4 * 4).map { k ->
                        val t = k / 16f
                        Offset(center.x + cell * half * (2 * t - 1), y + cell * .06f * sin(t * 4 * PI.toFloat()))
                    }
                    strokes += InkStroke(handPath(points, 180 + i, cell * .01f), .62f + i * .06f, .78f + i * .06f,
                        PaperInk.ink, thin)
                }
                smokeCurls(5, .66f, .42f, .24f, .5f)
            }
        }
        onDrawBehind {
            val p = progress.value
            val alpha = fadeOut(p, .86f)
            when (outcome) {
                ShotOutcome.Miss -> {
                    brokenRing(center, cell * (.35f + .7f * phase(p, .08f, .75f)), 130,
                        PaperInk.ink.copy(alpha = .85f * window(p, .08f, .75f, .7f)), thin)
                    brokenRing(center, cell * (.3f + 1.08f * phase(p, .26f, .98f)), 131,
                        PaperInk.ink.copy(alpha = .7f * window(p, .26f, .98f, .7f)), thin * .9f, arcs = 6)
                    // Droplets fly out between the crown strokes and fall back as they shrink.
                    for (i in 0 until 7) {
                        val t = linear(p, .1f + i * .015f, .7f + i * .015f)
                        if (t <= 0f || t >= 1f) continue
                        val dir = direction((i + .5f) * 2 * PI.toFloat() / 7 + .3f * noise(132, i))
                        val reach = cell * (.5f + (.42f + .25f * noise(133, i)) * (1f - (1f - t) * (1f - t)))
                        val radius = (cell * (.075f - .035f * t)).coerceAtLeast(minWidth * .9f)
                        drawCircle(PaperInk.ink.copy(alpha = alpha * (if (t < .7f) 1f else (1f - t) / .3f)), radius,
                            center + dir * reach)
                    }
                    strokes.forEachIndexed { i, s ->
                        // The crown dries up; the dot stays, it is the cell's mark.
                        val a = if (i == 0) alpha else alpha * (1f - linear(p, .5f, .8f))
                        with(s) { draw(p, a) }
                    }
                    if (p >= .2f) missMark(center, cell, alpha)
                }
                ShotOutcome.Hit -> {
                    brokenRing(center, cell * (.5f + .85f * phase(p, .05f, .55f)), 161,
                        PaperInk.ink.copy(alpha = .9f * window(p, .05f, .55f, .7f)), thin)
                    val dashes = phase(p, .03f, .45f)
                    shockDashes(center, 10, 162, cell * (.52f + .55f * dashes), .3f, cell * (.28f - .1f * dashes),
                        PaperInk.ink.copy(alpha = window(p, .03f, .45f, .6f)), thin)
                    burstCore(burst, center, .35f + .65f * phase(p, 0f, .12f), window(p, 0f, .72f, .45f), w, cell / 7f)
                    smoke.forEach { (s, drift) ->
                        translate(drift.x * phase(p, .26f, 1f), drift.y * phase(p, .26f, 1f)) {
                            with(s) { draw(p, alpha * (1f - linear(p, .6f, .95f))) }
                        }
                    }
                    strokes.forEach { with(it) { draw(p, alpha) } }
                }
                ShotOutcome.Sunk -> {
                    brokenRing(center, cell * (.5f + .82f * phase(p, .04f, .48f)), 171,
                        PaperInk.ink.copy(alpha = .9f * window(p, .04f, .48f, .7f)), thin)
                    brokenRing(center, cell * (.4f + 1.02f * phase(p, .16f, .66f)), 172,
                        PaperInk.redPencil.copy(alpha = .85f * window(p, .16f, .66f, .7f)), thin, arcs = 7)
                    val dashes = phase(p, .08f, .5f)
                    shockDashes(center, 12, 173, cell * (.6f + .5f * dashes), .3f, cell * (.3f - .1f * dashes),
                        PaperInk.ink.copy(alpha = window(p, .08f, .5f, .6f)), thin)
                    // Second, bigger blast: only an outline, so it does not cover the neighbouring cells.
                    val big = window(p, .1f, .6f, .5f)
                    if (big > 0f) scale(.5f + .5f * phase(p, .1f, .24f), center) {
                        pencil(bigBurst, PaperInk.redPencil.copy(alpha = .8f * big), thin)
                    }
                    burstCore(burst, center, .35f + .65f * phase(p, 0f, .08f), window(p, 0f, .62f, .4f), w, cell / 7f)
                    smoke.forEach { (s, drift) ->
                        translate(drift.x * phase(p, .24f, 1f), drift.y * phase(p, .24f, 1f)) {
                            with(s) { draw(p, alpha * (1f - linear(p, .62f, .92f))) }
                        }
                    }
                    strokes.forEach { with(it) { draw(p, alpha) } }
                }
            }
        }
    })
}

/** Five-point star drawn in one stroke, a doodle in the margins. */
private fun star(center: Offset, radius: Float, rotation: Float): List<Offset> = (0..5).map {
    val angle = rotation - PI.toFloat() / 2 + it * 4 * PI.toFloat() / 5
    center + Offset(cos(angle) * radius, sin(angle) * radius)
}

/** Looping scribble, like angrily scribbling over a page. */
private fun scribble(box: Rect, loops: Int, seed: Int): List<Offset> = (0..loops * 12).map {
    val t = it / (loops * 12f)
    val angle = t * loops * 2 * PI.toFloat()
    val x = box.left + box.width * (t + .08f * cos(angle))
    val y = box.center.y + box.height * .5f * sin(angle) * (.7f + .3f * noise(seed, it / 5))
    Offset(x, y)
}

@Composable
internal fun PaperBattleEffect(outcome: BattleOutcome, modifier: Modifier, onFinished: () -> Unit) {
    val victory = outcome == BattleOutcome.Victory
    val progress = rememberProgress(if (victory) VICTORY_MS else DEFEAT_MS, onFinished)
    val ink = if (victory) PaperInk.ink else PaperInk.redPencil
    val text = stringResource(if (victory) Res.string.paper_stamp_victory else Res.string.paper_stamp_defeat)
    val landing = if (victory) .38f else .5f
    Box(modifier, contentAlignment = Alignment.Center) {
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val unit = size.minDimension
            val center = Offset(size.width / 2, size.height / 2)
            val w = pencilWidth(unit * .14f)
            val strokes = mutableListOf<InkStroke>()
            if (victory) {
                val spots = listOf(Offset(-.34f, -.3f), Offset(.33f, -.27f), Offset(-.3f, .3f), Offset(.35f, .28f))
                spots.forEachIndexed { i, o ->
                    val from = .05f + i * .08f
                    strokes += InkStroke(handPath(star(center + o * unit, unit * (.07f + .02f * (i % 2)), i * .4f),
                        90 + i, unit * .004f, pinEnds = false), from, from + .2f, PaperInk.ink, w)
                }
                val swirl = quad(center + Offset(-unit * .3f, unit * .16f), center + Offset(0f, unit * .26f),
                    center + Offset(unit * .3f, unit * .14f), 16)
                strokes += InkStroke(handPath(swirl, 99, unit * .01f), .55f, .75f, PaperInk.ink, w * 1.1f)
            } else {
                val area = Rect(center, unit * .36f)
                strokes += InkStroke(handPath(scribble(area, 9, 101), 102, unit * .006f, pinEnds = false),
                    .02f, .45f, PaperInk.graphite, w * 1.1f)
            }
            onDrawBehind {
                val p = progress.value
                val alpha = fadeOut(p, .86f)
                drawCircle(washBrush(center, unit * .55f), unit * .55f, center, alpha = alpha)
                strokes.forEach { with(it) { draw(p, alpha) } }
            }
        })
        // The stamp lands with a thump and, on defeat, gets crumpled a little.
        Box(
            Modifier
                .fillMaxWidth(.74f)
                .graphicsLayer {
                    val p = progress.value
                    val t = ((p - landing) / .08f).coerceIn(0f, 1f)
                    val crumple = if (!victory && p > landing + .15f) {
                        sin((p - landing) * 60f) * 2.2f * (1f - p)
                    } else 0f
                    alpha = if (p < landing) 0f else fadeOut(p, .86f)
                    val scale = 1.35f - .35f * t
                    scaleX = scale
                    scaleY = scale
                    rotationZ = (if (victory) -7f else 6f) + crumple
                }
                .drawBehind {
                    val unit = size.height
                    val w = 3.dp.toPx()
                    val outer = Rect(Offset(w, w), Size(size.width - 2 * w, size.height - 2 * w))
                    val inner = outer.inflate(-w * 1.6f)
                    fun box(r: Rect, seed: Int) = handPath(
                        listOf(r.topLeft, r.topRight, r.bottomRight, r.bottomLeft, r.topLeft + Offset(0f, w)),
                        seed, unit * .02f, pinEnds = false,
                    )
                    drawRect(PaperInk.paper, outer.topLeft, outer.size)
                    pencil(box(outer, 120), ink, w)
                    pencil(box(inner, 121), ink, w * .55f)
                }
                .drawWithContent {
                    drawContent()
                    // Worn rubber stamp: flecks of paper show through the ink.
                    val flecks = (size.width * size.height / 900f).toInt().coerceAtMost(260)
                    for (i in 0 until flecks) {
                        val x = (noise(131, i) + 1) / 2 * size.width
                        val y = (noise(137, i) + 1) / 2 * size.height
                        drawCircle(PaperInk.paper, (1.2f + noise(139, i)).dp.toPx() * .6f, Offset(x, y))
                    }
                }
                .padding(horizontal = 18.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text,
                style = MaterialTheme.typography.displayLarge.copy(color = ink, textAlign = TextAlign.Center),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 46.sp, stepSize = 2.sp),
            )
        }
    }
}
