package com.battleship.engine

import kotlinx.serialization.Serializable

/** Lado del tablero: 10 celdas, columnas A–J y filas 1–10. */
const val BOARD_SIZE = 10

/**
 * Celda del tablero con índices de base cero, igual que `BoardPosition` en la app:
 * `column` 0–9 es A–J y `row` 0–9 es 1–10. Se puede construir fuera del tablero para
 * expresar posiciones tentativas; el motor las rechaza donde corresponde.
 */
@Serializable
data class Coordinate(val row: Int, val column: Int) {
    val isOnBoard: Boolean get() = row in 0 until BOARD_SIZE && column in 0 until BOARD_SIZE

    /** «A1» … «J10». Fuera del tablero devuelve «(fila,columna)». */
    val label: String
        get() = if (isOnBoard) "${'A' + column}${row + 1}" else "($row,$column)"

    /** Las hasta ocho celdas vecinas dentro del tablero, diagonales incluidas. */
    fun neighbors(): List<Coordinate> = buildList {
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val n = Coordinate(row + dr, column + dc)
            if (n.isOnBoard) add(n)
        }
    }

    override fun toString(): String = label

    companion object {
        /** Las 100 celdas del tablero, por filas. */
        val all: List<Coordinate> =
            (0 until BOARD_SIZE).flatMap { r -> (0 until BOARD_SIZE).map { c -> Coordinate(r, c) } }

        private val LABEL = Regex("^([A-Ja-j])(10|[1-9])$")

        /** Lee «B7» (sin distinguir mayúsculas). Devuelve null si no es una celda del tablero. */
        fun parse(label: String): Coordinate? {
            val match = LABEL.matchEntire(label.trim()) ?: return null
            val column = match.groupValues[1].uppercase()[0] - 'A'
            return Coordinate(match.groupValues[2].toInt() - 1, column)
        }
    }
}

@Serializable
enum class Player {
    ONE, TWO;

    val opponent: Player get() = if (this == ONE) TWO else ONE
}

/** Flota clásica: un barco de cada tipo. */
@Serializable
enum class ShipType(val length: Int) {
    CARRIER(5),
    BATTLESHIP(4),
    CRUISER(3),
    SUBMARINE(3),
    DESTROYER(2),
}

@Serializable
enum class Orientation {
    HORIZONTAL, VERTICAL;

    val rotated: Orientation get() = if (this == HORIZONTAL) VERTICAL else HORIZONTAL
}

/** Parte del barco que ocupa una celda. La proa está a la izquierda (horizontal) o arriba (vertical). */
enum class ShipSegment { BOW, MIDDLE, STERN }

/** Un barco ubicado: `origin` es la proa, la celda de más a la izquierda o más arriba. */
@Serializable
data class ShipPlacement(val type: ShipType, val origin: Coordinate, val orientation: Orientation) {
    val cells: List<Coordinate>
        get() = (0 until type.length).map { i ->
            if (orientation == Orientation.HORIZONTAL) Coordinate(origin.row, origin.column + i)
            else Coordinate(origin.row + i, origin.column)
        }

    fun segmentAt(cell: Coordinate): ShipSegment? = when (cells.indexOf(cell)) {
        -1 -> null
        0 -> ShipSegment.BOW
        type.length - 1 -> ShipSegment.STERN
        else -> ShipSegment.MIDDLE
    }

    fun movedTo(newOrigin: Coordinate): ShipPlacement = copy(origin = newOrigin)

    /** Gira sobre la proa. */
    fun rotated(): ShipPlacement = copy(orientation = orientation.rotated)
}

/** Tamaño del tablero: Chico 8×8, Clásico 10×10 (el de siempre) y Grande 12×12. */
@Serializable
enum class BoardSize(val cells: Int) { SMALL(8), CLASSIC(10), LARGE(12) }

/** Tiempo por turno en los modos de red: sin límite, 30 s o 60 s. */
@Serializable
enum class TurnTimer(val seconds: Int) { OFF(0), SECONDS_30(30), SECONDS_60(60) }

/**
 * Configuración de la partida. Todo apagado son las reglas clásicas.
 *
 * - [repeatTurnOnHit]: un impacto o hundido mantiene el turno; un agua lo pasa. Con [salvo]
 *   encendida, el turno se mantiene si al menos un tiro de la salva acierta.
 * - [shipsCanTouch]: si está apagada, ningún barco puede ocupar una celda vecina
 *   (diagonales incluidas) de otro.
 * - [salvo]: cada turno se disparan tantos tiros como barcos propios a flote, y los resultados
 *   se informan juntos al final de la salva.
 * - [hideUnfoundShips]: la pantalla final muestra solo lo descubierto durante la partida, sin los
 *   barcos del ganador que nadie encontró. No cambia la batalla ni cómo juega la computadora;
 *   solo qué se dibuja al terminar (la flota se sigue enviando al rival en dos dispositivos).
 * - [boardSize], [specialShots] y [turnTimer]: solo se guardan y se envían; cada una cobra
 *   comportamiento con su propia función. Con los valores por defecto el juego es el de siempre.
 */
@Serializable
data class GameConfig(
    val repeatTurnOnHit: Boolean = false,
    val shipsCanTouch: Boolean = false,
    val salvo: Boolean = false,
    val hideUnfoundShips: Boolean = false,
    val boardSize: BoardSize = BoardSize.CLASSIC,
    val specialShots: Boolean = false,
    val turnTimer: TurnTimer = TurnTimer.OFF,
) {
    companion object {
        val CLASSIC = GameConfig()

        /** Las ocho combinaciones de variantes que cambian el juego; [hideUnfoundShips] queda apagada. */
        val ALL: List<GameConfig> = listOf(false, true).flatMap { r ->
            listOf(false, true).flatMap { t -> listOf(false, true).map { s -> GameConfig(r, t, s) } }
        }
    }
}

/**
 * Flota completa y válida para alguna configuración. Se obtiene con [FleetLayout.toFleet] o
 * [Fleet.create]; [GameState.start] la vuelve a validar contra la configuración de la partida.
 */
@Serializable
@ConsistentCopyVisibility
data class Fleet internal constructor(val ships: List<ShipPlacement>) {
    fun ship(type: ShipType): ShipPlacement = ships.first { it.type == type }

    fun shipAt(cell: Coordinate): ShipPlacement? = ships.firstOrNull { cell in it.cells }

    companion object {
        fun create(config: GameConfig, ships: List<ShipPlacement>): EngineResult<Fleet> =
            validate(config, ships)

        internal fun validate(config: GameConfig, ships: List<ShipPlacement>): EngineResult<Fleet> {
            ships.groupBy { it.type }.entries.firstOrNull { it.value.size > 1 }?.let {
                return EngineResult.Err(GameError.DuplicateShip(it.key))
            }
            val missing = ShipType.entries.toSet() - ships.map { it.type }.toSet()
            if (missing.isNotEmpty()) return EngineResult.Err(GameError.IncompleteFleet(missing))
            for (ship in ships) {
                val check = PlacementRules.check(config, ships.filter { it.type != ship.type }, ship)
                if (!check.isValid) return EngineResult.Err(check.errors.first())
            }
            return EngineResult.Ok(Fleet(ShipType.entries.map { type -> ships.first { it.type == type } }))
        }
    }
}
