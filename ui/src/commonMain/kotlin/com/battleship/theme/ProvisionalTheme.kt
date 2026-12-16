package com.battleship.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource

abstract class ProvisionalTheme(
    override val name: StringResource,
    override val description: StringResource,
    override val colors: ColorScheme,
    private val type: Typography,
    private val water: Color,
    private val damage: Color,
    private val lineSpacing: Int,
    private val pitch: Int,
) : BattleshipTheme {
    override val typography: Typography @Composable get() = type

    @Composable
    override fun Background(modifier: Modifier) {
        Canvas(modifier.background(Brush.verticalGradient(
            listOf(colors.surfaceVariant, colors.background, colors.background)
        ))) {
            val spacing = lineSpacing.dp.toPx()
            var y = spacing / 2
            while (y < size.height) {
                drawLine(colors.primary.copy(alpha = .065f), Offset(0f, y), Offset(size.width, y))
                y += spacing
            }
        }
    }

    override fun DrawScope.drawCell(cell: BoardCell) {
        val unit = size.minDimension
        val stroke = unit * .065f
        drawRect(water)
        drawRect(colors.onSurface.copy(alpha = .20f), style = Stroke(1f))
        when (val content = cell.content) {
            CellContent.Water -> Unit
            is CellContent.Ship -> hull(content.orientation, content.part, colors.primary)
            CellContent.Miss -> drawCircle(colors.onSurface, unit * .11f, style = Stroke(stroke))
            is CellContent.Hit -> {
                content.ship?.let { hull(it.orientation, it.part, colors.primary) }
                markHit(damage, stroke)
            }
            is CellContent.Scanned -> drawCircle(
                if (content.ship) colors.primary else colors.onSurface,
                unit * .2f,
                style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(unit * .1f, unit * .08f))),
            )
            CellContent.Sunk -> {
                drawRect(damage, Offset(stroke, stroke), Size(size.width - 2 * stroke, size.height - 2 * stroke))
                markHit(colors.background, stroke)
            }
        }
        when (cell.placement) {
            Placement.Normal -> Unit
            Placement.Selected -> drawRect(colors.secondary, style = Stroke(stroke * 2))
            // Provisorio: borde fino y punteado, más tenue que la selección.
            Placement.Queued -> drawRect(
                colors.secondary.copy(alpha = .6f),
                style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(unit * .12f, unit * .08f))),
            )
            Placement.Invalid -> {
                drawRect(damage.copy(alpha = .24f))
                drawRect(damage, style = Stroke(stroke * 2))
            }
            // Provisorio: rayado suave y neutro, sin borde, para no confundirse con Inválida.
            Placement.Forbidden -> clipRect {
                val step = unit * .22f
                var x = -size.height
                while (x < size.width) {
                    drawLine(colors.onSurface.copy(alpha = .28f), Offset(x, 0f), Offset(x + size.height, size.height), stroke * .6f)
                    x += step
                }
            }
        }
    }

    private fun DrawScope.markHit(color: Color, stroke: Float) {
        drawLine(color, Offset(size.width * .3f, size.height * .3f), Offset(size.width * .7f, size.height * .7f), stroke)
        drawLine(color, Offset(size.width * .7f, size.height * .3f), Offset(size.width * .3f, size.height * .7f), stroke)
    }

    private fun DrawScope.hull(orientation: ShipOrientation, part: ShipPart?, color: Color) {
        val horizontal = orientation == ShipOrientation.Horizontal
        fun point(along: Float, across: Float): Offset = if (horizontal) {
            Offset(along * size.width, across * size.height)
        } else {
            Offset(across * size.width, along * size.height)
        }
        val bow = part == null || part == ShipPart.Bow
        val stern = part == null || part == ShipPart.Stern
        val bevel = if (part == null) size.minDimension / size.maxDimension * .45f else .45f
        val outline = listOf(
            point(if (bow) .04f else 0f, if (bow) .5f else .22f),
            point(if (bow) bevel else 0f, .22f),
            point(if (stern) .94f else 1f, .22f),
            point(if (stern) .98f else 1f, if (stern) .35f else .22f),
            point(if (stern) .98f else 1f, if (stern) .65f else .78f),
            point(if (stern) .94f else 1f, .78f),
            point(if (bow) bevel else 0f, .78f),
        )
        drawPath(Path().apply {
            moveTo(outline.first().x, outline.first().y)
            outline.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }, color)
        val deck = point(.57f, .5f)
        val radius = size.minDimension * .08f
        drawRoundRect(colors.onPrimary, deck - Offset(radius, radius), Size(radius * 2, radius * 2),
            CornerRadius(radius / 3))
    }

    override fun DrawScope.drawShip(length: Int, orientation: ShipOrientation) {
        require(length in 2..10)
        hull(orientation, null, colors.primary)
    }

    @Composable
    override fun ShotEffect(outcome: ShotOutcome, modifier: Modifier, onFinished: () -> Unit) {
        val color = if (outcome == ShotOutcome.Miss) colors.secondary else damage
        Pulse(color, outcome.ordinal + 1, modifier, onFinished)
    }

    @Composable
    override fun BattleEffect(outcome: BattleOutcome, modifier: Modifier, onFinished: () -> Unit) {
        val victory = outcome == BattleOutcome.Victory
        Pulse(if (victory) colors.primary else damage, if (victory) 5 else 2, modifier, onFinished)
    }

    @Composable
    private fun Pulse(color: Color, rings: Int, modifier: Modifier, onFinished: () -> Unit) {
        val progress = remember { Animatable(0f) }
        val finish by rememberUpdatedState(onFinished)
        LaunchedEffect(Unit) {
            progress.animateTo(1f, tween(780))
            finish()
        }
        Canvas(modifier) {
            for (ring in 0 until rings) {
                val phase = (progress.value * 1.45f - ring * .1f).coerceIn(0f, 1f)
                val opacity = if (phase > 0f) 1f - phase else 0f
                drawCircle(color.copy(alpha = opacity), size.minDimension * (.06f + phase * .39f),
                    style = Stroke(2.dp.toPx()))
            }
        }
    }

    override fun sound(event: FeedbackEvent): String = when (event) {
        FeedbackEvent.Shot -> "files/fx_shot.wav"
        FeedbackEvent.Miss -> "files/fx_miss.wav"
        FeedbackEvent.Hit -> "files/fx_hit.wav"
        FeedbackEvent.Sunk -> "files/fx_sunk.wav"
        FeedbackEvent.Victory -> "files/fx_victory.wav"
        FeedbackEvent.Defeat -> "files/fx_defeat.wav"
        FeedbackEvent.Button -> "files/fx_button.wav"
    }

    override fun vibration(event: FeedbackEvent): LongArray = when (event) {
        FeedbackEvent.Button -> longArrayOf(0, 12L + pitch)
        FeedbackEvent.Shot -> longArrayOf(0, 22L + pitch)
        FeedbackEvent.Miss -> longArrayOf(0, 30L + pitch)
        FeedbackEvent.Hit -> longArrayOf(0, 85L + pitch)
        FeedbackEvent.Sunk -> longArrayOf(0, 95L + pitch, 50, 130)
        FeedbackEvent.Victory -> longArrayOf(0, 55, 40, 55, 45, 140L + pitch)
        FeedbackEvent.Defeat -> longArrayOf(0, 170L + pitch, 75, 70)
    }
}
