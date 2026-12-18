package com.battleship.theme.realistic

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.battleship.res.*
import com.battleship.theme.BoardCell
import com.battleship.theme.CellContent
import com.battleship.theme.Placement
import org.jetbrains.compose.resources.DrawableResource
import kotlin.math.roundToInt
import com.battleship.theme.realistic.RealisticPalette as P

/**
 * Marcas de casilla. Las de impacto, agua fallada y daño salen de fotos; el sonar y las marcas de
 * lápiz graso están dibujadas por `tools/render_marks.py`. Cada una mide una casilla.
 */
internal enum class Mark { Miss, Smoke, Fire, Burn, ScanEmpty, ScanEcho, Selected, Invalid, Forbidden, Queued }

internal val markImages: Map<Mark, DrawableResource> = mapOf(
    Mark.Miss to Res.drawable.realistic_mark_miss,
    Mark.Smoke to Res.drawable.realistic_mark_smoke,
    Mark.Fire to Res.drawable.realistic_mark_fire,
    Mark.Burn to Res.drawable.realistic_mark_burn,
    Mark.ScanEmpty to Res.drawable.realistic_mark_scan_empty,
    Mark.ScanEcho to Res.drawable.realistic_mark_scan_echo,
    Mark.Selected to Res.drawable.realistic_mark_selected,
    Mark.Invalid to Res.drawable.realistic_mark_invalid,
    Mark.Forbidden to Res.drawable.realistic_mark_forbidden,
    Mark.Queued to Res.drawable.realistic_mark_queued,
)

/** Cada estado y cada marca tiene su propia forma, así se distinguen también en escala de grises. */
internal fun DrawScope.drawRealisticCell(cell: BoardCell) {
    water()
    when (val content = cell.content) {
        CellContent.Water -> Unit
        is CellContent.Ship -> drawShipPart(content, sunk = false)
        CellContent.Miss -> mark(Mark.Miss)
        is CellContent.Hit -> {
            val ship = content.ship
            if (ship == null) {
                // Tablero rival: fuego y humo sobre el agua, sin nada que delate qué barco es.
                mark(Mark.Smoke)
            } else {
                damagedHull(ship)
                mark(Mark.Smoke, .8f)
            }
            mark(Mark.Fire)
        }
        is CellContent.Sunk -> {
            // Sin fuego: el humo que queda sobre el agua y el casco partido.
            mark(Mark.Smoke)
            drawShipPart(content.ship, sunk = true)
        }
        is CellContent.Scanned -> mark(if (content.ship) Mark.ScanEcho else Mark.ScanEmpty)
    }
    when (cell.placement) {
        Placement.Normal -> Unit
        Placement.Selected -> mark(Mark.Selected)
        Placement.Invalid -> mark(Mark.Invalid)
        // Va encima del contenido y no oscurece la casilla: se ve igual sobre el agua y sobre un barco.
        Placement.Forbidden -> mark(Mark.Forbidden)
        Placement.Queued -> mark(Mark.Queued)
    }
}

/** El agua es transparente: se ve el mar en movimiento del fondo. */
private fun DrawScope.water() = drawRect(P.Grid, style = Stroke(1f), alpha = .3f)

/** El tramo del barco con la chapa quemada, recortada con la silueta del casco para no manchar el agua. */
private fun DrawScope.damagedHull(ship: CellContent.Ship) {
    val canvas = drawContext.canvas
    canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint())
    drawShipPart(ship, sunk = false)
    mark(Mark.Burn, blendMode = BlendMode.SrcAtop)
    canvas.restore()
}

/** La marca centrada, del lado de la casilla por [scale]. Con 1, ocupa la casilla entera, así el rayado sigue de una a otra. */
private fun DrawScope.mark(mark: Mark, scale: Float = 1f, blendMode: BlendMode = BlendMode.SrcOver) {
    val image = image(mark) ?: return
    val whole = wholeSize()
    val side = IntSize((whole.width * scale).roundToInt(), (whole.height * scale).roundToInt())
    drawImage(
        image,
        dstOffset = IntOffset((whole.width - side.width) / 2, (whole.height - side.height) / 2),
        dstSize = side,
        filterQuality = FilterQuality.Low,
        blendMode = blendMode,
    )
}
