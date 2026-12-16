package com.battleship.theme.naval

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.battleship.theme.ShipPart
import com.battleship.theme.naval.NavalPalette as P

/**
 * Marco de dibujo de un barco visto desde arriba.
 *
 * `a` avanza a lo largo del barco en casillas (0 = proa) y `c` cruza la manga de 0 a 1.
 * Con la orientación vertical se transponen los ejes, así cada silueta se define una sola
 * vez y la proa queda arriba o a la izquierda, como pide el contrato.
 */
internal class HullFrame(val origin: Offset, val unit: Float, val horizontal: Boolean) {
    fun p(a: Float, c: Float): Offset =
        if (horizontal) Offset(origin.x + a * unit, origin.y + c * unit)
        else Offset(origin.x + c * unit, origin.y + a * unit)

    fun len(value: Float) = value * unit

    /** Ángulo, en el sistema del lienzo, de un vector que apunta hacia la proa. */
    val towardBow: Offset get() = if (horizontal) Offset(-1f, 0f) else Offset(0f, -1f)

    fun path(build: PathScope.() -> Unit): Path = Path().also { PathScope(this, it).build() }

    class PathScope(private val frame: HullFrame, val path: Path) {
        fun move(a: Float, c: Float) = frame.p(a, c).let { path.moveTo(it.x, it.y) }
        fun line(a: Float, c: Float) = frame.p(a, c).let { path.lineTo(it.x, it.y) }
        fun curve(a1: Float, c1: Float, a2: Float, c2: Float, a: Float, c: Float) {
            val p1 = frame.p(a1, c1)
            val p2 = frame.p(a2, c2)
            val p3 = frame.p(a, c)
            path.cubicTo(p1.x, p1.y, p2.x, p2.y, p3.x, p3.y)
        }
        fun close() = path.close()
    }
}

/** Casco de proa afilada y popa de espejo redondeado, para buques de superficie. */
private fun HullFrame.surfaceHull(length: Float, beam: Float, bow: Float): Path {
    val top = .5f - beam
    val bottom = .5f + beam
    return path {
        move(.04f, .5f)
        curve(.18f, .5f - beam * .62f, bow * .5f, top, bow, top)
        line(length - .3f, top)
        curve(length - .1f, top, length - .05f, top + beam * .18f, length - .05f, .5f - beam * .55f)
        line(length - .05f, .5f + beam * .55f)
        curve(length - .05f, bottom - beam * .18f, length - .1f, bottom, length - .3f, bottom)
        line(bow, bottom)
        curve(bow * .5f, bottom, .18f, .5f + beam * .62f, .04f, .5f)
        close()
    }
}

private fun HullFrame.submarineHull(length: Float, beam: Float): Path = path {
    move(.05f, .5f)
    curve(.08f, .5f - beam * .9f, .45f, .5f - beam, .85f, .5f - beam)
    line(length - 1f, .5f - beam)
    curve(length - .45f, .5f - beam, length - .2f, .5f - beam * .5f, length - .05f, .5f)
    curve(length - .2f, .5f + beam * .5f, length - .45f, .5f + beam, length - 1f, .5f + beam)
    line(.85f, .5f + beam)
    curve(.45f, .5f + beam, .08f, .5f + beam * .9f, .05f, .5f)
    close()
}

/** Cubierta de vuelo asimétrica del portaaviones: pista en ángulo hacia babor. */
private fun HullFrame.carrierDeck(length: Float, beam: Float): Path = path {
    move(.1f, .5f - beam * .42f)
    curve(.25f, .5f - beam * .9f, .5f, .5f - beam, .9f, .5f - beam)
    line(length - .14f, .5f - beam)
    line(length - .05f, .5f - beam * .78f)
    line(length - .05f, .5f + beam * .78f)
    line(length - .14f, .5f + beam)
    line(1.2f, .5f + beam)
    line(.55f, .5f + beam * .92f)
    curve(.3f, .5f + beam * .85f, .12f, .5f + beam * .5f, .1f, .5f + beam * .1f)
    close()
}

