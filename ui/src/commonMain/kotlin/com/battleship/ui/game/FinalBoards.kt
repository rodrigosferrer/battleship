package com.battleship.ui.game

import com.battleship.engine.BoardView
import com.battleship.engine.Fleet
import com.battleship.engine.GameState
import com.battleship.engine.Player

/** Tablero de un jugador en la pantalla final. [fleet] dibuja el casco debajo de los impactos; null, sin casco. */
data class FinalBoard(val board: BoardView, val fleet: Fleet?)

/**
 * Qué tablero muestra la pantalla final de cada jugador. Con `GameConfig.hideUnfoundShips` el
 * tablero del ganador se muestra como lo descubrió el perdedor ([GameState.targetBoard]): agua,
 * impactos, hundidos y lo que barrió su sonar, sin los barcos que nadie encontró ni el casco bajo
 * los impactos. El del
 * perdedor no cambia: todos sus barcos están hundidos. Con la regla apagada todo queda completo.
 */
object FinalBoards {
    /**
     * Un dispositivo ([vsComputer] = false) o contra la computadora, que es siempre [Player.TWO].
     * En un dispositivo la pantalla la ven los dos, así que el tablero del ganador se oculta
     * también para él. Contra la computadora solo se oculta el de la máquina cuando gana: a la
     * persona no se le oculta su propia flota.
     */
    fun local(state: GameState, player: Player, vsComputer: Boolean): FinalBoard {
        val human = !vsComputer || player == Player.ONE
        val hidden = state.config.hideUnfoundShips && state.winner == player && !(vsComputer && human)
        if (hidden) return FinalBoard(state.targetBoard(player.opponent), null)
        // El tablero de la computadora es el rival: sus impactos se ven sin casco.
        return FinalBoard(state.ownBoard(player).getOrNull()!!, state.fleet(player).takeIf { human })
    }

    /**
     * Tablero del rival en dos dispositivos y en línea. [revealed] es el tablero completo armado
     * con la flota que el rival envió al terminar, o null si todavía no llegó. Con la regla
     * activa se muestra siempre lo que [me] descubrió, aunque la flota ya haya llegado.
     */
    fun remoteRival(state: GameState, me: Player, revealed: BoardView?): BoardView =
        if (state.config.hideUnfoundShips) state.targetBoard(me) else revealed ?: state.targetBoard(me)
}
