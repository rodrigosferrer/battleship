package com.battleship.theme.paper

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.battleship.theme.ShipOrientation
import com.battleship.theme.ShipPart
import kotlin.math.PI

/**
 * Maps ship coordinates to the screen. `along` runs from the bow in units of the ship's width;
 * `across` runs from 0 to 1. Vertical ships are the horizontal drawing rotated a quarter turn, bow on top.
 */
internal class ShipFrame(orientation: ShipOrientation, size: Size, offset: Offset = Offset.Zero) {
    private val horizontal = orientation == ShipOrientation.Horizontal
    private val origin = offset
    val width = if (horizontal) size.height else size.width

    fun p(along: Float, across: Float): Offset = origin + if (horizontal) {
        Offset(along * width, across * width)
    } else {
        Offset((1 - across) * width, along * width)
    }
}

private fun polygon(points: List<Offset>) = Path().apply {
    moveTo(points[0].x, points[0].y)
    points.drop(1).forEach { lineTo(it.x, it.y) }
    close()
}

internal fun pencilWidth(unit: Float) = (unit * .055f).coerceAtLeast(1.4f)

// --- Ship segments inside board cells -------------------------------------------------------

private const val TOP = .2f
private const val BOTTOM = .8f

/** One cell of a placed ship. Edges that touch a neighbour cell are pinned so the hull reads as one line. */
internal fun DrawScope.drawShipPart(orientation: ShipOrientation, part: ShipPart) {
    val f = ShipFrame(orientation, size)
    val unit = f.width
    val w = pencilWidth(unit)
    val wobble = unit * .018f
    val seed = 31 * part.ordinal + orientation.ordinal
    val outline: List<Offset>
    val strokes = mutableListOf<List<Offset>>()
    when (part) {
        ShipPart.Bow -> {
            val lower = quad(f.p(1f, BOTTOM), f.p(.42f, BOTTOM), f.p(.06f, .5f))
            val upper = quad(f.p(.06f, .5f), f.p(.42f, TOP), f.p(1f, TOP))
            outline = lower + upper
            strokes += lower + upper.drop(1)
        }
        ShipPart.Middle -> {
            outline = listOf(f.p(0f, TOP), f.p(1f, TOP), f.p(1f, BOTTOM), f.p(0f, BOTTOM))
            strokes += line(f.p(0f, TOP), f.p(1f, TOP))
            strokes += line(f.p(0f, BOTTOM), f.p(1f, BOTTOM))
        }
        ShipPart.Stern -> {
            val shape = listOf(f.p(0f, TOP), f.p(.74f, TOP)) +
                quad(f.p(.74f, TOP), f.p(.93f, TOP), f.p(.93f, .38f), 6) +
                listOf(f.p(.93f, .62f)) +
                quad(f.p(.93f, .62f), f.p(.93f, BOTTOM), f.p(.74f, BOTTOM), 6) +
                listOf(f.p(0f, BOTTOM))
            outline = shape
            strokes += shape
        }
    }
    val hull = polygon(outline)
    drawPath(hull, PaperInk.paper)
    hatch(hull, PaperInk.graphite.copy(alpha = .34f), unit / 5f, w * .45f)
    strokes.forEachIndexed { i, points -> pencil(handPath(points, seed + i, wobble), PaperInk.graphite, w) }
    when (part) {
        ShipPart.Middle -> {
            val hatchCover = ellipse(f.p(.5f, .5f), unit * .14f, unit * .14f, 0f, 2.1f * PI.toFloat(), seed + 7)
            drawPath(polygon(hatchCover), PaperInk.paper)
            pencil(handPath(hatchCover, seed + 9, wobble * .5f, pinEnds = false), PaperInk.graphite, w * .8f)
        }
        ShipPart.Bow -> pencil(
            handPath(line(f.p(.5f, .5f), f.p(.82f, .5f)), seed + 5, wobble * .4f), PaperInk.graphite, w * .7f,
        )
        ShipPart.Stern -> pencil(
            handPath(line(f.p(.6f, .36f), f.p(.6f, .64f)), seed + 5, wobble * .4f), PaperInk.graphite, w * .7f,
        )
    }
}

// --- Whole ships (fleet previews) -----------------------------------------------------------

private class HullShape(val top: Float, val bottom: Float, val bow: Float, val round: Float)

private fun hullFor(length: Int) = when (length) {
    5 -> HullShape(.14f, .86f, 1.15f, .06f)
    3 -> HullShape(.3f, .7f, .7f, .2f)
    2 -> HullShape(.24f, .76f, .75f, .14f)
    else -> HullShape(.2f, .8f, 1.0f, .12f)
}