private fun DrawScope.paintHull(frame: HullFrame, hull: Path, light: Color, mid: Color, shade: Color) {
    val shadowOffset = frame.len(.05f)
    translateShadow(shadowOffset) { drawPath(hull, Color.Black.copy(alpha = .35f)) }
    // Luz rasante desde arriba a la izquierda: borde de babor más claro, estribor en sombra.
    drawPath(hull, Brush.linearGradient(
        0f to light, .45f to mid, 1f to shade,
        start = frame.p(0f, 0f), end = frame.p(0f, 1f),
    ))
    drawPath(hull, P.HullDark, style = Stroke(frame.len(.035f), join = StrokeJoin.Round))
}

private inline fun DrawScope.translateShadow(offset: Float, block: DrawScope.() -> Unit) {
    drawContext.transform.translate(offset, offset)
    block()
    drawContext.transform.translate(-offset, -offset)
}

private fun DrawScope.turret(frame: HullFrame, a: Float, towardBow: Boolean, scale: Float = 1f) {
    val center = frame.p(a, .5f)
    val radius = frame.len(.13f * scale)
    val direction = if (towardBow) frame.towardBow else -frame.towardBow
    val barrelStart = center + direction * radius * .6f
    val barrelEnd = center + direction * radius * 2.3f
    val across = Offset(direction.y, direction.x) * radius * .28f
    drawLine(P.HullDark, barrelStart + across, barrelEnd + across, frame.len(.045f * scale), StrokeCap.Round)
    drawLine(P.HullDark, barrelStart - across, barrelEnd - across, frame.len(.045f * scale), StrokeCap.Round)
    drawCircle(P.HullShade, radius, center)
    drawCircle(P.HullLight, radius * .55f, center - Offset(radius * .2f, radius * .2f), alpha = .55f)
    drawCircle(P.HullDark, radius, center, style = Stroke(frame.len(.025f)))
}

private fun DrawScope.block(frame: HullFrame, a0: Float, a1: Float, c0: Float, c1: Float, color: Color) {
    val path = frame.path {
        move(a0, c0); line(a1, c0); line(a1, c1); line(a0, c1); close()
    }
    drawPath(path, color)
    drawPath(path, P.HullDark, style = Stroke(frame.len(.022f)))
}

private fun DrawScope.windows(frame: HullFrame, a: Float, c0: Float, c1: Float) {
    drawLine(P.Ice, frame.p(a, c0), frame.p(a, c1), frame.len(.05f), StrokeCap.Round, alpha = .9f)
}

private fun DrawScope.centerline(frame: HullFrame, a0: Float, a1: Float, color: Color, dashed: Boolean = false) {
    drawLine(
        color, frame.p(a0, .5f), frame.p(a1, .5f), frame.len(.025f),
        pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(frame.len(.12f), frame.len(.08f))) else null,
    )
}

/** Lancha patrullera: corta, cabina de mando y un cañón ligero a proa. */
private fun DrawScope.patrolBoat(frame: HullFrame) {
    val length = 2f
    val beam = .25f
    paintHull(frame, frame.surfaceHull(length, beam, .78f), P.HullLight, P.Hull, P.HullShade)
    centerline(frame, .3f, .7f, P.HullShade)
    turret(frame, .55f, towardBow = true, scale = .75f)
    block(frame, .92f, 1.55f, .5f - .15f, .5f + .15f, P.HullLight)
    windows(frame, .98f, .5f - .1f, .5f + .1f)
    drawCircle(P.HullShade, frame.len(.05f), frame.p(1.75f, .5f - .1f))
    drawCircle(P.HullShade, frame.len(.05f), frame.p(1.75f, .5f + .1f))
}

