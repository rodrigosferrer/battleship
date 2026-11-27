package com.battleship.engine

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Tiros de un turno. Sin la variante «salvas» contiene un solo tiro. */
@Serializable
data class Salvo(val shooter: Player, val shots: List<Coordinate>)

/**
 * Resultado de un tiro. [Hit] no identifica el barco; solo [Sunk] lo revela, con su posición
 * completa, para que el rival pueda dibujarlo sin conocer el resto de la flota.
 */
@Serializable
sealed interface ShotResult {
    @Serializable @SerialName("miss")
    data object Miss : ShotResult

    @Serializable @SerialName("hit")
    data object Hit : ShotResult

    @Serializable @SerialName("sunk")
    data class Sunk(val ship: ShipPlacement) : ShotResult
}

@Serializable
data class ShotRecord(val target: Coordinate, val result: ShotResult) {
    val isHit: Boolean get() = result != ShotResult.Miss
}

/** Resultados de una salva, en el orden en que se dispararon y entregados juntos. */
@Serializable
data class SalvoReport(val shooter: Player, val shots: List<ShotRecord>) {
    val salvo: Salvo get() = Salvo(shooter, shots.map { it.target })
    val hits: Int get() = shots.count { it.isHit }
    val sunk: List<ShipPlacement> get() = shots.mapNotNull { (it.result as? ShotResult.Sunk)?.ship }
}
