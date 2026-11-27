package com.battleship.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SerializationTest {
    private fun roundTrip(state: GameState): GameState = EngineJson.decodeState(EngineJson.encodeState(state)).ok()

    @Test
    fun savingAndRestoringAtAnyPointGivesAnIdenticalGameThatContinuesTheSame() {
        for (config in GameConfig.ALL) for (seed in 0 until 3) {
            val (states, salvos) = randomGame(config, seed)
            for ((i, state) in states.withIndex()) {
                val restored = roundTrip(state)
                assertEquals(state, restored)
                assertEquals(state.currentPlayer, restored.currentPlayer)
                assertEquals(state.stats(), restored.stats())
                // Desde el estado restaurado, el resto de la partida da exactamente lo mismo.
                var original = state
                var copy = restored
                for (salvo in salvos.drop(i)) {
                    val a = original.resolve(salvo).ok()
                    val b = copy.resolve(salvo).ok()
                    assertEquals(a.report, b.report)
                    original = a.state
                    copy = b.state
                }
                assertEquals(states.last(), copy)
            }
        }
    }

    @Test
    fun twoPhoneStateWithoutRivalFleetRoundTrips() {
        val (states, _) = randomGame(GameConfig(salvo = true), 7)
        val mid = states[states.size / 2]
        val device = GameState(mid.config, mid.fleetOne, null, mid.firstPlayer, mid.history)
        assertEquals(device, roundTrip(device))
    }

    @Test
    fun layoutFleetAndMessagesRoundTrip() {
        val layout = FleetLayout.empty(GameConfig.CLASSIC).place(ship(ShipType.CARRIER, "B2")).ok()
        assertEquals(layout, EngineJson.decodeLayout(EngineJson.encodeLayout(layout)).ok())
        val fleet = standardFleet()
        assertEquals(fleet, EngineJson.decodeFleet(EngineJson.encodeFleet(fleet), GameConfig.CLASSIC).ok())
        val messages = listOf(
            GameMessage.Setup(GameConfig(salvo = true, shipsCanTouch = true), Player.TWO),
            GameMessage.Fire(Salvo(Player.ONE, listOf(c("A1"), c("J10")))),
            GameMessage.Report(
                SalvoReport(
                    Player.ONE,
                    listOf(
                        ShotRecord(c("A1"), ShotResult.Hit),
                        ShotRecord(c("B9"), ShotResult.Sunk(ship(ShipType.DESTROYER, "A9"))),
                        ShotRecord(c("J10"), ShotResult.Miss),
                    ),
                ),
            ),
        )
        for (message in messages) assertEquals(message, EngineJson.decodeMessage(EngineJson.encodeMessage(message)).ok())
    }

    @Test
    fun malformedDataIsAnErrorNotAnException() {
        for (text in listOf("", "{", "null", "{\"type\":\"nope\"}", "[1,2]", "{\"config\":{}}")) {
            assertTrue(EngineJson.decodeState(text).err() is GameError.MalformedData)
            assertTrue(EngineJson.decodeMessage(text).err() is GameError.MalformedData)
        }
        assertTrue(EngineJson.decodeFleet("{\"ships\":[]}", GameConfig.CLASSIC).err() is GameError.IncompleteFleet)
    }

    @Test
    fun tamperedSavedGameIsRejected() {
        val state = localGame().fire(Player.ONE, c("J1")).ok().state
        val text = EngineJson.encodeState(state)
        val forged = text.replace("\"type\":\"miss\"", "\"type\":\"hit\"")
        assertTrue(forged != text)
        assertTrue(EngineJson.decodeState(forged).err() is GameError.InvalidReport)
        val outOfTurn = text.replace("\"firstPlayer\":\"ONE\"", "\"firstPlayer\":\"TWO\"")
        assertTrue(outOfTurn != text)
        assertTrue(EngineJson.decodeState(outOfTurn).err() is GameError.NotYourTurn)
    }

    @Test
    fun tamperedLayoutDropsInvalidShips() {
        val text = EngineJson.encodeLayout(FleetLayout(GameConfig.CLASSIC, listOf(ship(ShipType.CARRIER, "H1"))))
        assertEquals(emptyList<ShipPlacement>(), EngineJson.decodeLayout(text).ok().ships)
    }
}
