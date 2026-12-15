package com.battleship.game

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Ritmo del turno de la computadora: espera a que la persona esté mirando la partida ([watching]
 * en true), muestra que piensa durante [pauseMs] y recién entonces llama a [fire], una sola vez.
 * Si la persona deja de mirar durante la pausa (abre Recientes, toca Inicio, abre un diálogo),
 * no dispara: al volver empieza otra pausa completa, para que vea pensar a la computadora y
 * después el tiro.
 *
 * @param onThink se llama al empezar cada pausa.
 */
suspend fun playWhenWatched(
    watching: Flow<Boolean>,
    pauseMs: () -> Long,
    onThink: () -> Unit,
    fire: () -> Unit,
) {
    while (true) {
        watching.first { it }
        onThink()
        val left = withTimeoutOrNull(pauseMs()) { watching.first { !it } }
        if (left == null) {
            fire()
            return
        }
    }
}
