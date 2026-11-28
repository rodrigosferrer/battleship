package com.battleship.theme.paper

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.battleship.theme.BoardCell
import com.battleship.theme.CellContent
import com.battleship.theme.Placement
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Shapes shared by the static cell marks and the animated effects, so both look like the same hand.

/** Spiral that fills in a dot, the way a pen inks a point. */
internal fun dotSpiral(center: Offset, radius: Float, seed: Int): List<Offset> {
    val turns = 3.2f
    val samples = 64
    return (0..samples).map {
        val t = it / samples.toFloat()
        val angle = t * turns * 2 * PI.toFloat() + noise(seed, 0)
        val r = radius * (1 - t * .97f) * (1 + .08f * noise(seed, it / 6))
        center + Offset(cos(angle) * r, sin(angle) * r)
    }
}

internal fun crossStrokes(box: Rect): List<List<Offset>> = listOf(
    line(Offset(box.left, box.top), Offset(box.right, box.bottom + box.height * .04f)),
    line(Offset(box.right + box.width * .03f, box.top - box.height * .02f), Offset(box.left, box.bottom)),
)

/** Back-and-forth scratch-out across a box, the classic tachón. */
internal fun scratchOut(box: Rect, passes: Int, seed: Int): List<Offset> = (0..passes * 2).map {
    val t = it / (passes * 2f)
    val x = box.left + box.width * t
    val y = if (it % 2 == 0) box.bottom else box.top
    Offset(x + box.width * .04f * noise(seed, it), y + box.height * .06f * noise(seed + 1, it))
}

/** Hand-drawn loop that overshoots its start, like circling an answer. */
internal fun loop(center: Offset, rx: Float, ry: Float, seed: Int): List<Offset> =
    ellipse(center, rx, ry, -2.2f, 2 * PI.toFloat() + .55f, seed, 40)

internal fun zigzag(box: Rect, teeth: Int): List<Offset> = (0..teeth * 2).map {
    Offset(box.left + box.width * it / (teeth * 2f), if (it % 2 == 0) box.bottom else box.top)
}

private fun Path.closedPolygon(points: List<Offset>) = apply {
    moveTo(points[0].x, points[0].y)
    points.drop(1).forEach { lineTo(it.x, it.y) }
    close()
}

/** A board cell: the printed notebook square plus whatever the player has inked on it. */
internal fun DrawScope.drawPaperCell(cell: BoardCell) {
    val unit = size.minDimension
    val w = pencilWidth(unit)
    drawRect(PaperInk.paper.copy(alpha = .93f))
    drawRect(PaperInk.rule.copy(alpha = .7f), style = Stroke(1f))
    val center = Offset(size.width / 2, size.height / 2)
    val inner = Rect(center, unit * .27f)
    when (val content = cell.content) {
        CellContent.Water -> Unit
        is CellContent.Ship -> drawShipPart(content.orientation, content.part)
        CellContent.Miss -> {
            val blob = dotSpiral(center, unit * .13f, 3)
            drawPath(Path().closedPolygon(ellipse(center, unit * .12f, unit * .115f, 0f, 6.3f, 5, 20)), PaperInk.ink)
            pencil(handPath(blob, 4, unit * .01f, pinEnds = false), PaperInk.ink, w * .9f)
        }
        CellContent.Hit -> crossStrokes(inner).forEachIndexed { i, s ->
            pencil(handPath(s, 11 + i, unit * .035f), PaperInk.ink, w * 1.7f)
        }
        CellContent.Sunk -> {
            val block = Rect(Offset(unit * .08f, unit * .08f), Offset(size.width - unit * .08f, size.height - unit * .08f))
            val clip = Path().apply { addRect(block) }
            hatch(clip, PaperInk.graphite.copy(alpha = .6f), unit / 7f, w * .55f, crossed = true)
            pencil(handPath(listOf(block.topLeft, block.topRight, block.bottomRight, block.bottomLeft, block.topLeft),
                23, unit * .015f, pinEnds = false), PaperInk.graphite, w * .8f)
            crossStrokes(inner).forEachIndexed { i, s ->
                pencil(handPath(s, 13 + i, unit * .025f), PaperInk.ink, w * 1.8f)
            }
        }
    }
    when (cell.placement) {
        Placement.Normal -> Unit
        Placement.Selected -> pencil(
            handPath(loop(center, unit * .43f, unit * .41f, 31), 32, unit * .02f, pinEnds = false),
            PaperInk.ink, w * 1.1f,
        )
        Placement.Invalid -> {
            drawRect(PaperInk.redPencil.copy(alpha = .1f))
            val teeth = Rect(Offset(unit * .12f, unit * .3f), Offset(size.width - unit * .12f, size.height - unit * .3f))
            pencil(handPath(zigzag(teeth, 3), 41, unit * .012f), PaperInk.redPencil, w * 1.05f)
            val frame = listOf(
                Offset(unit * .06f, unit * .06f), Offset(size.width - unit * .06f, unit * .06f),
                Offset(size.width - unit * .06f, size.height - unit * .06f),
                Offset(unit * .06f, size.height - unit * .06f), Offset(unit * .06f, unit * .1f),
            )
            pencil(handPath(frame, 42, unit * .02f, pinEnds = false), PaperInk.redPencil, w * .8f)
        }
        // Provisorio: sombreado suave a lápiz de grafito; Inválida es zigzag en lápiz rojo.
        Placement.Forbidden -> {
            val inset = unit * .1f
            val clip = Path().apply { addRect(Rect(Offset(inset, inset), Offset(size.width - inset, size.height - inset))) }
            hatch(clip, PaperInk.graphite.copy(alpha = .35f), unit / 5f, w * .5f, crossed = false)
        }
    }
}
