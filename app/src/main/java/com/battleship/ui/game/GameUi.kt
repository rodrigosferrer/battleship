package com.battleship.ui.game

import androidx.annotation.StringRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.battleship.R
import com.battleship.engine.BoardView
import com.battleship.engine.CellState
import com.battleship.engine.Coordinate
import com.battleship.engine.Orientation
import com.battleship.engine.SalvoReport
import com.battleship.engine.ShipSegment
import com.battleship.engine.ShipType
import com.battleship.engine.ShotResult
import com.battleship.theme.BoardCell
import com.battleship.theme.BoardPosition
import com.battleship.theme.CellContent
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.Placement
import com.battleship.theme.ShipOrientation
import com.battleship.theme.ShipPart
import com.battleship.theme.ShotOutcome

internal val BoardPosition.coordinate: Coordinate get() = Coordinate(row, column)

internal val Coordinate.position: BoardPosition get() = BoardPosition(row, column)

internal val Orientation.theme: ShipOrientation
    get() = if (this == Orientation.HORIZONTAL) ShipOrientation.Horizontal else ShipOrientation.Vertical

internal val ShipSegment.theme: ShipPart
    get() = when (this) {
        ShipSegment.BOW -> ShipPart.Bow
        ShipSegment.MIDDLE -> ShipPart.Middle
        ShipSegment.STERN -> ShipPart.Stern
    }

internal fun CellState.toBoardCell(placement: Placement = Placement.Normal): BoardCell = BoardCell(
    content = when (this) {
        CellState.Water -> CellContent.Water
        is CellState.Ship -> CellContent.Ship(orientation.theme, segment.theme)
        CellState.Miss -> CellContent.Miss
        CellState.Hit -> CellContent.Hit
        is CellState.Sunk -> CellContent.Sunk
    },
    placement = placement,
)

internal fun BoardView.cellAt(position: BoardPosition): BoardCell = this[position.row, position.column].toBoardCell()

@get:StringRes
internal val ShipType.label: Int
    get() = when (this) {
        ShipType.CARRIER -> R.string.ship_carrier
        ShipType.BATTLESHIP -> R.string.ship_battleship
        ShipType.CRUISER -> R.string.ship_cruiser
        ShipType.SUBMARINE -> R.string.ship_submarine
        ShipType.DESTROYER -> R.string.ship_destroyer
    }

/** El resultado más fuerte de una salva: define el sonido y la vibración (una vez por reporte). */
internal val SalvoReport.outcome: ShotOutcome
    get() = when {
        sunk.isNotEmpty() -> ShotOutcome.Sunk
        hits > 0 -> ShotOutcome.Hit
        else -> ShotOutcome.Miss
    }

/** Resultado de un tiro suelto: define su propio efecto. */
internal val ShotResult.outcome: ShotOutcome
    get() = when (this) {
        ShotResult.Miss -> ShotOutcome.Miss
        ShotResult.Hit -> ShotOutcome.Hit
        is ShotResult.Sunk -> ShotOutcome.Sunk
    }

internal val ShotOutcome.event: FeedbackEvent
    get() = when (this) {
        ShotOutcome.Miss -> FeedbackEvent.Miss
        ShotOutcome.Hit -> FeedbackEvent.Hit
        ShotOutcome.Sunk -> FeedbackEvent.Sunk
    }

/** Una línea por tiro: «B7: agua», «C3: impacto», «D4: ¡hundiste el Crucero!». */
@Composable
internal fun reportLines(report: SalvoReport): List<String> = report.shots.map { shot ->
    val cell = shot.target.label
    when (val result = shot.result) {
        ShotResult.Miss -> stringResource(R.string.result_miss, cell)
        ShotResult.Hit -> stringResource(R.string.result_hit, cell)
        is ShotResult.Sunk -> stringResource(R.string.result_sunk, cell, stringResource(result.ship.type.label))
    }
}

/** Lo mismo desde el lado de quien recibió los tiros: «B7: agua», «C3: te dieron». */
@Composable
internal fun incomingLines(report: SalvoReport): List<String> = report.shots.map { shot ->
    val cell = shot.target.label
    when (val result = shot.result) {
        ShotResult.Miss -> stringResource(R.string.incoming_miss, cell)
        ShotResult.Hit -> stringResource(R.string.incoming_hit, cell)
        is ShotResult.Sunk -> stringResource(R.string.incoming_sunk, cell, stringResource(result.ship.type.label))
    }
}

@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
