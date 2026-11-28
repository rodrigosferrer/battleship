package com.battleship.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import com.battleship.R
import com.battleship.theme.BoardCell
import com.battleship.theme.BoardPosition
import com.battleship.theme.CellContent
import com.battleship.theme.LocalBattleshipTheme
import com.battleship.theme.Placement

const val BOARD_SIZE = 10

@Composable
fun BattleBoard(
    cellAt: (BoardPosition) -> BoardCell,
    modifier: Modifier = Modifier,
    onCellClick: ((BoardPosition) -> Unit)? = null,
    overlay: @Composable () -> Unit = {},
) {
    val theme = LocalBattleshipTheme.current
    val columns = stringArrayResource(R.array.board_columns)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val unit = with(LocalDensity.current) {
            (minOf(maxWidth, maxHeight).roundToPx() / (BOARD_SIZE + 1)).toDp()
        }
        Box(contentAlignment = Alignment.Center) {
            Column {
                Row(horizontalArrangement = Arrangement.Start) {
                    Box(Modifier.size(unit))
                    columns.forEach { AxisLabel(it, Modifier.size(unit)) }
                }
                repeat(BOARD_SIZE) { row ->
                    Row {
                        val rowLabel = stringResource(R.string.row_number, row + 1)
                        AxisLabel(rowLabel, Modifier.size(unit))
                        repeat(BOARD_SIZE) { column ->
                            val position = BoardPosition(row, column)
                            val cell = cellAt(position)
                            val state = cellLabel(cell)
                            val description = stringResource(
                                R.string.cell_description, columns[column], rowLabel, state,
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
            Box(Modifier.matchParentSize()) { overlay() }
        }
    }
}

@Composable
private fun AxisLabel(text: String, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(
            text,
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun cellLabel(cell: BoardCell): String {
    val content = stringResource(when (cell.content) {
        CellContent.Water -> R.string.cell_water
        is CellContent.Ship -> R.string.cell_ship
        CellContent.Miss -> R.string.cell_miss
        CellContent.Hit -> R.string.hit
        CellContent.Sunk -> R.string.sunk
    })
    return when (cell.placement) {
        Placement.Normal -> content
        Placement.Selected -> stringResource(R.string.cell_selected, content)
        Placement.Invalid -> stringResource(R.string.cell_invalid, content)
    }
}
