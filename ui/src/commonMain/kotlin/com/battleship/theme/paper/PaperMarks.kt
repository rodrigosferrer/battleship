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

/** The X of a hit, shared by the cell mark and the end of the hit and sunk effects so they land on each other. */
internal fun hitCross(center: Offset, cell: Float): List<Path> =
    crossStrokes(Rect(center, cell * .27f)).mapIndexed { i, s -> handPath(s, 11 + i, cell * .035f) }

/** The inked dot of a miss, shared by the cell mark and the end of the splash. */
internal fun DrawScope.missMark(center: Offset, cell: Float, alpha: Float = 1f) {
    val ink = PaperInk.ink.copy(alpha = alpha)
    drawPath(Path().closedPolygon(ellipse(center, cell * .15f, cell * .145f, 0f, 6.3f, 5, 20)), ink)
    pencil(handPath(dotSpiral(center, cell * .16f, 3), 4, cell * .01f, pinEnds = false), ink, pencilWidth(cell) * .9f)
}

/**
 * What the sonar found, noted in ink: a small triangle (a buoy) where there is part of a ship, a
 * wave where there is water. Neither is a dot, a cross or a hatched block, so they never read as a
 * miss, a hit or a sunk ship.
 */
internal fun scanMark(center: Offset, cell: Float, ship: Boolean): List<Path> {
    val r = cell * .24f
    val points = if (ship) {
        listOf(
            center + Offset(0f, -r), center + Offset(r * .95f, r * .7f),
            center + Offset(-r * .95f, r * .7f), center + Offset(0f, -r),
        )
    } else {
        (0..16).map { center + Offset(r * (it / 8f - 1f), r * .3f * sin(it / 16f * 3 * PI.toFloat())) }
    }
    return listOf(handPath(points, if (ship) 61 else 62, cell * .012f, pinEnds = false))
}

/**
 * Hatching for the forbidden zone: wobbly graphite lines at the opposite diagonal from the hulls' shading,
 * full bleed and pinned at the cell edges, so they run on across neighbouring forbidden cells.
 */
private fun DrawScope.forbiddenHatch(cell: Float, width: Float) {
    val spacing = cell / 4f
    val color = PaperInk.graphite.copy(alpha = .5f)
    for (k in -3..3) {
        val d = k * spacing // line x - y = d
        val start = Offset(d.coerceAtLeast(0f), (-d).coerceAtLeast(0f))
        val end = Offset((cell + d).coerceAtMost(cell), (cell - d).coerceAtMost(cell))
        if ((end - start).getDistance() < spacing * .5f) continue
        pencil(handPath(line(start, end), 51 + k, cell * .025f), color, width)
    }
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
    when (val content = cell.content) {
        CellContent.Water -> Unit
        is CellContent.Ship -> drawShipPart(content.orientation, content.part)
        CellContent.Miss -> missMark(center, unit)
        is CellContent.Hit -> {
            // On the own board the pencilled hull stays under the ink cross: the fleet keeps its shape.
            content.ship?.let { drawShipPart(it.orientation, it.part) }
            hitCross(center, unit).forEach { pencil(it, PaperInk.ink, w * 1.7f) }
        }
        is CellContent.Sunk -> {
            val block = Rect(Offset(unit * .08f, unit * .08f), Offset(size.width - unit * .08f, size.height - unit * .08f))
            val clip = Path().apply { addRect(block) }
            hatch(clip, PaperInk.graphite.copy(alpha = .6f), unit / 7f, w * .55f, crossed = true)
            pencil(handPath(listOf(block.topLeft, block.topRight, block.bottomRight, block.bottomLeft, block.topLeft),
                23, unit * .015f, pinEnds = false), PaperInk.graphite, w * .8f)
            // Red pencil: a sunk ship must not read as one more hit, even on the 12 dp fleet board.
            hitCross(center, unit).forEach { pencil(it, PaperInk.redPencil, w * 1.7f) }
        }
        is CellContent.Scanned -> scanMark(center, unit, content.ship).forEach { pencil(it, PaperInk.ink, w * 1.2f) }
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
        // Graphite back-slash hatching with no fill: the water shows through. Invalid is red; Selected is a loop.
        Placement.Forbidden -> forbiddenHatch(unit, (w * .55f).coerceAtLeast(1f))
        // Pencilled in for later: a light graphite loop left open, where Selected is a closed ink loop.
        Placement.Queued -> pencil(
            handPath(ellipse(center, unit * .4f, unit * .38f, -1.9f, 1.55f * PI.toFloat(), 37, 32), 38, unit * .018f, pinEnds = false),
            PaperInk.graphite.copy(alpha = .6f), w * .7f,
        )
    }
}
