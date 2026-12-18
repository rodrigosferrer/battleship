package com.battleship.theme.naval

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import com.battleship.theme.BoardCell
import com.battleship.theme.CellContent
import com.battleship.theme.Placement
import com.battleship.theme.ShipOrientation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.battleship.theme.naval.NavalPalette as P

internal fun DrawScope.drawNavalCell(cell: BoardCell) {
    val u = size.minDimension
    when (val content = cell.content) {
        CellContent.Water -> water(u, P.Water)
        is CellContent.Ship -> {
            water(u, P.Water)
            val frame = HullFrame(Offset.Zero, u, content.orientation == ShipOrientation.Horizontal)
            drawShipSegment(content.part, frame)
        }
        CellContent.Miss -> miss(u)
        is CellContent.Hit -> {
            val ship = content.ship
            if (ship == null) {
                hit(u)
            } else {
                water(u, P.Water)
                drawShipSegment(ship.part, HullFrame(Offset.Zero, u, ship.orientation == ShipOrientation.Horizontal))
                hullHit(u)
            }
        }
        is CellContent.Sunk -> sunk(u)
        is CellContent.Scanned -> {
            water(u, P.Water)
            scanned(u, content.ship)
        }
    }
    when (cell.placement) {
        Placement.Normal -> Unit
        Placement.Selected -> selected(u)
        Placement.Invalid -> invalid(u)
        Placement.Forbidden -> drawNavalForbidden()
        Placement.Queued -> queued(u)
    }
}

private fun DrawScope.water(u: Float, fill: Color) {
    drawRect(Brush.linearGradient(listOf(P.WaterLight, fill), Offset.Zero, Offset(size.width, size.height)))
    drawRect(P.Grid, style = Stroke(1f), alpha = .55f)
    drawCircle(P.Grid, u * .035f, center, alpha = .7f)
}

/** Agua fallada: anillos fríos, finos y claros. Hueca: nunca se confunde con un impacto. */
private fun DrawScope.miss(u: Float) {
    water(u, P.Water)
    drawCircle(P.Ice, u * .36f, center, alpha = .45f, style = Stroke(maxOf(u * .035f, 1.dp.toPx())))
    drawCircle(P.Ice, u * .22f, center, style = Stroke(u * .055f))
    drawCircle(P.Foam, u * .075f, center)
}

/** Impacto: estrella sólida y brillante con núcleo blanco sobre resplandor cálido. */
private fun DrawScope.hit(u: Float) {
    drawRect(Color(0xFF2A1410))
    drawRect(Brush.radialGradient(
        listOf(P.Blaze.copy(alpha = .75f), Color.Transparent), center, u * .62f,
    ))
    drawRect(P.Grid, style = Stroke(1f), alpha = .4f)
    drawPath(star(center, u * .44f, u * .2f, 8, rotation = PI.toFloat() / 8), P.Flare)
    drawPath(star(center, u * .3f, u * .15f, 8), P.Ember)
    drawCircle(P.Foam, u * .1f, center)
}

/**
 * Impacto sobre el casco propio: la misma estrella, más chica y sin fondo oscuro, para que el
 * segmento del barco se siga viendo alrededor.
 */
private fun DrawScope.hullHit(u: Float) {
    drawCircle(Brush.radialGradient(
        listOf(P.Blaze.copy(alpha = .7f), Color.Transparent), center, u * .42f,
    ), u * .42f, center)
    drawPath(star(center, u * .32f, u * .15f, 8, rotation = PI.toFloat() / 8), P.Flare)
    drawPath(star(center, u * .22f, u * .11f, 8), P.Ember)
    drawCircle(P.Foam, u * .075f, center)
}

/** Hundido: la celda más oscura, rayada y con una cruz roja gruesa. */
private fun DrawScope.sunk(u: Float) {
    drawRect(P.Char)
    clipRect {
        val step = u * .2f
        var x = -size.height
        while (x < size.width) {
            drawLine(P.Rust, Offset(x, size.height), Offset(x + size.height, 0f), u * .035f, alpha = .3f)
            x += step
        }
    }
    val inset = u * .24f
    drawLine(P.Rust, Offset(inset, inset), Offset(size.width - inset, size.height - inset), u * .13f, StrokeCap.Round)
    drawLine(P.Rust, Offset(size.width - inset, inset), Offset(inset, size.height - inset), u * .13f, StrokeCap.Round)
    drawRect(P.Rust, Offset(u * .03f, u * .03f), Size(size.width - u * .06f, size.height - u * .06f),
        alpha = .75f, style = Stroke(u * .05f))
}

/**
 * Objetivo marcado en espera del turno propio: las esquinas de la mira, más finas, cortas y
 * translúcidas, sin la cruz central y con un punto de sonar hueco. Se lee como «apuntado, todavía
 * no»: más tenue que [selected] y distinto por forma, no solo por opacidad.
 */
