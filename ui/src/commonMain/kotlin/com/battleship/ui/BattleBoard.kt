package com.battleship.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.battleship.res.*
import com.battleship.engine.BoardSize
import com.battleship.theme.BoardCell
import com.battleship.theme.BoardPosition
import com.battleship.theme.CellContent
import com.battleship.theme.LocalBattleshipTheme
import com.battleship.theme.Placement

/** Rótulos: proporción del lado de la celda, con tope para el tablero grande. */
private const val LABEL_SCALE = .62f
private val LABEL_MAX = 13.dp

/** Geometría del tablero en pantalla, para traducir posiciones de un gesto a celdas. */
class BoardGrid(private val coordinates: LayoutCoordinates, val cellPx: Float, private val size: Int) {
    /** Celda bajo [position] (relativa a [source]), o null si cae fuera del tablero. */
    fun cellAt(source: LayoutCoordinates, position: Offset): BoardPosition? {
        if (!coordinates.isAttached || !source.isAttached) return null
        val local = coordinates.localPositionOf(source, position)
        val row = kotlin.math.floor(local.y / cellPx).toInt() - 1
        val column = kotlin.math.floor(local.x / cellPx).toInt() - 1
        return if (row in 0 until size && column in 0 until size) BoardPosition(row, column) else null
    }
}

/** Geometría disponible para lo que se dibuja encima del tablero (efectos de tiro y de partida). */
class BoardOverlayScope internal constructor(private val unit: Dp, private val side: Int) {
    /**
     * Área de un efecto de tiro según el contrato de temas: un cuadrado de 3×3 celdas cuyo centro
     * es el centro de la celda [position]. En los bordes se recorta a las celdas del tablero, para
     * que el efecto no pise los rótulos de filas y columnas.
     */
    fun Modifier.shotEffectArea(position: BoardPosition): Modifier =
        offset(unit * position.column, unit * position.row).requiredSize(unit * 3)
            .drawWithContent {
                val cell = unit.toPx()
                clipRect(
                    left = cell * (1 - position.column),
                    top = cell * (1 - position.row),
                    right = cell * (side + 1 - position.column),
                    bottom = cell * (side + 1 - position.row),
                ) { this@drawWithContent.drawContent() }
            }

    /** El tablero entero, rótulos incluidos. */
    fun Modifier.wholeBoard(): Modifier = fillMaxSize()
}

/** Tablero de [boardSize] con rótulos A… y 1…; las celdas se achican para que entre en el espacio. */
@Composable
fun BattleBoard(
    boardSize: BoardSize,
    cellAt: (BoardPosition) -> BoardCell,
    modifier: Modifier = Modifier,
    onCellClick: ((BoardPosition) -> Unit)? = null,
    overlay: @Composable BoardOverlayScope.() -> Unit = {},
    onGrid: ((BoardGrid) -> Unit)? = null,
) {
    val theme = LocalBattleshipTheme.current
    val size = boardSize.cells
    val columns = stringArrayResource(Res.array.board_columns).take(size)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val unit = with(LocalDensity.current) {
            (minOf(maxWidth, maxHeight).roundToPx() / (size + 1)).toDp()
        }
        val unitPx = with(LocalDensity.current) { unit.toPx() }
        val gridModifier = if (onGrid != null) {
            Modifier.onGloballyPositioned { onGrid(BoardGrid(it, unitPx, size)) }
        } else Modifier
        Box(contentAlignment = Alignment.Center) {
            Column(gridModifier) {
                Row(horizontalArrangement = Arrangement.Start) {
                    Box(Modifier.size(unit))
                    columns.forEach { AxisLabel(it, unit) }
                }
                repeat(size) { row ->
                    Row {
                        val rowLabel = stringResource(Res.string.row_number, row + 1)
                        AxisLabel(rowLabel, unit)
                        repeat(size) { column ->
                            val position = BoardPosition(row, column)
                            val cell = cellAt(position)
                            val state = cellLabel(cell)
                            val description = stringResource(
                                Res.string.cell_description, columns.getOrElse(column) { "" }, rowLabel, state,
                            )
                            val interaction = if (onCellClick != null) {
                                Modifier.clickable { onCellClick(position) }
                            } else Modifier
                            Canvas(
                                Modifier.size(unit).then(interaction)
                                    .semantics { contentDescription = description }
                                    .clipToBounds()
                            ) {
                                with(theme) { drawCell(cell) }
                            }
                        }
                    }
                }
            }
            val scope = remember(unit, size) { BoardOverlayScope(unit, size) }
            Box(Modifier.matchParentSize()) { scope.overlay() }
        }
    }
}

/**
 * Rótulo de fila o columna. El tamaño sale de la celda (no de la escala de fuente del sistema)
 * para que «10» entre completo tanto en el tablero chico de la flota como en el grande.
 */
@Composable
private fun AxisLabel(text: String, unit: Dp) {
    val fontSize = with(LocalDensity.current) { (unit * LABEL_SCALE).coerceAtMost(LABEL_MAX).toSp() }
    Box(Modifier.size(unit), contentAlignment = Alignment.Center) {
        Text(
            text,
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = fontSize,
                lineHeight = fontSize,
                letterSpacing = 0.sp,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun cellLabel(cell: BoardCell): String {
    val content = stringResource(when (val shown = cell.content) {
        CellContent.Water -> Res.string.cell_water
        is CellContent.Ship -> Res.string.cell_ship
        CellContent.Miss -> Res.string.cell_miss
        is CellContent.Hit -> Res.string.hit
        is CellContent.Sunk -> Res.string.sunk
        is CellContent.Scanned -> if (shown.ship) Res.string.cell_scanned_ship else Res.string.cell_scanned_water
    })
    return when (cell.placement) {
        Placement.Normal -> content
        Placement.Selected -> stringResource(Res.string.cell_selected, content)
        Placement.Invalid -> stringResource(Res.string.cell_invalid, content)
        Placement.Forbidden -> stringResource(Res.string.cell_forbidden, content)
        Placement.Queued -> stringResource(Res.string.cell_queued, content)
    }
}
