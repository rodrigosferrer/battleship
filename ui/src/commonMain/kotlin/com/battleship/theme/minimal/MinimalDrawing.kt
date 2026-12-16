package com.battleship.theme.minimal

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import com.battleship.theme.BoardCell
import com.battleship.theme.CellContent
import com.battleship.theme.Placement
import com.battleship.theme.ShipOrientation
import com.battleship.theme.ShipPart
import kotlin.math.PI
import kotlin.math.max

// Proportions relative to the cell's shorter side.
internal const val TILE_GAP = .07f
internal const val TILE_CORNER = .2f
private const val HULL_HALF_WIDTH = .27f
private const val STERN_CORNER = .09f
private const val PORTHOLE = .075f
// Hit mark over a hull: just inside the hull's beam, so the hull's outline still shows around it.
private const val HULL_HIT_RADIUS = .24f

private fun DrawScope.tile(): RoundRect {
    val unit = size.minDimension
    val gap = unit * TILE_GAP
    return RoundRect(
        Rect(gap, gap, size.width - gap, size.height - gap),
        CornerRadius(unit * TILE_CORNER),
    )
}

private fun DrawScope.fillTile(color: androidx.compose.ui.graphics.Color) {
    drawPath(Path().apply { addRoundRect(tile()) }, color)
}

/**
 * Each state has its own shape, not just its own colour:
 * water = empty tile, miss = small grey dot, hit = coral disc with a white cross (a smaller one over
 * the hull on the own board),
 * sunk = full ink square with a coral cross, ship = rounded hull with a porthole,
 * selected = thick ink ring around the tile, invalid = diagonal coral hatching,
 * forbidden = sparse grey "\" hatching with a dashed outline (see [drawForbiddenZone]),
 * scanned by the sonar = dashed slate ring, with a solid slate diamond inside if a ship is there.
 */
internal fun DrawScope.drawMinimalCell(cell: BoardCell) {
    val p = MinimalPalette
    val unit = size.minDimension
    val center = Offset(size.width / 2, size.height / 2)
    when (val content = cell.content) {
        CellContent.Water -> fillTile(p.water)
        is CellContent.Ship -> {
            fillTile(p.water)
            hullSegment(content.orientation, content.part)
        }
        CellContent.Miss -> {
            fillTile(p.water)
            // Floor so the dot still reads on ~12 dp fleet cells; capped at 0.2 of the cell.
            drawCircle(p.dot, max(unit * .12f, minOf(2.dp.toPx(), unit * .2f)), center)
        }
        is CellContent.Hit -> {
            fillTile(p.water)
            val ship = content.ship
            if (ship == null) {
                drawCircle(p.accent, unit * .37f, center)
                cross(p.white, unit * .15f, unit * .085f)
            } else {
                // Own board: the hull stays visible and a smaller hit mark sits inside its beam.
                hullSegment(ship.orientation, ship.part)
                drawCircle(p.accent, unit * HULL_HIT_RADIUS, center)
                cross(p.white, unit * .1f, unit * .065f)
            }
        }
        is CellContent.Sunk -> {
            fillTile(p.ink)
            cross(p.accent, unit * .26f, unit * .085f)
        }
        is CellContent.Scanned -> {
            fillTile(p.water)
            scanMark(content.ship)
        }
    }
    when (cell.placement) {
        Placement.Normal -> Unit
        Placement.Selected -> {
            val stroke = unit * .085f
            val inset = stroke / 2
            drawRoundRect(
                p.ink,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = CornerRadius(unit * (TILE_CORNER + .04f)),
                style = Stroke(stroke),
            )
            val inner = unit * (TILE_GAP + .05f)
            drawRoundRect(
                p.white,
                topLeft = Offset(inner, inner),
                size = Size(size.width - 2 * inner, size.height - 2 * inner),
                cornerRadius = CornerRadius(unit * (TILE_CORNER - .04f)),
                style = Stroke(unit * .03f),
            )
        }
        Placement.Invalid -> {
            val outline = tile()
            clipPath(Path().apply { addRoundRect(outline) }) {
                val step = unit * .2f
                var x = -size.height
                while (x < size.width) {
                    drawLine(
                        p.accent.copy(alpha = .85f),
                        Offset(x, size.height), Offset(x + size.height, 0f),
                        strokeWidth = unit * .055f,
                    )
                    x += step
                }
            }
            drawPath(Path().apply { addRoundRect(outline) }, p.accent, style = Stroke(unit * .06f))
        }
        Placement.Forbidden -> drawForbiddenZone()
        Placement.Queued -> drawQueued()
    }
}

