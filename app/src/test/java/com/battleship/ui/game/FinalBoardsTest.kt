package com.battleship.ui.game

import com.battleship.engine.BoardView
import com.battleship.engine.CellState
import com.battleship.engine.Coordinate
import com.battleship.engine.Fleet
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.GameState
import com.battleship.engine.Player
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Qué tablero muestra la pantalla final: cada modo × quién ganó × regla activa o apagada. */
class FinalBoardsTest {
    private val hide = GameConfig(hideUnfoundShips = true)

    private fun fleet(seed: Int): Fleet = FleetLayout.random(GameConfig.CLASSIC, Random(seed)).toFleet().getOrNull()!!

    /**
     * Partida terminada: [winner] hunde toda la flota rival y el perdedor le hunde tres barcos,
     * así que al ganador le quedan 2 a flote sin tocar. Si [known] no es null, es el estado de un
     * dispositivo que solo conoce la flota de ese jugador (dos dispositivos o en línea).
     */
    private fun finished(config: GameConfig, winner: Player, known: Player? = null): GameState {
        val fleets = mapOf(Player.ONE to fleet(1), Player.TWO to fleet(2))
        var full = GameState.start(config, fleets.getValue(Player.ONE), fleets.getValue(Player.TWO), winner).getOrNull()!!
        var device = GameState.start(
            config,
            fleets.getValue(Player.ONE).takeIf { known != Player.TWO },
            fleets.getValue(Player.TWO).takeIf { known != Player.ONE },
            winner,
        ).getOrNull()!!
        val winnerShots = fleets.getValue(winner.opponent).ships.flatMap { it.cells }
        val water = Coordinate.all.filter { fleets.getValue(winner).shipAt(it) == null }
        // El perdedor hunde los tres primeros barcos del ganador y después tira al agua.
        val loserShots = fleets.getValue(winner).ships.take(3).flatMap { it.cells } + water
        var w = 0
        var l = 0
        while (!full.isOver) {
            val shooter = full.currentPlayer!!
            val target = if (shooter == winner) winnerShots[w++] else loserShots[l++]
            val move = full.fire(shooter, target).getOrNull()!!
            full = move.state
            device = device.applyReport(move.report).getOrNull()!!
        }
        assertEquals(winner, device.winner)
        assertEquals(2, device.shipsAfloat(winner))
        return device
    }

    private fun BoardView.count(predicate: (CellState) -> Boolean) = cells.count(predicate)

    /** Solo agua, impactos y hundidos: los 3 barcos hundidos del ganador y ningún barco sin encontrar. */
    private fun assertOnlyDiscovered(board: BoardView, state: GameState, winner: Player) {
        assertEquals(state.targetBoard(winner.opponent), board)
        assertEquals("no se ve ningún barco a flote", 0, board.count { it is CellState.Ship })
        assertEquals("ni impactos sueltos: el perdedor hundió lo que tocó", 0, board.count { it is CellState.Hit })
        assertEquals(state.sunkShips(winner).sumOf { it.type.length }, board.count { it is CellState.Sunk })
        assertTrue("los fallos del perdedor se ven", board.count { it is CellState.Miss } > 0)
    }

    @Test
    fun `un dispositivo con la regla activa - el tablero del ganador muestra solo lo descubierto y sin casco`() {
        for (winner in Player.entries) {
            val state = finished(hide, winner)
            val loser = winner.opponent

            val shown = FinalBoards.local(state, winner, vsComputer = false)
            assertOnlyDiscovered(shown.board, state, winner)
            assertNull("sin casco debajo de los impactos", shown.fleet)
            assertNotEquals(state.ownBoard(winner).getOrNull(), shown.board)

            val loserShown = FinalBoards.local(state, loser, vsComputer = false)
            assertEquals(FinalBoard(state.ownBoard(loser).getOrNull()!!, state.fleet(loser)), loserShown)
        }
    }

