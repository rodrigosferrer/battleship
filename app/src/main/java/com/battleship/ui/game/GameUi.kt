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
import com.battleship.engine.Fleet
import com.battleship.engine.Orientation
import com.battleship.engine.SalvoReport
import com.battleship.engine.ShipSegment
import com.battleship.engine.ShipType
import com.battleship.engine.ShotResult
import com.battleship.engine.Special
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
        CellState.Hit -> CellContent.Hit()
        is CellState.Sunk -> CellContent.Sunk
        is CellState.Scanned -> CellContent.Scanned(ship)
    },
    placement = placement,
)

/**
 * La casilla del tablero para el tema. [fleet] es la flota de quien mira su propio tablero: con
 * ella, un impacto lleva la parte de barco que había ahí, porque el motor no la guarda en
 * `CellState.Hit` (no cambia el protocolo). En el tablero rival se pasa null: no se conoce la flota.
 */
internal fun BoardView.cellAt(position: BoardPosition, fleet: Fleet?): BoardCell {
    val state = this[position.row, position.column]
    val ship = if (state == CellState.Hit) fleet?.shipAt(position.coordinate) else null
    val segment = ship?.segmentAt(position.coordinate) ?: return state.toBoardCell()
    return BoardCell(CellContent.Hit(CellContent.Ship(ship.orientation.theme, segment.theme)))
}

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

/**
 * Los tiros de una salva agrupados por resultado, del más fuerte al más débil: los hundidos (cada
 * uno con su celda, en el orden en que se dispararon), después las celdas con impacto y por último
 * las de agua. Así se lee primero lo importante y no se repite «agua» por cada tiro.
 */
internal data class SalvoGroups(
    val sunk: List<Pair<Coordinate, ShipType>>,
    val hits: List<Coordinate>,
    val misses: List<Coordinate>,
)

internal fun SalvoReport.groups(): SalvoGroups = SalvoGroups(
    sunk = shots.mapNotNull { shot -> (shot.result as? ShotResult.Sunk)?.let { shot.target to it.ship.type } },
    hits = shots.filter { it.result == ShotResult.Hit }.map { it.target },
    misses = shots.filter { it.result == ShotResult.Miss }.map { it.target },
)

/**
 * El texto de cada resultado. Con un tiro, una línea como siempre («B7: agua», «C3: impacto»,
 * «D4: ¡hundiste el Crucero!»). Con una salva, agrupado por [SalvoGroups]:
 * «D4: ¡hundiste el Crucero!», «Impacto: C3, C4», «Agua: A1, B2, E5».
 */
@Composable
internal fun reportLines(report: SalvoReport): List<String> = specialLines(report, incoming = false, resultLines(
    report,
    miss = R.string.result_miss,
    hit = R.string.result_hit,
    sunk = R.string.result_sunk,
    salvoHit = R.string.salvo_hit,
))

/** Lo mismo desde el lado de quien recibió los tiros: «C3: te dieron», «Te dieron: C3, C4». */
@Composable
internal fun incomingLines(report: SalvoReport): List<String> = specialLines(report, incoming = true, resultLines(
    report,
    miss = R.string.incoming_miss,
    hit = R.string.incoming_hit,
    sunk = R.string.incoming_sunk,
    salvoHit = R.string.salvo_incoming_hit,
))

/**
 * Lo mismo, con una línea primero si fue un tiro especial: para quien lo usó, el sonar dice dónde
 * detectó barcos («Sonar en E5: barco en E4, F5»); para quien lo recibió, dónde se usó.
 */
@Composable
internal fun specialLines(report: SalvoReport, incoming: Boolean, results: List<String>): List<String> {
    val special = report.special ?: return results
    val centre = special.centre.label
    val first = when {
        incoming && special.kind == Special.SONAR -> stringResource(R.string.incoming_sonar, centre)
        incoming -> stringResource(R.string.incoming_bomb, centre)
        special.kind == Special.BOMB -> stringResource(R.string.result_bomb, centre)
        else -> {
            val ships = report.scan.filter { it.ship }.map { it.target.label }
            stringResource(
                R.string.result_sonar, centre,
                if (ships.isEmpty()) stringResource(R.string.sonar_empty)
                else stringResource(R.string.sonar_ships, ships.joinToString(", ")),
            )
        }
    }
    return listOf(first) + results
}

@Composable
private fun resultLines(
    report: SalvoReport,
    @StringRes miss: Int,
    @StringRes hit: Int,
    @StringRes sunk: Int,
    @StringRes salvoHit: Int,
): List<String> {
    val single = report.shots.singleOrNull()
    if (single != null) {
        val cell = single.target.label
        return listOf(
            when (val result = single.result) {
                ShotResult.Miss -> stringResource(miss, cell)
                ShotResult.Hit -> stringResource(hit, cell)
                is ShotResult.Sunk -> stringResource(sunk, cell, stringResource(result.ship.type.label))
            }
        )
    }
    val groups = report.groups()
    fun List<Coordinate>.cells() = joinToString(", ") { it.label }
    return buildList {
        groups.sunk.forEach { (cell, type) -> add(stringResource(sunk, cell.label, stringResource(type.label))) }
        if (groups.hits.isNotEmpty()) add(stringResource(salvoHit, groups.hits.cells()))
        if (groups.misses.isNotEmpty()) add(stringResource(R.string.salvo_miss, groups.misses.cells()))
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