private fun hullOutline(f: ShipFrame, length: Int, s: HullShape): List<Offset> {
    val end = length - .06f
    val mid = (s.top + s.bottom) / 2
    val tip = if (length == 3) .1f else .04f
    val tipAcross = if (length == 3) .5f else mid
    val stern = end - s.round * 1.4f
    return quad(f.p(tip, tipAcross), f.p(s.bow * .35f, s.top), f.p(s.bow, s.top)) +
        listOf(f.p(stern, s.top)) +
        quad(f.p(stern, s.top), f.p(end, s.top), f.p(end, s.top + s.round)) +
        listOf(f.p(end, s.bottom - s.round)) +
        quad(f.p(end, s.bottom - s.round), f.p(end, s.bottom), f.p(stern, s.bottom)) +
        listOf(f.p(s.bow, s.bottom)) +
        quad(f.p(s.bow, s.bottom), f.p(s.bow * .35f, s.bottom), f.p(tip, tipAcross))
}

/**
 * A complete ship. Each length has its own silhouette and deck details: 5 carrier, 4 battleship,
 * 3 submarine, 2 patrol boat (and a battleship variant for longer custom fleets).
 */
internal fun DrawScope.drawWholeShip(
    length: Int,
    orientation: ShipOrientation,
    frame: Size = size,
    offset: Offset = Offset.Zero,
) {
    val f = ShipFrame(orientation, frame, offset)
    val unit = f.width
    val w = pencilWidth(unit) * .9f
    val wobble = unit * .03f
    val seed = length * 101 + orientation.ordinal
    val shape = hullFor(length)
    val outline = hullOutline(f, length, shape)
    val hull = polygon(outline)
    drawPath(hull, PaperInk.paper)
    hatch(hull, PaperInk.graphite.copy(alpha = .3f), unit / 5f, w * .45f)
    pencil(handPath(outline, seed, wobble, pinEnds = false), PaperInk.graphite, w)

    fun stroke(points: List<Offset>, n: Int, width: Float = w * .8f, color: Color = PaperInk.graphite) =
        pencil(handPath(points, seed + n, wobble * .5f), color, width)

    fun block(a0: Float, a1: Float, c0: Float, c1: Float, n: Int, shaded: Boolean = true) {
        val box = listOf(f.p(a0, c0), f.p(a1, c0), f.p(a1, c1), f.p(a0, c1), f.p(a0, c0))
        val clip = polygon(box)
        drawPath(clip, PaperInk.paper)
        if (shaded) hatch(clip, PaperInk.graphite.copy(alpha = .55f), unit / 9f, w * .45f, crossed = true)
        stroke(box, n)
    }

    fun turret(a: Float, facing: Float, n: Int) {
        stroke(line(f.p(a, .5f), f.p(a + facing * .42f, .5f)), n + 1, w)
        val ring = ellipse(f.p(a, .5f), unit * .16f, unit * .16f, 0f, 2.15f * PI.toFloat(), seed + n)
        drawPath(polygon(ring), PaperInk.paper)
        pencil(handPath(ring, seed + n, wobble * .3f, pinEnds = false), PaperInk.graphite, w * .8f)
    }

    val last = length.toFloat()
    when (length) {
        5 -> {
            // Flat deck: dashed runway, deck-edge line and the island on the starboard side.
            var a = 1.15f
            while (a < last - .5f) {
                stroke(line(f.p(a, .56f), f.p(a + .28f, .56f)), (a * 10).toInt(), w * .7f)
                a += .5f
            }
            stroke(line(f.p(1.1f, .76f), f.p(last - .3f, .76f)), 40, w * .5f)
            block(last * .55f, last * .55f + .85f, .2f, .4f, 50)
        }
        3 -> {
            // Submarine: slim capsule, sail amidships, rudder cross at the stern.
            block(1.1f, 1.75f, .4f, .6f, 50)
            stroke(line(f.p(last - .5f, .36f), f.p(last - .5f, .64f)), 70, w * .7f)
            stroke(line(f.p(last - .25f, .44f), f.p(last - .25f, .56f)), 71, w * .7f)
            stroke(line(f.p(.6f, .5f), f.p(1.0f, .5f)), 72, w * .6f)
        }
        2 -> {
            // Patrol boat: cabin and mast.
            block(.95f, 1.45f, .36f, .64f, 50)
            val mast = ellipse(f.p(.65f, .5f), unit * .05f, unit * .05f, 0f, 6.3f, seed)
            drawPath(polygon(mast), PaperInk.graphite)
        }
        else -> {
            // Battleship: turrets fore and aft, superstructure with funnel.
            turret(1.05f, -1f, 10)
            turret(last - .9f, 1f, 20)
            block(last / 2 - .55f, last / 2 + .45f, .32f, .68f, 50)
            val funnel = ellipse(f.p(last / 2 + .05f, .5f), unit * .09f, unit * .09f, 0f, 6.5f, seed + 3)
            drawPath(polygon(funnel), PaperInk.paper)
            pencil(handPath(funnel, seed + 3, wobble * .3f, pinEnds = false), PaperInk.graphite, w * .8f)
            if (length > 5) turret(last / 2 + 1f, 1f, 30)
        }
    }
}
