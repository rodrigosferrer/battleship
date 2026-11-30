package com.battleship.online

import com.battleship.engine.CellState
import com.battleship.engine.Coordinate
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.nearby.EndReason
import com.battleship.nearby.FakeNetwork
import com.battleship.nearby.Link
import com.battleship.nearby.NearbySession
import com.battleship.nearby.Role
import com.battleship.nearby.Stage
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La sesión en línea tal como la arma la app ([onlineSession], con [OnlineTiming] y
 * [playInRoom]) sobre un transporte falso: el saludo es automático, el invitado ve las reglas de
 * la sala y la espera de reconexión es de 5 minutos.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OnlineSessionFlowTest {

    private class Pair2(val test: TestScope, config: GameConfig, seed: Int = 0) {
        val network = FakeNetwork()
        val hostDevice = network.device("host")
        val guestDevice = network.device("guest")
        private val hostRoom = Room("ABCDEF", Role.HOST, "uid-host", null, config)
        private val guestRoom = Room("ABCDEF", Role.GUEST, "uid-host", "uid-guest", config)
        val host: NearbySession = onlineSession(hostDevice, hostRoom, test.backgroundScope, "Ana", Random(seed)).first
        val guest: NearbySession = onlineSession(guestDevice, guestRoom, test.backgroundScope, "Beto", Random(seed + 1)).first
        val random = Random(seed + 2)

        fun settle() = test.runCurrent()
        fun stageOf(session: NearbySession) = session.state.value.stage
        fun battle(session: NearbySession) = stageOf(session) as Stage.Battle
        fun both() = listOf(host, guest)

        fun placeBoth() {
            if (stageOf(guest) == Stage.Rules) guest.startPlacing()
            for (session in both()) {
                val config = session.state.value.config!!
                session.ready(FleetLayout.random(config, random).toFleet().getOrNull()!!)
                settle()
            }
        }

        fun shooter(): NearbySession? = both().firstOrNull { session ->
            val battle = stageOf(session) as? Stage.Battle ?: return@firstOrNull false
            battle.pending == null && battle.state.currentPlayer == session.state.value.me
        }

        fun rivalOf(session: NearbySession) = if (session == host) guest else host
        fun deviceOf(session: NearbySession) = if (session == host) hostDevice else guestDevice

        fun shots(session: NearbySession): List<Coordinate> {
            val state = battle(session).state
            val open = Coordinate.all.filter { state.targetBoard(session.state.value.me!!)[it] == CellState.Water }
            return open.shuffled(random).take(state.shotsAllowed)
        }

        fun fireOnce() {
            val shooter = shooter()!!
            shooter.fire(shots(shooter))
            settle()
        }

        fun playToEnd() {
            var guard = 0
            while (both().any { stageOf(it) is Stage.Battle }) {
                fireOnce()
                check(++guard < 500) { "la partida no termina" }
            }
        }
    }

    /** Ningún jugador tiene un disparo repetido a la misma celda en el historial. */
    private fun assertNoRepeatedShots(session: NearbySession) {
        val history = (session.state.value.stage as Stage.Battle).state.history
        val perShooter = history.flatMap { turn -> turn.shots.map { turn.shooter to it.target } }
        assertEquals(perShooter.size, perShooter.toSet().size)
    }

    @Test
    fun theGuestSeesTheRoomRulesAndBothPlayAFullGameWithARematch() = runTest {
        for ((index, config) in listOf(GameConfig.CLASSIC, GameConfig(salvo = true)).withIndex()) {
            val pair = Pair2(this, config, seed = 20 + index)
            pair.settle()
            for (session in pair.both()) assertEquals(Link.CONNECTED, session.state.value.link)
            assertEquals(Stage.Rules, pair.stageOf(pair.guest))
            assertEquals(config, pair.guest.state.value.config)
            assertEquals("Ana", pair.guest.state.value.rivalName)
            assertEquals("Beto", pair.host.state.value.rivalName)

            pair.placeBoth()
            pair.playToEnd()
            val hostOver = pair.stageOf(pair.host) as Stage.Over
            val guestOver = pair.stageOf(pair.guest) as Stage.Over
            assertEquals(hostOver.state.history, guestOver.state.history)
            assertNotNull(hostOver.state.winner)

            pair.host.requestRematch()
            pair.settle()
            pair.guest.requestRematch()
            pair.settle()
            for (session in pair.both()) {
                assertTrue(pair.stageOf(session) is Stage.Placing)
                assertEquals(config, session.state.value.config)
            }
            pair.placeBoth()
            pair.playToEnd()
            assertTrue(pair.stageOf(pair.guest) is Stage.Over)
            assertEquals(1, pair.network.connectionsMade)
        }
    }

    @Test
    fun abandoningLosesAndTheRivalSeesIt() = runTest {
        val pair = Pair2(this, GameConfig.CLASSIC, seed = 30)
        pair.settle()
        pair.placeBoth()
        pair.fireOnce()
        pair.guest.leave()
        pair.settle()
        assertEquals(Stage.RivalAbandoned, pair.stageOf(pair.host))
        advanceTimeBy(5_000)
        pair.settle()
        assertTrue(pair.hostDevice.stopped && pair.guestDevice.stopped)
        assertEquals(Stage.RivalAbandoned, pair.stageOf(pair.host))
    }

    @Test
    fun aOneMinuteCutWithAShotInTheAirContinuesWithoutLostOrRepeatedShots() = runTest {
        val pair = Pair2(this, GameConfig(salvo = true), seed = 40)
        pair.settle()
        pair.placeBoth()
        repeat(4) { pair.fireOnce() }

        val shooter = pair.shooter()!!
        val defender = pair.rivalOf(shooter)
        val before = pair.battle(shooter).state.history
        pair.network.hold(pair.deviceOf(shooter))
        shooter.fire(pair.shots(shooter))
        pair.settle()
        pair.network.radioOn = false
        pair.network.cut()
        pair.settle()
        for (session in pair.both()) assertEquals(Link.RECONNECTING, session.state.value.link)

        advanceTimeBy(60_000)
        pair.settle()
        for (session in pair.both()) {
            assertEquals(Link.RECONNECTING, session.state.value.link)
            assertTrue(pair.stageOf(session) is Stage.Battle)
        }
        pair.network.radioOn = true
        pair.settle()
        for (session in pair.both()) assertEquals(Link.CONNECTED, session.state.value.link)
        assertEquals(before.size + 1, pair.battle(defender).state.history.size)
        assertEquals(pair.battle(defender).state.history, pair.battle(shooter).state.history)
        assertNull(pair.battle(shooter).pending)
        for (session in pair.both()) assertNoRepeatedShots(session)

        pair.playToEnd()
        val hostOver = pair.stageOf(pair.host) as Stage.Over
        assertEquals(hostOver.state.history, (pair.stageOf(pair.guest) as Stage.Over).state.history)
    }

    @Test
    fun theGameWaitsFiveMinutesAndThenEndsWithoutAWinner() = runTest {
        val pair = Pair2(this, GameConfig.CLASSIC, seed = 50)
        pair.settle()
        pair.placeBoth()
        pair.fireOnce()
        pair.network.radioOn = false
        pair.network.cut()
        pair.settle()
        advanceTimeBy(ONLINE_RECONNECT_WINDOW_MS - 1_000)
        pair.settle()
        for (session in pair.both()) {
            assertEquals(Link.RECONNECTING, session.state.value.link)
            assertTrue(pair.stageOf(session) is Stage.Battle)
        }
        advanceTimeBy(2_000)
        pair.settle()
        for (session in pair.both()) assertEquals(Stage.Ended(EndReason.CONNECTION_LOST), pair.stageOf(session))
        assertFalse(pair.guestDevice.discovering)
        assertNull(pair.hostDevice.advertising)
    }
}
