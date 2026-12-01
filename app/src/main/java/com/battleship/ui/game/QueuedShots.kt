package com.battleship.ui.game

import com.battleship.engine.BOARD_SIZE
import com.battleship.engine.Coordinate
import com.battleship.engine.GameState
import com.battleship.engine.Player
import com.battleship.engine.SalvoReport

/*
 * Marcas de los próximos disparos (partida remota): mientras juega el rival, el jugador marca en
 * el tablero rival dónde va a tirar. Son locales: no se envían ni cambian el motor.
 */

/**
 * Tiros que le tocarían a [me] en su próximo turno: 1 en reglas clásicas; con salvas, uno por barco
 * propio a flote, nunca más que las [unshot] celdas rivales sin disparar. Es la regla de
 * [GameState.shotsAllowed], pero para [me] aunque juegue el rival.
 */
fun queuedCap(salvo: Boolean, myAfloat: Int, unshot: Int): Int =
    minOf(if (salvo) myAfloat else 1, unshot).coerceAtLeast(0)

/** [queuedCap] de [me] en [this]. 0 si la partida terminó. */
fun GameState.myShots(me: Player): Int {
    if (currentPlayer == null) return 0
    return queuedCap(config.salvo, shipsAfloat(me), BOARD_SIZE * BOARD_SIZE - shotsReceived(me.opponent).size)
}

/**
 * Identifica las marcas vigentes: cuántos disparos propios ya se resolvieron. Los tiros del rival,
 * aunque encadene varios, no lo cambian; cuando se resuelve el disparo propio, las marcas se borran.
 */
fun markKey(history: List<SalvoReport>, me: Player): Int = history.count { it.shooter == me }

/**
 * Tocar [cell] con [marks] hechas: la desmarca si ya estaba; sin salvas la reemplaza; con salvas la
 * agrega al final si no se llegó a [cap]. null si el toque no cambia nada.
 */
fun toggleMark(marks: List<Coordinate>, cell: Coordinate, salvo: Boolean, cap: Int): List<Coordinate>? = when {
    cell in marks -> marks - cell
    cap <= 0 -> null
    !salvo -> listOf(cell)
    marks.size < cap -> marks + cell
    else -> null
}

/** Marcas que siguen valiendo y las que se descartaron, cada lista en el orden en que se marcaron. */
data class TrimmedMarks(val kept: List<Coordinate>, val dropped: List<Coordinate>)

/** Si hay más marcas que [cap] tiros, valen las primeras que se marcaron. */
fun trimMarks(marks: List<Coordinate>, cap: Int): TrimmedMarks {
    val keep = cap.coerceAtLeast(0)
    return TrimmedMarks(marks.take(keep), marks.drop(keep))
}
