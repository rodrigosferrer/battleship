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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.battleship.R
import com.battleship.theme.BattleOutcome
import com.battleship.theme.ShipOrientation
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

@Composable
internal fun PaperShotEffect(outcome: ShotOutcome, modifier: Modifier, onFinished: () -> Unit) {
    val duration = when (outcome) {
        ShotOutcome.Miss -> MISS_MS
        ShotOutcome.Hit -> HIT_MS
        ShotOutcome.Sunk -> SUNK_MS
    }
    val progress = rememberProgress(duration, onFinished)
    Spacer(modifier.drawWithCache {
        val unit = size.minDimension * .26f
        val center = Offset(size.width / 2, size.height / 2)
        val w = pencilWidth(unit) * 1.1f
        val strokes = mutableListOf<InkStroke>()
        var shipSize = Size.Zero
        var shipOrigin = Offset.Zero
        when (outcome) {
            ShotOutcome.Miss -> {
                strokes += InkStroke(handPath(dotSpiral(center, unit * .3f, 7), 8, unit * .01f, pinEnds = false),
                    .05f, .55f, PaperInk.ink, w * 3f)
                for (i in 0 until 6) {
                    val angle = i * PI.toFloat() / 3 + .3f
                    val dir = Offset(cos(angle), sin(angle))
                    strokes += InkStroke(handPath(line(center + dir * unit * .5f, center + dir * unit * .72f),
                        50 + i, unit * .01f), .55f + i * .02f, .7f + i * .02f, PaperInk.ink, w * .8f)
                }
            }
            ShotOutcome.Hit -> {
                crossStrokes(Rect(center, unit * .5f)).forEachIndexed { i, s ->
                    val (from, to) = if (i == 0) .02f to .26f else .34f to .6f
                    strokes += InkStroke(handPath(s, 61 + i, unit * .03f), from, to, PaperInk.ink, w * 2.4f)
                }
                for (i in 0 until 5) {
                    val angle = -PI.toFloat() / 2 + (i - 2) * .45f
                    val dir = Offset(cos(angle), sin(angle))
                    strokes += InkStroke(handPath(line(center + dir * unit * .78f, center + dir * unit * 1.02f),
                        70 + i, unit * .01f), .6f, .7f, PaperInk.ink, w * .8f)
                }
            }
            ShotOutcome.Sunk -> {
                val cell = unit * .8f
                shipSize = Size(cell * 3, cell)
                shipOrigin = center - Offset(shipSize.width / 2, shipSize.height / 2)
                val box = Rect(shipOrigin, shipSize).inflate(-cell * .12f)
                strokes += InkStroke(handPath(scratchOut(box, 9, 81), 82, cell * .02f), .38f, .8f,
                    PaperInk.ink, w * 1.2f)
                strokes += InkStroke(handPath(line(box.centerLeft - Offset(cell * .25f, 0f),
                    box.centerRight + Offset(cell * .25f, 0f)), 83, cell * .04f), .8f, .9f, PaperInk.ink, w * 1.6f)
            }
        }
        onDrawBehind {
            val p = progress.value
            val alpha = fadeOut(p)
            drawCircle(washBrush(center, unit * 1.5f), unit * 1.5f, center, alpha = alpha)
            if (outcome == ShotOutcome.Sunk) {
                // The ship sketch appears first, then gets crossed out.
                val sketch = (p / .3f).coerceIn(0f, 1f) * alpha
                if (sketch > 0f) {
                    drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { this.alpha = sketch })
                    drawWholeShip(3, ShipOrientation.Horizontal, shipSize, shipOrigin)
                    drawContext.canvas.restore()
                }
            }
            strokes.forEach { with(it) { draw(p, alpha) } }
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
    val text = stringResource(if (victory) R.string.paper_stamp_victory else R.string.paper_stamp_defeat)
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
