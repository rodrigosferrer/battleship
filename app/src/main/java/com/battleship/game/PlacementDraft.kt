package com.battleship.game

import com.battleship.engine.Coordinate
import com.battleship.engine.FleetLayout
import com.battleship.engine.PlacementCheck
import com.battleship.engine.ShipPlacement
import com.battleship.engine.ShipType

/**
 * Colocación en curso tal como la ve el jugador. [layout] solo tiene barcos en posiciones
 * válidas; [pending] es un barco soltado o girado a una posición inválida, que se dibuja en rojo
 * y bloquea «Listo» hasta que se mueva o se devuelva al muelle.
 */
data class PlacementDraft(
    val layout: FleetLayout,
    val pending: ShipPlacement? = null,
    val selected: ShipType? = null,
) {
    val canConfirm: Boolean get() = layout.isComplete && pending == null

    /** Barcos que todavía no están en el tablero. */
    val docked: List<ShipType>
        get() = layout.config.boardSize.fleet.filter { layout.ship(it) == null && pending?.type != it }

    fun ship(type: ShipType): ShipPlacement? = if (pending?.type == type) pending else layout.ship(type)

    fun shipAt(cell: Coordinate): ShipPlacement? =
        pending?.takeIf { cell in it.cells } ?: layout.ships.firstOrNull { cell in it.cells }

    fun check(candidate: ShipPlacement): PlacementCheck = layout.check(candidate)

    /** Suelta [candidate] en el tablero: queda colocado si es válido, o pendiente en rojo si no. */
    fun drop(candidate: ShipPlacement): PlacementDraft {
        val placed = layout.place(candidate).getOrNull()
        return if (placed != null) PlacementDraft(placed, pending.takeIf { it?.type != candidate.type }, candidate.type)
        else PlacementDraft(layout.remove(candidate.type), candidate, candidate.type)
    }

    /** Gira el barco sobre su proa. */
    fun rotate(type: ShipType): PlacementDraft = ship(type)?.let { drop(it.rotated()) } ?: this

    fun dock(type: ShipType): PlacementDraft = PlacementDraft(
        layout.remove(type),
        pending.takeIf { it?.type != type },
        null,
    )

    fun random(): PlacementDraft = PlacementDraft(FleetLayout.random(layout.config))

    fun reset(): PlacementDraft = PlacementDraft(FleetLayout.empty(layout.config))
}
