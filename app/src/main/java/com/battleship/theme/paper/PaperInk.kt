package com.battleship.theme.paper

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

// One palette and one pencil for everything the theme draws, so ships, marks and effects share a stroke.
internal object PaperInk {
    val paper = Color(0xFFF8F3E3)
    val paperShade = Color(0xFFEDE4CB)
    val rule = Color(0xFF8FB0D9)
    val margin = Color(0xFFE2898B)
    val ink = Color(0xFF1F3C96)
    val graphite = Color(0xFF45464D)
    val redPencil = Color(0xFFC43B32)
    val text = Color(0xFF26283A)
}

// Deterministic noise in [-1, 1]: the same drawing must look the same on every frame.
internal fun noise(seed: Int, index: Int): Float {
    var h = seed * 374_761_393 + index * 668_265_263
    h = (h xor (h ushr 13)) * 1_274_126_177
    h = h xor (h ushr 16)
    return (h and 0xFFFF) / 32_767.5f - 1f
}

private fun smoothNoise(seed: Int, x: Float): Float {
    val i = floor(x).toInt()
    val t = x - i
    val k = (1 - cos(t * PI.toFloat())) / 2
    return noise(seed, i) * (1 - k) + noise(seed, i + 1) * k
}

/**
 * Turns a polyline into a hand-drawn stroke: a slow, smooth wobble perpendicular to the line.
 * With [pinEnds] the wobble fades to zero at both ends, so strokes from neighbouring cells meet exactly.
 */
internal fun handPath(
    points: List<Offset>,
    seed: Int,
    amplitude: Float,
    pinEnds: Boolean = true,
    closed: Boolean = false,
): Path {
    val path = Path()
    if (points.size < 2) return path
    val lengths = FloatArray(points.size)
    for (i in 1 until points.size) {
        lengths[i] = lengths[i - 1] + (points[i] - points[i - 1]).getDistance()
    }
    val total = lengths.last()
    if (total <= 0f) return path
    val wavelength = (amplitude * 14f).coerceAtLeast(1f)
    val steps = ceil(total / (amplitude * 3f).coerceAtLeast(1.5f)).toInt().coerceIn(2, 240)
    var segment = 1
    val out = ArrayList<Offset>(steps + 1)
    for (s in 0..steps) {
        val distance = total * s / steps
        while (segment < points.lastIndex && lengths[segment] < distance) segment++
        val a = points[segment - 1]
        val b = points[segment]
        val span = (lengths[segment] - lengths[segment - 1]).coerceAtLeast(1e-3f)
        val t = ((distance - lengths[segment - 1]) / span).coerceIn(0f, 1f)
        val base = a + (b - a) * t
        val d = b - a
        val len = hypot(d.x, d.y).coerceAtLeast(1e-3f)
        val normal = Offset(-d.y / len, d.x / len)
        val envelope = if (pinEnds) sin(PI.toFloat() * distance / total) else 1f
        out += base + normal * (amplitude * envelope * smoothNoise(seed, distance / wavelength))
    }
    path.moveTo(out[0].x, out[0].y)
    for (i in 1 until out.lastIndex) {
        val mid = (out[i] + out[i + 1]) / 2f
        path.quadraticTo(out[i].x, out[i].y, mid.x, mid.y)
    }
    path.lineTo(out.last().x, out.last().y)
    if (closed) path.close()
    return path
}

internal fun line(from: Offset, to: Offset): List<Offset> = listOf(from, to)

internal fun quad(from: Offset, control: Offset, to: Offset, samples: Int = 12): List<Offset> =
    (0..samples).map {
        val t = it / samples.toFloat()
        from * ((1 - t) * (1 - t)) + control * (2 * t * (1 - t)) + to * (t * t)
    }

internal fun ellipse(center: Offset, rx: Float, ry: Float, from: Float, sweep: Float, seed: Int, samples: Int = 28) =
    (0..samples).map {
        val angle = from + sweep * it / samples
        val r = 1f + .06f * noise(seed, it / 4)
        center + Offset(cos(angle) * rx * r, sin(angle) * ry * r)
    }

/** The pencil: a firm stroke plus a lighter, offset second pass, like graphite or a ballpoint on paper. */
internal fun DrawScope.pencil(path: Path, color: Color, width: Float) {
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    translate(width * .28f, -width * .22f) {
        drawPath(
            path, color.copy(alpha = color.alpha * .38f),
            style = Stroke(width * .5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * Pencil shading at 45° in screen space. The phase is anchored to the drawing origin and [spacing] divides
 * the cell size, so shading continues across cells.
 */
internal fun DrawScope.hatch(clip: Path, color: Color, spacing: Float, width: Float, crossed: Boolean = false) {
    clipPath(clip) {
        val extent = size.width + size.height
        var c = 0f
        while (c <= extent) {
            drawLine(color, Offset(c, 0f), Offset(c - size.height, size.height), width, StrokeCap.Round)
            if (crossed) {
                drawLine(color, Offset(c - size.height, 0f), Offset(c, size.height), width, StrokeCap.Round)
            }
            c += spacing
        }
    }
}

/** A stroke that draws itself between [from] and [to] of an animation's progress. */
internal class InkStroke(
    val path: Path,
    val from: Float,
    val to: Float,
    val color: Color,
    val width: Float,
) {
    private val measure = PathMeasure().apply { setPath(path, false) }
    private val length = measure.length
    private val segment = Path()

    fun DrawScope.draw(progress: Float, alpha: Float = 1f) {
        val fraction = ((progress - from) / (to - from)).coerceIn(0f, 1f)
        if (fraction <= 0f || alpha <= 0f) return
        val ink = color.copy(alpha = color.alpha * alpha)
        if (fraction >= 1f) {
            pencil(path, ink, width)
        } else {
            segment.reset()
            measure.getSegment(0f, length * fraction, segment, true)
            pencil(segment, ink, width)
        }
    }
}
