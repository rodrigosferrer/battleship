package com.battleship.game

import com.battleship.engine.BoardSize
import com.battleship.engine.GameConfig
import com.battleship.engine.TurnTimer

/**
 * Lista central de reglas nuevas disponibles. Una regla cuyo control no está encendido aquí no se
 * muestra en ningún selector y se aplica siempre con su valor por defecto, sea lo que sea lo que
 * haya guardado. Cada función que le da comportamiento a su regla enciende su propia entrada.
 */
data class AvailableRules(
    val boardSize: Boolean = false,
    val specialShots: Boolean = false,
    val turnTimer: Boolean = false,
) {
    /** [config] con cada regla no disponible en su valor por defecto. */
    fun sanitize(config: GameConfig): GameConfig = config.copy(
        boardSize = if (boardSize) config.boardSize else BoardSize.CLASSIC,
        specialShots = specialShots && config.specialShots,
        turnTimer = if (turnTimer) config.turnTimer else TurnTimer.OFF,
    )

    companion object {
        /** Lo que ofrece la app hoy: el tamaño del tablero, los tiros especiales y el tiempo por turno (solo en los modos de red). */
        val CURRENT = AvailableRules(boardSize = true, specialShots = true, turnTimer = true)
    }
}
