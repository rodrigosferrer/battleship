package com.battleship.engine

import kotlin.random.Random
import kotlinx.serialization.Serializable

/**
 * Resultado de evaluar una posición tentativa. [invalidCells] son las celdas dentro del tablero
 * que hacen inválida la posición: las superpuestas, las que tocan otro barco (si la configuración
 * no lo permite) y, si el barco se sale del tablero, todas sus celdas dentro del tablero.
 */
data class PlacementCheck(
    val placement: ShipPlacement,
    val errors: List<GameError>,
    val invalidCells: Set<Coordinate>,
) {
    val isValid: Boolean get() = errors.isEmpty()
    val isOutOfBounds: Boolean get() = errors.any { it is GameError.ShipOutOfBounds }
}

object PlacementRules {
    /**
     * Celdas libres vecinas a [ship] (diagonales incluidas): con `shipsCanTouch == false` ningún
     * otro barco puede ocuparlas. Es la regla de contacto que usa [check].
     */
    fun contactZone(ship: ShipPlacement, size: BoardSize): Set<Coordinate> {
        val cells = ship.cells.toSet()
        return cells.flatMap { it.neighbors(size) }.filterTo(mutableSetOf()) { it !in cells }
    }

    /** Evalúa [candidate] frente a [others] (que no deben incluir un barco del mismo tipo). */
    fun check(config: GameConfig, others: Collection<ShipPlacement>, candidate: ShipPlacement): PlacementCheck {
        val errors = mutableListOf<GameError>()
        val invalid = mutableSetOf<Coordinate>()
        val cells = candidate.cells
        val onBoard = cells.filter { it.isOn(config.boardSize) }
        if (onBoard.size != cells.size) {
            errors += GameError.ShipOutOfBounds(candidate.type)
            invalid += onBoard
        }
        for (other in others) {
            val otherCells = other.cells.toSet()
            val overlap = onBoard.filter { it in otherCells }
            if (overlap.isNotEmpty()) {
                errors += GameError.ShipsOverlap(candidate.type, other.type)
                invalid += overlap
            }
            if (!config.shipsCanTouch) {
                val zone = contactZone(other, config.boardSize)
                val touching = onBoard.filter { it in zone }
                if (touching.isNotEmpty()) {
                    errors += GameError.ShipsTouching(candidate.type, other.type)
                    invalid += touching
                }
            }
        }
        return PlacementCheck(candidate, errors, invalid)
    }
}

/**
 * Flota en preparación. Inmutable: cada operación devuelve una nueva colocación o un error,
 * y el original no cambia.
 */
@Serializable
data class FleetLayout(val config: GameConfig, val ships: List<ShipPlacement> = emptyList()) {
    fun ship(type: ShipType): ShipPlacement? = ships.firstOrNull { it.type == type }

    val missing: Set<ShipType> get() = config.boardSize.fleet.toSet() - ships.map { it.type }.toSet()
    val isComplete: Boolean get() = missing.isEmpty()

    /** Evalúa una posición tentativa, ignorando la posición actual del mismo barco. */
    fun check(candidate: ShipPlacement): PlacementCheck =
        PlacementRules.check(config, ships.filter { it.type != candidate.type }, candidate)

    /** Coloca el barco; si ya estaba colocado, lo reemplaza por la nueva posición. */
    fun place(candidate: ShipPlacement): EngineResult<FleetLayout> {
        val check = check(candidate)
        if (!check.isValid) return EngineResult.Err(check.errors.first())
        return EngineResult.Ok(copy(ships = ships.filter { it.type != candidate.type } + candidate))
    }

    fun move(type: ShipType, origin: Coordinate): EngineResult<FleetLayout> =
        ship(type)?.let { place(it.movedTo(origin)) } ?: EngineResult.Err(GameError.ShipNotPlaced(type))

    fun rotate(type: ShipType): EngineResult<FleetLayout> =
        ship(type)?.let { place(it.rotated()) } ?: EngineResult.Err(GameError.ShipNotPlaced(type))

    fun remove(type: ShipType): FleetLayout = copy(ships = ships.filter { it.type != type })

    /**
     * Zona prohibida: las celdas de agua donde ningún barco puede caer por tocar a los barcos
     * colocados (salvo [except]). Vacía si la configuración permite barcos pegados.
     */
    fun forbiddenZone(except: ShipType? = null): Set<Coordinate> {
        if (config.shipsCanTouch) return emptySet()
        val others = ships.filter { it.type != except }
        val occupied = others.flatMap { it.cells }.toSet()
        return others.flatMapTo(mutableSetOf()) { PlacementRules.contactZone(it, config.boardSize) } - occupied
    }

    fun toFleet(): EngineResult<Fleet> = Fleet.validate(config, ships)

    /** Tablero propio con los barcos colocados hasta ahora. */
    fun board(): BoardView = BoardView.build(config.boardSize, ships, emptyList(), emptyList())

    companion object {
        fun empty(config: GameConfig): FleetLayout = FleetLayout(config)

        /** Una flota completa elegida al azar entre las colocaciones válidas para [config]. */
        fun random(config: GameConfig, random: Random = Random.Default): FleetLayout {
            val types = config.boardSize.fleet.sortedByDescending { it.length }
            while (true) {
                var layout = empty(config)
                for (type in types) {
                    val options = config.boardSize.coordinates.flatMap { origin ->
                        Orientation.entries.map { ShipPlacement(type, origin, it) }
                    }.filter { layout.check(it).isValid }
                    if (options.isEmpty()) break
                    layout = layout.copy(ships = layout.ships + options[random.nextInt(options.size)])
                }
                if (layout.isComplete) return layout
            }
        }
    }
}