/** Submarino: casco de cigarro oscuro, vela con timones y cola en cruz. */
private fun DrawScope.submarine(frame: HullFrame) {
    val length = 3f
    val beam = .22f
    paintHull(frame, frame.submarineHull(length, beam), P.Hull, P.SubHull, P.HullDark)
    centerline(frame, .35f, length - .45f, P.HullDark.copy(alpha = .6f))
    // Timones de cola en cruz.
    drawLine(P.HullDark, frame.p(length - .3f, .5f - beam - .1f), frame.p(length - .3f, .5f + beam + .1f),
        frame.len(.06f), StrokeCap.Round)
    // Vela con timones de vela.
    drawLine(P.HullDark, frame.p(1.1f, .5f - .27f), frame.p(1.1f, .5f + .27f), frame.len(.06f), StrokeCap.Round)
    val sail = frame.path {
        move(.88f, .5f)
        curve(.9f, .5f - .1f, 1.0f, .5f - .1f, 1.15f, .5f - .1f)
        line(1.45f, .5f - .08f)
        curve(1.55f, .5f - .06f, 1.55f, .5f + .06f, 1.45f, .5f + .08f)
        line(1.15f, .5f + .1f)
        curve(1.0f, .5f + .1f, .9f, .5f + .1f, .88f, .5f)
        close()
    }
    drawPath(sail, P.HullDark)
    drawCircle(P.Ice, frame.len(.035f), frame.p(1.02f, .5f), alpha = .9f)
    // Escotillas de misiles.
    for (i in 0 until 4) {
        drawCircle(P.HullDark, frame.len(.04f), frame.p(1.75f + i * .2f, .5f), alpha = .7f)
    }
}

/** Destructor: dos torres a proa, superestructura con puente, chimenea y torre a popa. */
private fun DrawScope.destroyer(frame: HullFrame) {
    val length = 4f
    val beam = .3f
    paintHull(frame, frame.surfaceHull(length, beam, 1.1f), P.HullLight, P.Hull, P.HullShade)
    centerline(frame, .35f, length - .3f, P.HullShade.copy(alpha = .7f))
    turret(frame, .72f, towardBow = true)
    turret(frame, 1.18f, towardBow = true)
    block(frame, 1.55f, 2.55f, .5f - .18f, .5f + .18f, P.HullLight)
    windows(frame, 1.62f, .5f - .13f, .5f + .13f)
    block(frame, 1.85f, 2.3f, .5f - .1f, .5f + .1f, P.Deck)
    drawCircle(P.HullDark, frame.len(.07f), frame.p(2.75f, .5f))
    drawCircle(P.HullShade, frame.len(.045f), frame.p(2.75f, .5f))
    turret(frame, 3.3f, towardBow = false)
}

/** Portaaviones: cubierta de vuelo con pista en ángulo, isla a estribor y aviones. */
private fun DrawScope.carrier(frame: HullFrame) {
    val length = 5f
    val beam = .38f
    val deck = frame.carrierDeck(length, beam)
    paintHull(frame, deck, P.Hull, P.Deck, P.HullShade)
    val stripe = P.HullLight.copy(alpha = .85f)
    centerline(frame, .55f, length - .25f, stripe, dashed = true)
    // Pista en ángulo.
    drawLine(stripe, frame.p(length - .5f, .5f + beam * .6f), frame.p(1.5f, .5f - beam * .45f),
        frame.len(.025f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(frame.len(.12f), frame.len(.08f))))
    drawLine(P.Ember.copy(alpha = .8f), frame.p(length - .35f, .5f - beam * .7f), frame.p(length - .35f, .5f + beam * .7f),
        frame.len(.03f))
    // Isla a estribor.
    block(frame, 3.0f, 3.75f, .5f - beam + .02f, .5f - beam + .2f, P.HullLight)
    windows(frame, 3.08f, .5f - beam + .06f, .5f - beam + .16f)
    drawCircle(P.HullDark, frame.len(.05f), frame.p(3.5f, .5f - beam + .11f))
    // Aviones estacionados.
    listOf(1.0f to .5f + beam * .42f, 1.45f to .5f + beam * .5f, 4.2f to .5f + beam * .35f).forEach { (a, c) ->
        jet(frame, a, c)
    }
}

