package com.battleship.game

import com.battleship.engine.BoardSize
import com.battleship.engine.Coordinate
import com.battleship.engine.EngineResult
import com.battleship.engine.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Una partida 10×10 guardada antes de los tamaños de tablero se restaura, sigue igual y termina. */
class OldSaveTest {
    // Guardada por la versión anterior: contra la computadora (difícil), salvas, a mitad de la batalla.
    private val saved = mapOf(
        "version" to """1""",
        "id" to """af3f8d49-0ec9-436b-bf27-0518a5788356""",
        "name_one" to """Ana""",
        "name_two" to """Compu""",
        "repeat_turn" to """false""",
        "ships_touch" to """false""",
        "salvo" to """true""",
        "first_player" to """ONE""",
        "opponent" to """computer""",
        "level" to """HARD""",
        "seed" to """42""",
        "phase" to """battle""",
        "state" to """{"config":{"salvo":true},"fleetOne":{"ships":[{"type":"CARRIER","origin":{"row":0,"column":0},"orientation":"HORIZONTAL"},{"type":"BATTLESHIP","origin":{"row":4,"column":3},"orientation":"VERTICAL"},{"type":"CRUISER","origin":{"row":6,"column":5},"orientation":"HORIZONTAL"},{"type":"SUBMARINE","origin":{"row":7,"column":9},"orientation":"VERTICAL"},{"type":"DESTROYER","origin":{"row":1,"column":8},"orientation":"VERTICAL"}]},"fleetTwo":{"ships":[{"type":"CARRIER","origin":{"row":3,"column":2},"orientation":"VERTICAL"},{"type":"BATTLESHIP","origin":{"row":1,"column":4},"orientation":"VERTICAL"},{"type":"CRUISER","origin":{"row":4,"column":8},"orientation":"VERTICAL"},{"type":"SUBMARINE","origin":{"row":7,"column":6},"orientation":"VERTICAL"},{"type":"DESTROYER","origin":{"row":0,"column":0},"orientation":"VERTICAL"}]},"firstPlayer":"ONE","history":[{"shooter":"ONE","shots":[{"target":{"row":4,"column":5},"result":{"type":"miss"}},{"target":{"row":7,"column":6},"result":{"type":"hit"}},{"target":{"row":2,"column":2},"result":{"type":"miss"}},{"target":{"row":2,"column":6},"result":{"type":"miss"}},{"target":{"row":3,"column":4},"result":{"type":"hit"}}]},{"shooter":"TWO","shots":[{"target":{"row":2,"column":6},"result":{"type":"miss"}},{"target":{"row":3,"column":3},"result":{"type":"miss"}},{"target":{"row":6,"column":4},"result":{"type":"miss"}},{"target":{"row":5,"column":7},"result":{"type":"miss"}},{"target":{"row":0,"column":4},"result":{"type":"hit"}}]},{"shooter":"ONE","shots":[{"target":{"row":9,"column":8},"result":{"type":"miss"}},{"target":{"row":3,"column":9},"result":{"type":"miss"}},{"target":{"row":5,"column":2},"result":{"type":"hit"}},{"target":{"row":2,"column":5},"result":{"type":"miss"}},{"target":{"row":6,"column":5},"result":{"type":"miss"}}]},{"shooter":"TWO","shots":[{"target":{"row":0,"column":3},"result":{"type":"hit"}},{"target":{"row":1,"column":4},"result":{"type":"miss"}},{"target":{"row":0,"column":5},"result":{"type":"miss"}},{"target":{"row":1,"column":1},"result":{"type":"miss"}},{"target":{"row":4,"column":2},"result":{"type":"miss"}}]},{"shooter":"ONE","shots":[{"target":{"row":0,"column":6},"result":{"type":"miss"}},{"target":{"row":5,"column":8},"result":{"type":"hit"}},{"target":{"row":5,"column":5},"result":{"type":"miss"}},{"target":{"row":3,"column":2},"result":{"type":"hit"}},{"target":{"row":3,"column":8},"result":{"type":"miss"}}]},{"shooter":"TWO","shots":[{"target":{"row":0,"column":2},"result":{"type":"hit"}},{"target":{"row":3,"column":5},"result":{"type":"miss"}},{"target":{"row":2,"column":0},"result":{"type":"miss"}},{"target":{"row":5,"column":1},"result":{"type":"miss"}},{"target":{"row":4,"column":4},"result":{"type":"miss"}}]}]}""",
    )

    private fun EngineResult<LocalMatch>.ok(): LocalMatch = (this as EngineResult.Ok).value

    @Test
    fun anOldTenByTenSaveRestoresPlaysTheSameAndFinishes() {
        var match = LocalMatchCodec.decode(saved)!!
        assertEquals(BoardSize.CLASSIC, match.config.boardSize)
        var state = (match.phase as MatchPhase.Battle).state
        match = match.fire(listOf("A1", "B1", "C1", "D1", "E1").map { Coordinate.parse(it)!! }).ok()
        state = (match.phase as MatchPhase.Battle).state
        match = match.computerTurn(state.history.size).ok()
        state = (match.phase as MatchPhase.Battle).state
        // Los mismos tiros que hacía la computadora con esta partida antes del cambio.
        assertEquals(listOf("B1", "C3", "D6", "G5", "E3"), state.history.last().shots.map { it.target.label })

        while (!state.isOver) {
            match = if (state.currentPlayer == Player.ONE) {
                val unshot = Coordinate.all - state.shotsReceived(Player.TWO).map { it.target }.toSet()
                match.fire(unshot.take(state.shotsAllowed)).ok()
            } else match.computerTurn(state.history.size).ok()
            state = (match.phase as MatchPhase.Battle).state
        }
        assertTrue(match.finish().phase is MatchPhase.Finished)
    }
}