/**
 * Sonar mark: a dashed ring (nothing else on the board is dashed and round), with a solid slate
 * diamond when the sonar found part of a ship. Hollow and grey for water, so it never reads as a hit.
 */
private fun DrawScope.scanMark(ship: Boolean) {
    val p = MinimalPalette
    val unit = size.minDimension
    val radius = unit * .32f
    val dash = 2 * PI.toFloat() * radius / 12
    drawCircle(
        p.slate,
        radius,
        center,
        style = Stroke(max(unit * .06f, 1f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash * .6f, dash * .4f))),
    )
    if (!ship) return
    val r = unit * .17f
    drawPath(
        Path().apply {
            moveTo(center.x, center.y - r)
            lineTo(center.x + r, center.y)
            lineTo(center.x, center.y + r)
            lineTo(center.x - r, center.y)
            close()
        },
        p.slate,
    )
}

/**
 * Target marked while the rival plays (remote match), fired on the player's own turn. Lighter than
 * Selected and told apart by shape: four thin corner brackets and a hollow centre ring, no full
 * outline (Selected is a thick solid frame, Forbidden a dashed one with hatching).
 */
private fun DrawScope.drawQueued() {
    val p = MinimalPalette
    val unit = size.minDimension
    val color = p.ink.copy(alpha = .55f)
    val stroke = max(unit * .045f, 1f)
    val inset = unit * (TILE_GAP + .06f)
    val arm = unit * .2f
    val w = size.width
    val h = size.height
    listOf(
        Offset(inset, inset) to Offset(1f, 1f),
        Offset(w - inset, inset) to Offset(-1f, 1f),
        Offset(inset, h - inset) to Offset(1f, -1f),
        Offset(w - inset, h - inset) to Offset(-1f, -1f),
    ).forEach { (corner, dir) ->
        drawLine(color, corner, corner + Offset(arm * dir.x, 0f), stroke, StrokeCap.Round)
        drawLine(color, corner, corner + Offset(0f, arm * dir.y), stroke, StrokeCap.Round)
    }
    drawCircle(color, unit * .11f, Offset(w / 2, h / 2), style = Stroke(stroke))
}

/**
 * Forbidden zone during placement (cells touching a placed ship when ships may not touch).
 * Told apart from Invalid by pattern, not only colour: a light slate shade with sparse, thin
 * hatching in the opposite direction (\ instead of /) and a dashed outline instead of a solid
 * coral one. The water tile stays visible underneath, so the cell still reads as water.
 */
internal fun DrawScope.drawForbiddenZone() {
    val p = MinimalPalette
    val unit = size.minDimension
    val outline = tile()
    val shape = Path().apply { addRoundRect(outline) }
    drawPath(shape, p.slate.copy(alpha = .08f))
    clipPath(shape) {
        val step = unit * .28f
        var x = 0f
        while (x < size.width + size.height) {
            drawLine(
                p.slate.copy(alpha = .42f),
                Offset(x - size.height, 0f), Offset(x, size.height),
                strokeWidth = max(unit * .035f, 1f),
            )
            x += step
        }
    }
    val inset = unit * .05f
    drawRoundRect(
        p.slate.copy(alpha = .7f),
        topLeft = Offset(outline.left + inset, outline.top + inset),
        size = Size(outline.width - 2 * inset, outline.height - 2 * inset),
        cornerRadius = CornerRadius(unit * (TILE_CORNER - .05f)),
        style = Stroke(
            max(unit * .04f, 1f),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(unit * .11f, unit * .09f)),
        ),
    )
}