private fun DrawScope.jet(frame: HullFrame, a: Float, c: Float) {
    val s = .13f
    val path = frame.path {
        move(a - s, c)
        line(a + s * .1f, c - s * .9f)
        line(a + s * .3f, c - s * .9f)
        line(a + s * .2f, c - s * .2f)
        line(a + s, c - s * .35f)
        line(a + s, c + s * .35f)
        line(a + s * .2f, c + s * .2f)
        line(a + s * .3f, c + s * .9f)
        line(a + s * .1f, c + s * .9f)
        close()
    }
    drawPath(path, P.HullDark)
}

internal fun DrawScope.drawNavalShip(length: Int, frame: HullFrame) {
    when (length) {
        2 -> patrolBoat(frame)
        3 -> submarine(frame)
        4 -> destroyer(frame)
        5 -> carrier(frame)
        else -> {
            // Largos fuera de la flota estándar: casco genérico con torres repartidas.
            val l = length.toFloat()
            paintHull(frame, frame.surfaceHull(l, .3f, minOf(1.1f, l * .4f)), P.HullLight, P.Hull, P.HullShade)
            centerline(frame, .35f, l - .3f, P.HullShade)
            for (i in 0 until length - 1) turret(frame, .8f + i, towardBow = i < (length - 1) / 2)
        }
    }
}

/** Contorno genérico de buque, usado por el efecto de hundimiento. */
internal fun HullFrame.genericHull(length: Float): Path = surfaceHull(length, .3f, 1.1f)

/**
 * Segmento de barco dentro de una celda. Los segmentos contiguos empalman en los bordes
 * de la celda: la proa se afila hacia `a = 0`, la popa se redondea hacia `a = 1`.
 */
internal fun DrawScope.drawShipSegment(part: ShipPart, frame: HullFrame) {
    val beam = .31f
    val top = .5f - beam
    val bottom = .5f + beam
    val hull = frame.path {
        when (part) {
            ShipPart.Bow -> {
                move(.08f, .5f)
                curve(.25f, .5f - beam * .7f, .55f, top, .9f, top)
                line(1.02f, top); line(1.02f, bottom); line(.9f, bottom)
                curve(.55f, bottom, .25f, .5f + beam * .7f, .08f, .5f)
            }
            ShipPart.Middle -> {
                move(-.02f, top); line(1.02f, top); line(1.02f, bottom); line(-.02f, bottom)
            }
            ShipPart.Stern -> {
                move(-.02f, top); line(.62f, top)
                curve(.84f, top, .9f, top + beam * .2f, .9f, .5f - beam * .5f)
                line(.9f, .5f + beam * .5f)
                curve(.9f, bottom - beam * .2f, .84f, bottom, .62f, bottom)
                line(-.02f, bottom)
            }
        }
        close()
    }
    drawPath(hull, Brush.linearGradient(
        0f to P.HullLight, .45f to P.Hull, 1f to P.HullShade,
        start = frame.p(0f, top), end = frame.p(0f, bottom),
    ))
    drawPath(hull, P.HullDark, style = Stroke(frame.len(.04f), join = StrokeJoin.Round))
    when (part) {
        ShipPart.Bow -> {
            drawLine(P.HullShade, frame.p(.42f, .5f), frame.p(1f, .5f), frame.len(.03f))
            turret(frame, .7f, towardBow = true, scale = 1.1f)
        }
        ShipPart.Middle -> {
            block(frame, .2f, .8f, .5f - .17f, .5f + .17f, P.HullLight)
            windows(frame, .28f, .5f - .12f, .5f + .12f)
            drawCircle(P.HullDark, frame.len(.065f), frame.p(.6f, .5f))
        }
        ShipPart.Stern -> {
            drawLine(P.HullShade, frame.p(0f, .5f), frame.p(.25f, .5f), frame.len(.03f))
            turret(frame, .42f, towardBow = false, scale = 1.1f)
            drawLine(P.Foam, frame.p(.93f, .5f - beam * .4f), frame.p(1f, .5f - beam * .7f),
                frame.len(.035f), StrokeCap.Round, alpha = .4f)
            drawLine(P.Foam, frame.p(.93f, .5f + beam * .4f), frame.p(1f, .5f + beam * .7f),
                frame.len(.035f), StrokeCap.Round, alpha = .4f)
        }
    }
}
