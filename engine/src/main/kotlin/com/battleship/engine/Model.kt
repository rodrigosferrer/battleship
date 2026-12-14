package com.battleship.engine

import kotlinx.serialization.Serializable

/**
 * Celda del tablero con índices de base cero, igual que `BoardPosition` en la app:
 * `column` 0, 1, 2… es A, B, C… y `row` 0, 1, 2… es 1, 2, 3…. Se puede construir fuera del
 * tablero para expresar posiciones tentativas; el motor las rechaza donde corresponde.
 */
@Serializable
data class Coordinate(val row: Int, val column: Int) {
    fun isOn(size: BoardSize): Boolean = row in 0 until size.cells && column in 0 until size.cells

    /** «A1» … «L12», sin importar el tamaño del tablero. Fuera del más grande devuelve «(fila,columna)». */
    val label: String
        get() = if (isOn(BoardSize.LARGE)) "${'A' + column}${row + 1}" else "($row,$column)"

    /** Las hasta ocho celdas vecinas dentro del tablero de [size], diagonales incluidas. */
    fun neighbors(size: BoardSize): List<Coordinate> = buildList {
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val n = Coordinate(row + dr, column + dc)
            if (n.isOn(size)) add(n)
        }
    }

    override fun toString(): String = label

    companion object {
        /** Las celdas del tablero clásico, por filas. Para otro tamaño, [BoardSize.coordinates]. */
        val all: List<Coordinate> get() = BoardSize.CLASSIC.coordinates

        private val LABEL = Regex("^([A-La-l])(1[0-2]|[1-9])$")

        /** Lee «B7» (sin distinguir mayúsculas). Devuelve null si no es una celda del tablero de [size]. */
        fun parse(label: String, size: BoardSize = BoardSize.CLASSIC): Coordinate? {
            val match = LABEL.matchEntire(label.trim()) ?: return null
            val column = match.groupValues[1].uppercase()[0] - 'A'
            return Coordinate(match.groupValues[2].toInt() - 1, column).takeIf { it.isOn(size) }
        }
    }
}

@Serializable
enum class Player {
    ONE, TWO;

    val opponent: Player get() = if (this == ONE) TWO else ONE
}

/** Tipos de barco. Cada tablero usa un barco de cada tipo de su [BoardSize.fleet]. */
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

/**
 * Tamaño del tablero: Chico 8×8 (A–H, 1–8), Clásico 10×10 (el de siempre) y Grande 12×12 (A–L,
 * 1–12). [cells] es el lado. El chico juega sin portaaviones; los otros, con la flota clásica.
 */
@Serializable
enum class BoardSize(val cells: Int) {
    SMALL(8), CLASSIC(10), LARGE(12);

    /** Cantidad de celdas del tablero. */
    val area: Int get() = cells * cells

    /** Las celdas del tablero, por filas. */
    val coordinates: List<Coordinate> by lazy { (0 until cells).flatMap { r -> (0 until cells).map { c -> Coordinate(r, c) } } }

    /** Un barco de cada uno de estos tipos, del más largo al más corto. */
    val fleet: List<ShipType> get() = if (this == SMALL) ShipType.entries - ShipType.CARRIER else ShipType.entries
}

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
 * - [specialShots]: cada jugador tiene un [Special.SONAR] y una [Special.BOMB] por partida; cada
 *   uno ocupa el turno entero (con [salvo], en lugar de la salva).
 * - [boardSize]: el lado del tablero y la flota ([BoardSize.fleet]); 10×10 por defecto.
 * - [turnTimer]: tiempo por turno; solo lo aplican las sesiones de red de la app, el motor no
 *   lo mira. Con los valores por defecto el juego es el de siempre.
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
            val fleet = config.boardSize.fleet
            ships.firstOrNull { it.type !in fleet }?.let { return EngineResult.Err(GameError.ShipNotInFleet(it.type)) }
            ships.groupBy { it.type }.entries.firstOrNull { it.value.size > 1 }?.let {
                return EngineResult.Err(GameError.DuplicateShip(it.key))
            }
            val missing = fleet.toSet() - ships.map { it.type }.toSet()
            if (missing.isNotEmpty()) return EngineResult.Err(GameError.IncompleteFleet(missing))
            for (ship in ships) {
                val check = PlacementRules.check(config, ships.filter { it.type != ship.type }, ship)
                if (!check.isValid) return EngineResult.Err(check.errors.first())
            }
            return EngineResult.Ok(Fleet(fleet.map { type -> ships.first { it.type == type } }))
        }
    }
}