private fun DrawScope.cross(color: androidx.compose.ui.graphics.Color, half: Float, stroke: Float) {
    val c = Offset(size.width / 2, size.height / 2)
    drawLine(color, c + Offset(-half, -half), c + Offset(half, half), stroke, StrokeCap.Round)
    drawLine(color, c + Offset(half, -half), c + Offset(-half, half), stroke, StrokeCap.Round)
}

/** One cell of a ship on the board. Middles run edge to edge so the hull reads continuous. */
private fun DrawScope.hullSegment(orientation: ShipOrientation, part: ShipPart) {
    val p = MinimalPalette
    val unit = size.minDimension
    val horizontal = orientation == ShipOrientation.Horizontal
    val along = if (horizontal) size.width else size.height
    val half = unit * HULL_HALF_WIDTH
    // Bow (left / top) is a full half-circle; stern (right / bottom) is a softer square end.
    val start = if (part == ShipPart.Bow) along * .12f else 0f
    val end = if (part == ShipPart.Stern) along * .88f else along
    val startRadius = if (part == ShipPart.Bow) half else 0f
    val endRadius = if (part == ShipPart.Stern) unit * STERN_CORNER else 0f
    val acrossCenter = (if (horizontal) size.height else size.width) / 2
    val rect = if (horizontal) {
        Rect(start, acrossCenter - half, end, acrossCenter + half)
    } else {
        Rect(acrossCenter - half, start, acrossCenter + half, end)
    }
    val s = CornerRadius(startRadius)
    val e = CornerRadius(endRadius)
    val shape = if (horizontal) {
        RoundRect(rect, topLeft = s, bottomLeft = s, topRight = e, bottomRight = e)
    } else {
        RoundRect(rect, topLeft = s, topRight = s, bottomLeft = e, bottomRight = e)
    }
    drawPath(Path().apply { addRoundRect(shape) }, p.slate)
    val centerAlong = if (part == ShipPart.Bow) (start + along) / 2 + along * .04f else along / 2
    val porthole = if (horizontal) Offset(centerAlong, acrossCenter) else Offset(acrossCenter, centerAlong)
    drawCircle(p.white, unit * PORTHOLE, porthole)
}

/**
 * Whole ship in a length:1 (or 1:length) frame: round bow first, squarer stern last.
 * One porthole per cell, so each length reads at a glance by its count.
 */
internal fun DrawScope.drawMinimalShip(length: Int, orientation: ShipOrientation) {
    val p = MinimalPalette
    val horizontal = orientation == ShipOrientation.Horizontal
    val unit = size.minDimension
    val along = if (horizontal) size.width else size.height
    val cell = along / length
    val half = unit * .36f
    val acrossCenter = unit / 2
    val bow = CornerRadius(half)
    val stern = CornerRadius(unit * .12f)
    val inset = unit * .04f
    val rect = if (horizontal) {
        Rect(inset, acrossCenter - half, along - inset, acrossCenter + half)
    } else {
        Rect(acrossCenter - half, inset, acrossCenter + half, along - inset)
    }
    val shape = if (horizontal) {
        RoundRect(rect, topLeft = bow, bottomLeft = bow, topRight = stern, bottomRight = stern)
    } else {
        RoundRect(rect, topLeft = bow, topRight = bow, bottomLeft = stern, bottomRight = stern)
    }
    drawPath(Path().apply { addRoundRect(shape) }, p.slate)

    fun at(a: Float) = if (horizontal) Offset(a, acrossCenter) else Offset(acrossCenter, a)
    repeat(length) { index ->
        drawCircle(p.white, unit * .11f, at(cell * (index + .5f)))
    }
}
