package com.battleship.engine

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Tiros especiales: con «tiros especiales» encendida, cada jugador tiene uno de cada uno por partida. */
@Serializable
enum class Special {
    /** Revela, sin dañar, qué celdas sin disparar del 3×3 alrededor del centro tienen barco. */
    SONAR,

    /** Dispara al centro y a sus cuatro vecinas en cruz que estén en el tablero y sin disparar. */
    BOMB,
}

@Serializable
data class SpecialShot(val kind: Special, val centre: Coordinate) {
    /**
     * Celdas que alcanza en un tablero de [size], disparadas o no, siempre en el mismo orden (lo
     * comparan los dos dispositivos): el sonar, el 3×3 por filas; la bomba, el centro y después
     * arriba, abajo, izquierda y derecha. Las que caen fuera del tablero no cuentan.
     */
    fun cells(size: BoardSize): List<Coordinate> {
        val (r, c) = centre
        val area = when (kind) {
            Special.SONAR -> (-1..1).flatMap { dr -> (-1..1).map { dc -> Coordinate(r + dr, c + dc) } }
            Special.BOMB -> listOf(Coordinate(r, c), Coordinate(r - 1, c), Coordinate(r + 1, c), Coordinate(r, c - 1), Coordinate(r, c + 1))
        }
        return area.filter { it.isOn(size) }
    }
}

/**
 * Tiros de un turno. Sin la variante «salvas» contiene un solo tiro. Con [special] es el turno
 * entero: la bomba lleva sus celdas en [shots] y el sonar ninguna.
 */
@Serializable
data class Salvo(val shooter: Player, val shots: List<Coordinate>, val special: SpecialShot? = null)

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

/** Una celda que barrió el sonar: si tiene parte de un barco. No es un tiro. */
@Serializable
data class ScanRecord(val target: Coordinate, val ship: Boolean)

/**
 * Resultados de una salva, en el orden en que se dispararon y entregados juntos. Con un sonar,
 * [shots] queda vacío y [scan] trae las celdas barridas.
 */
@Serializable
data class SalvoReport(
    val shooter: Player,
    val shots: List<ShotRecord>,
    val special: SpecialShot? = null,
    val scan: List<ScanRecord> = emptyList(),
) {
    val salvo: Salvo get() = Salvo(shooter, shots.map { it.target }, special)
    val hits: Int get() = shots.count { it.isHit }
    val sunk: List<ShipPlacement> get() = shots.mapNotNull { (it.result as? ShotResult.Sunk)?.ship }
}
