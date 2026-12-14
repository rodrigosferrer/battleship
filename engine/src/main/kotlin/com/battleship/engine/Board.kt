package com.battleship.engine

/**
 * Estado de una celda tal como se dibuja. Se traduce uno a uno a los estados del tablero de la
 * app: agua, barco, agua fallada, impacto y hundido.
 */
sealed interface CellState {
    /** Agua sin disparar, o celda todavía no descubierta en el tablero rival. */
    data object Water : CellState

    /** Barco propio intacto en esta celda. Nunca aparece en la vista del tablero rival. */
    data class Ship(val type: ShipType, val orientation: Orientation, val segment: ShipSegment) : CellState

    data object Miss : CellState

    /** Impacto en un barco todavía a flote. No revela qué barco es. */
    data object Hit : CellState

    data class Sunk(val type: ShipType, val orientation: Orientation, val segment: ShipSegment) : CellState

    /** Celda rival sin disparar que barrió el sonar: [ship] dice si tiene parte de un barco. */
    data class Scanned(val ship: Boolean) : CellState
}

/** Las celdas de un tablero de [size], por filas. */
data class BoardView(val size: BoardSize, val cells: List<CellState>) {
    operator fun get(cell: Coordinate): CellState = cells[cell.row * size.cells + cell.column]
    operator fun get(row: Int, column: Int): CellState = cells[row * size.cells + column]

    val rows: List<List<CellState>> get() = cells.chunked(size.cells)

    companion object {
        /**
         * [ships] son los barcos que el observador puede ver: la flota entera en el tablero
         * propio y ninguno en el rival. Los barcos hundidos se muestran siempre desde [sunk].
         */
        internal fun build(
            size: BoardSize,
            ships: List<ShipPlacement>,
            received: List<ShotRecord>,
            sunk: List<ShipPlacement>,
            scanned: List<ScanRecord> = emptyList(),
        ): BoardView {
            val cells = MutableList<CellState>(size.area) { CellState.Water }
            fun index(c: Coordinate) = c.row * size.cells + c.column
            for (scan in scanned) cells[index(scan.target)] = CellState.Scanned(scan.ship)
            for (ship in ships) for (c in ship.cells) {
                cells[index(c)] = CellState.Ship(ship.type, ship.orientation, ship.segmentAt(c)!!)
            }
            for (shot in received) {
                cells[index(shot.target)] = if (shot.isHit) CellState.Hit else CellState.Miss
            }
            for (ship in sunk) for (c in ship.cells) {
                cells[index(c)] = CellState.Sunk(ship.type, ship.orientation, ship.segmentAt(c)!!)
            }
            return BoardView(size, cells)
        }
    }
}

data class PlayerStats(val shots: Int, val hits: Int, val turns: Int) {
    /** Porcentaje de acierto de 0 a 100; 0 si todavía no disparó. */
    val accuracy: Double get() = if (shots == 0) 0.0 else hits * 100.0 / shots
}

/**
 * Un turno es un período de control continuo: con «repetir turno al acertar», los tiros
 * encadenados forman un solo turno. [totalTurns] es la duración de la partida.
 */
data class GameStats(val winner: Player?, val totalTurns: Int, val players: Map<Player, PlayerStats>) {
    fun of(player: Player): PlayerStats = players.getValue(player)
}
