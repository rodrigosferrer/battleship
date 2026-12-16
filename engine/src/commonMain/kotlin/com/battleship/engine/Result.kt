package com.battleship.engine

/** Resultado de toda operación del motor que puede fallar. El motor no lanza excepciones por jugadas inválidas. */
sealed interface EngineResult<out T> {
    data class Ok<out T>(val value: T) : EngineResult<T>
    data class Err(val error: GameError) : EngineResult<Nothing>

    fun getOrNull(): T? = (this as? Ok)?.value
    fun errorOrNull(): GameError? = (this as? Err)?.error
}

inline fun <T, R> EngineResult<T>.map(transform: (T) -> R): EngineResult<R> = when (this) {
    is EngineResult.Ok -> EngineResult.Ok(transform(value))
    is EngineResult.Err -> this
}

inline fun <T, R> EngineResult<T>.flatMap(transform: (T) -> EngineResult<R>): EngineResult<R> = when (this) {
    is EngineResult.Ok -> transform(value)
    is EngineResult.Err -> this
}

/** Motivos explícitos por los que el motor rechaza una colocación, una jugada o datos recibidos. */
sealed interface GameError {
    // Colocación
    data class ShipOutOfBounds(val ship: ShipType) : GameError
    data class ShipsOverlap(val ship: ShipType, val other: ShipType) : GameError
    data class ShipsTouching(val ship: ShipType, val other: ShipType) : GameError
    data class ShipNotPlaced(val ship: ShipType) : GameError
    data class DuplicateShip(val ship: ShipType) : GameError

    /** El barco no es de la flota de este tamaño de tablero (el portaaviones en el chico). */
    data class ShipNotInFleet(val ship: ShipType) : GameError
    data class IncompleteFleet(val missing: Set<ShipType>) : GameError

    // Partida
    data object NoFleetKnown : GameError
    data object GameAlreadyOver : GameError
    data class NotYourTurn(val shooter: Player, val current: Player) : GameError
    data class ShotOutOfBounds(val cell: Coordinate) : GameError
    data class CellAlreadyShot(val cell: Coordinate) : GameError
    data class RepeatedShotInSalvo(val cell: Coordinate) : GameError
    /** Ningún tiro, o más que el máximo del turno ([expected]). */
    data class WrongShotCount(val expected: Int, val actual: Int) : GameError

    /** Tiros especiales apagados, o [kind] ya usado por ese jugador en esta partida. */
    data class SpecialUnavailable(val kind: Special) : GameError

    /** Alrededor de [centre] no queda ninguna celda sin disparar para el tiro especial. */
    data class SpecialWithoutTargets(val centre: Coordinate) : GameError

    /** Las celdas de una bomba recibida no son las que le corresponden a su centro. */
    data class SpecialTargetsMismatch(val expected: List<Coordinate>, val actual: List<Coordinate>) : GameError

    /** Se pidió resolver tiros contra una flota que este dispositivo no conoce. */
    data class FleetUnknown(val player: Player) : GameError

    // Datos recibidos o restaurados
    data class InvalidReport(val reason: String) : GameError
    data class MalformedData(val reason: String) : GameError
}
