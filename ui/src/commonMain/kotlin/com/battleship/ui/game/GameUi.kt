package com.battleship.ui.game

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource
import com.battleship.res.*
import org.jetbrains.compose.resources.StringResource
import com.battleship.engine.BoardView
import com.battleship.engine.CellState
import com.battleship.engine.Coordinate
import com.battleship.engine.Fleet
import com.battleship.engine.Orientation
import com.battleship.engine.SalvoReport
import com.battleship.engine.ShipPlacement
import com.battleship.engine.ShipType
import com.battleship.engine.ShotResult
import com.battleship.engine.Special
import com.battleship.theme.BoardCell
import com.battleship.theme.BoardPosition
import com.battleship.theme.CellContent
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.Placement
import com.battleship.theme.ShipKind
import com.battleship.theme.ShipOrientation
import com.battleship.theme.ShotOutcome

internal val BoardPosition.coordinate: Coordinate get() = Coordinate(row, column)

internal val Coordinate.position: BoardPosition get() = BoardPosition(row, column)

internal val Orientation.theme: ShipOrientation
    get() = if (this == Orientation.HORIZONTAL) ShipOrientation.Horizontal else ShipOrientation.Vertical

internal val ShipType.theme: ShipKind
    get() = when (this) {
        ShipType.CARRIER -> ShipKind.Carrier
        ShipType.BATTLESHIP -> ShipKind.Battleship
        ShipType.CRUISER -> ShipKind.Cruiser
        ShipType.SUBMARINE -> ShipKind.Submarine
        ShipType.DESTROYER -> ShipKind.Destroyer
    }

/** La casilla [c] de este barco para el tema. */
internal fun ShipPlacement.cellAt(c: Coordinate) = CellContent.Ship(type.theme, orientation.theme, cells.indexOf(c))

/**
 * La casilla del tablero para el tema. [fleet] es la flota de quien mira su propio tablero: con
 * ella, un impacto lleva el barco que había ahí, porque el motor no lo guarda en
 * `CellState.Hit` (no cambia el protocolo). En el tablero rival se pasa null: no se conoce la flota.
 */
internal fun BoardView.cellAt(
    position: BoardPosition,
    fleet: Fleet?,
    placement: Placement = Placement.Normal,
): BoardCell {
    val c = position.coordinate
    val ship = fleet?.shipAt(c)
    return BoardCell(
        content = when (val state = this[c]) {
            CellState.Water -> CellContent.Water
            is CellState.Ship -> (ship ?: shipAt(c, state.type, state.orientation)).cellAt(c)
            CellState.Miss -> CellContent.Miss
            CellState.Hit -> CellContent.Hit(ship?.cellAt(c))
            is CellState.Sunk -> CellContent.Sunk((ship ?: shipAt(c, state.type, state.orientation)).cellAt(c))
            is CellState.Scanned -> CellContent.Scanned(state.ship)
        },
        placement = placement,
    )
}

/**
 * El barco que ocupa [c] cuando no se conoce la flota, ubicado por las demás casillas del tablero:
 * el motor no guarda el lugar de cada una. Si la proa y la popa de un barco a flote están tocadas y
 * otro impacto las continúa, puede haber más de una ubicación posible y se toma la primera.
 */
private fun BoardView.shipAt(c: Coordinate, type: ShipType, orientation: Orientation): ShipPlacement =
    (0 until type.length)
        .map { i ->
            val origin = if (orientation == Orientation.HORIZONTAL) Coordinate(c.row, c.column - i) else Coordinate(c.row - i, c.column)
            ShipPlacement(type, origin, orientation)
        }
        .first { ship ->
            ship.cells.all { cell ->
                cell.isOn(size) && when (val state = this[cell]) {
                    is CellState.Ship -> state.type == type && state.segment == ship.segmentAt(cell)
                    is CellState.Sunk -> state.type == type && state.segment == ship.segmentAt(cell)
                    CellState.Hit -> true
                    else -> false
                }
            }
        }

internal val ShipType.label: StringResource
    get() = when (this) {
        ShipType.CARRIER -> Res.string.ship_carrier
        ShipType.BATTLESHIP -> Res.string.ship_battleship
        ShipType.CRUISER -> Res.string.ship_cruiser
        ShipType.SUBMARINE -> Res.string.ship_submarine
        ShipType.DESTROYER -> Res.string.ship_destroyer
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
    miss = Res.string.result_miss,
    hit = Res.string.result_hit,
    sunk = Res.string.result_sunk,
    salvoHit = Res.string.salvo_hit,
))

/** Lo mismo desde el lado de quien recibió los tiros: «C3: te dieron», «Te dieron: C3, C4». */
@Composable
internal fun incomingLines(report: SalvoReport): List<String> = specialLines(report, incoming = true, resultLines(
    report,
    miss = Res.string.incoming_miss,
    hit = Res.string.incoming_hit,
    sunk = Res.string.incoming_sunk,
    salvoHit = Res.string.salvo_incoming_hit,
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
        incoming && special.kind == Special.SONAR -> stringResource(Res.string.incoming_sonar, centre)
        incoming -> stringResource(Res.string.incoming_bomb, centre)
        special.kind == Special.BOMB -> stringResource(Res.string.result_bomb, centre)
        else -> {
            val ships = report.scan.filter { it.ship }.map { it.target.label }
            stringResource(
                Res.string.result_sonar, centre,
                if (ships.isEmpty()) stringResource(Res.string.sonar_empty)
                else stringResource(Res.string.sonar_ships, ships.joinToString(", ")),
            )
        }
    }
    return listOf(first) + results
}

@Composable
private fun resultLines(
    report: SalvoReport,
    miss: StringResource,
    hit: StringResource,
    sunk: StringResource,
    salvoHit: StringResource,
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
        if (groups.misses.isNotEmpty()) add(stringResource(Res.string.salvo_miss, groups.misses.cells()))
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
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