    @Test
    fun `un dispositivo con la regla apagada - los dos tableros completos con su flota`() {
        for (winner in Player.entries) {
            val state = finished(GameConfig.CLASSIC, winner)
            for (p in Player.entries) {
                assertEquals(
                    FinalBoard(state.ownBoard(p).getOrNull()!!, state.fleet(p)),
                    FinalBoards.local(state, p, vsComputer = false),
                )
            }
            val afloat = state.fleet(winner)!!.ships.drop(3).sumOf { it.type.length }
            assertEquals("los 2 barcos a flote se ven", afloat, state.ownBoard(winner).getOrNull()!!.count { it is CellState.Ship })
        }
    }

    @Test
    fun `contra la computadora con la regla activa - si gana la computadora no se ven sus barcos sin encontrar`() {
        val state = finished(hide, Player.TWO)
        val computer = FinalBoards.local(state, Player.TWO, vsComputer = true)
        assertOnlyDiscovered(computer.board, state, Player.TWO)
        assertEquals(state.targetBoard(Player.ONE), computer.board)
        assertNull(computer.fleet)
        // La persona perdió: su tablero, como siempre.
        assertEquals(
            FinalBoard(state.ownBoard(Player.ONE).getOrNull()!!, state.fleet(Player.ONE)),
            FinalBoards.local(state, Player.ONE, vsComputer = true),
        )
    }

    @Test
    fun `contra la computadora con la regla activa - si gana la persona todo queda como sin la regla`() {
        val state = finished(hide, Player.ONE)
        val off = finished(GameConfig.CLASSIC, Player.ONE)
        for (p in Player.entries) {
            assertEquals(FinalBoards.local(off, p, vsComputer = true), FinalBoards.local(state, p, vsComputer = true))
        }
        assertEquals(
            "a la persona no se le oculta su propia flota",
            FinalBoard(state.ownBoard(Player.ONE).getOrNull()!!, state.fleet(Player.ONE)),
            FinalBoards.local(state, Player.ONE, vsComputer = true),
        )
    }

    @Test
    fun `contra la computadora con la regla apagada - el tablero de la computadora completo y sin casco`() {
        for (winner in Player.entries) {
            val state = finished(GameConfig.CLASSIC, winner)
            assertEquals(
                FinalBoard(state.ownBoard(Player.ONE).getOrNull()!!, state.fleet(Player.ONE)),
                FinalBoards.local(state, Player.ONE, vsComputer = true),
            )
            assertEquals(
                FinalBoard(state.ownBoard(Player.TWO).getOrNull()!!, null),
                FinalBoards.local(state, Player.TWO, vsComputer = true),
            )
        }
    }

    @Test
    fun `dos dispositivos y en línea con la regla activa - el rival se ve como lo descubrí aunque llegue su flota`() {
        for (me in Player.entries) for (winner in Player.entries) {
            val state = finished(hide, winner, known = me)
            val revealed = finished(hide, winner).ownBoard(me.opponent).getOrNull()!!
            assertEquals(state.targetBoard(me), FinalBoards.remoteRival(state, me, null))
            assertEquals(state.targetBoard(me), FinalBoards.remoteRival(state, me, revealed))
            if (winner != me) {
                assertOnlyDiscovered(FinalBoards.remoteRival(state, me, revealed), state, winner)
                assertNotEquals(revealed, FinalBoards.remoteRival(state, me, revealed))
            }
        }
    }

    @Test
    fun `dos dispositivos y en línea con la regla apagada - la flota rival se muestra cuando llega`() {
        for (me in Player.entries) for (winner in Player.entries) {
            val state = finished(GameConfig.CLASSIC, winner, known = me)
            val revealed = finished(GameConfig.CLASSIC, winner).ownBoard(me.opponent).getOrNull()!!
            assertEquals("mientras no llega, lo descubierto", state.targetBoard(me), FinalBoards.remoteRival(state, me, null))
            assertEquals(revealed, FinalBoards.remoteRival(state, me, revealed))
        }
    }
}