private fun DrawScope.queued(u: Float) {
    drawRect(P.Sonar, alpha = .07f)
    val color = Color(0xFFDFFFF2).copy(alpha = .7f)
    val stroke = maxOf(u * .045f, 1f)
    val inset = u * .12f
    val arm = u * .18f
    val w = size.width
    val h = size.height
    listOf(
        Offset(inset, inset) to Offset(1f, 1f),
        Offset(w - inset, inset) to Offset(-1f, 1f),
        Offset(inset, h - inset) to Offset(1f, -1f),
        Offset(w - inset, h - inset) to Offset(-1f, -1f),
    ).forEach { (corner, dir) ->
        drawLine(color, corner, corner + Offset(arm * dir.x, 0f), stroke, StrokeCap.Square)
        drawLine(color, corner, corner + Offset(0f, arm * dir.y), stroke, StrokeCap.Square)
    }
    drawCircle(color, u * .1f, center, style = Stroke(stroke))
}

/**
 * Barrida por el sonar: anillo verde sonar punteado; si hay barco, además un eco verde lleno con
 * halo. Verde y sin fuego: no se confunde con un impacto (fuego) ni con agua fallada (hielo).
 */
private fun DrawScope.scanned(u: Float, ship: Boolean) {
    val r = u * .34f
    val dash = 2 * PI.toFloat() * r / 12
    drawCircle(P.Sonar, r, center, alpha = .85f,
        style = Stroke(maxOf(u * .05f, 1f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash * .55f, dash * .45f))))
    if (!ship) return
    drawCircle(P.Sonar, u * .25f, center, alpha = .25f)
    drawCircle(P.Sonar, u * .15f, center)
    drawCircle(P.Foam, u * .05f, center)
}

/** Seleccionada: esquinas de mira y retícula en verde sonar claro. */
private fun DrawScope.selected(u: Float) {
    drawRect(P.Sonar, alpha = .16f)
    val color = Color(0xFFDFFFF2)
    val stroke = u * .085f
    val inset = u * .09f
    val arm = u * .27f
    val w = size.width
    val h = size.height
    listOf(
        Offset(inset, inset) to Offset(1f, 1f),
        Offset(w - inset, inset) to Offset(-1f, 1f),
        Offset(inset, h - inset) to Offset(1f, -1f),
        Offset(w - inset, h - inset) to Offset(-1f, -1f),
    ).forEach { (corner, dir) ->
        drawLine(color, corner, corner + Offset(arm * dir.x, 0f), stroke, StrokeCap.Square)
        drawLine(color, corner, corner + Offset(0f, arm * dir.y), stroke, StrokeCap.Square)
    }
    val gap = u * .07f
    val tick = u * .17f
    val thin = u * .045f
    drawLine(color, center - Offset(gap + tick, 0f), center - Offset(gap, 0f), thin)
    drawLine(color, center + Offset(gap, 0f), center + Offset(gap + tick, 0f), thin)
    drawLine(color, center - Offset(0f, gap + tick), center - Offset(0f, gap), thin)
    drawLine(color, center + Offset(0f, gap), center + Offset(0f, gap + tick), thin)
}

/** Inválida: rayas de precaución ámbar y círculo tachado. */
private fun DrawScope.invalid(u: Float) {
    drawRect(P.Char, alpha = .45f)
    clipRect {
        val step = u * .26f
        var x = -size.height
        while (x < size.width) {
            drawLine(P.Caution, Offset(x, 0f), Offset(x + size.height, size.height), u * .075f, alpha = .5f)
            x += step
        }
    }
    drawRect(P.Caution, Offset(u * .04f, u * .04f), Size(size.width - u * .08f, size.height - u * .08f),
        style = Stroke(u * .08f))
    val r = u * .24f
    drawCircle(P.Char, r + u * .06f, center, alpha = .85f)
    drawCircle(P.Caution, r, center, style = Stroke(u * .075f))
    val d = r * .7071f
    drawLine(P.Caution, center + Offset(-d, -d), center + Offset(d, d), u * .075f)
}

/**
 * Zona prohibida ([Placement.Forbidden]): agua vecina a un barco ya colocado. Se dibuja encima
 * del contenido de la celda. Velo oscuro tenue y trama cruzada fina, sin borde ni ícono: el agua se sigue viendo, y en
 * grises se distingue de Inválida (rayas gruesas en una sola dirección, marco y señal).
 */
internal fun DrawScope.drawNavalForbidden() {
    val u = size.minDimension
    drawRect(P.Abyss, alpha = .42f)
    val w = maxOf(u * .03f, 1f)
    clipRect {
        val step = u * .2f
        var x = -size.height
        while (x < size.width + size.height) {
            drawLine(P.TextDim, Offset(x, 0f), Offset(x + size.height, size.height), w, alpha = .45f)
            drawLine(P.TextDim, Offset(x, size.height), Offset(x + size.height, 0f), w, alpha = .45f)
            x += step
        }
    }
}

internal fun star(center: Offset, outer: Float, inner: Float, points: Int, rotation: Float = 0f): Path {
    val path = Path()
    for (i in 0 until points * 2) {
        val angle = rotation + i * PI.toFloat() / points - PI.toFloat() / 2
        val r = if (i % 2 == 0) outer else inner
        val p = center + Offset(cos(angle) * r, sin(angle) * r)
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    path.close()
    return path
}
