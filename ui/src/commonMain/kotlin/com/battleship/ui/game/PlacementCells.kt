package com.battleship.ui.game

import com.battleship.engine.Coordinate
import com.battleship.engine.ShipPlacement
import com.battleship.engine.ShipType
import com.battleship.game.PlacementDraft
import com.battleship.theme.BoardCell
import com.battleship.theme.CellContent
import com.battleship.theme.Placement

/**
 * Celdas del tablero de colocación, en capas:
 * 1. la zona prohibida de los barcos colocados, tal como la calcula el motor
 *    ([com.battleship.engine.FleetLayout.forbiddenZone]); el barco que se arrastra no proyecta
 *    la suya, y el pendiente tampoco porque no forma parte de la flota;
 * 2. los barcos colocados (el seleccionado, resaltado);
 * 3. el barco pendiente y el que se arrastra, celda por celda: en rojo las que el motor rechaza,
 *    que así tapan la zona prohibida.
 */
internal fun placementCells(
    draft: PlacementDraft,
    dragging: ShipType?,
    candidate: ShipPlacement?,
): Map<Coordinate, BoardCell> {
    val cells = HashMap<Coordinate, BoardCell>()
    for (c in draft.layout.forbiddenZone(except = dragging)) {
        cells[c] = BoardCell(placement = Placement.Forbidden)
    }
    for (ship in draft.layout.ships) {
        if (ship.type == dragging) continue
        val placement = if (ship.type == draft.selected) Placement.Selected else Placement.Normal
        for (c in ship.cells) {
            cells[c] = BoardCell(CellContent.Ship(ship.orientation.theme, ship.segmentAt(c)!!.theme), placement)
        }
    }
    val floating = listOfNotNull(draft.pending?.takeIf { it.type != dragging }, candidate)
    for (ship in floating) {
        val check = draft.check(ship)
        for (c in ship.cells) {
            if (!c.isOn(draft.layout.config.boardSize)) continue
            val placement = if (c in check.invalidCells) Placement.Invalid else Placement.Selected
            cells[c] = BoardCell(CellContent.Ship(ship.orientation.theme, ship.segmentAt(c)!!.theme), placement)
        }
    }
    return cells
}
