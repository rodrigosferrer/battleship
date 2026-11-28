package com.battleship.nearby

import com.battleship.engine.GameConfig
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

/** La sala sin radio real: pista por tiempo de espera, radios apagadas y fallas con código. */
@OptIn(ExperimentalCoroutinesApi::class)
class NearbyLobbyTest {
    private class Room(val test: TestScope) {
        val network = FakeNetwork()
        val hostDevice = network.device("host")
        val guestDevice = network.device("guest")
        val host = NearbySession(hostDevice, test.backgroundScope, "Ana")
        val guest = NearbySession(guestDevice, test.backgroundScope, "Beto")

        fun settle() = test.runCurrent()
        fun pass(ms: Long) {
            test.advanceTimeBy(ms)
            test.runCurrent()
        }
    }

    @Test
    fun browsingWithoutGamesShowsTheHintAfterTwentySecondsAndKeepsSearching() = runTest {
        val room = Room(this)
        room.guest.browse()
        room.settle()
        room.pass(19_000)
        assertFalse(room.guest.state.value.lobbyHint)
        room.pass(1_500)
        assertTrue(room.guest.state.value.lobbyHint)
        assertTrue(room.guestDevice.discovering)

        // La partida aparece tarde: la pista se va y se puede unir igual.
        room.host.host(GameConfig.CLASSIC)
        room.settle()
        val browsing = room.guest.state.value.stage as Stage.Browsing
        assertFalse(room.guest.state.value.lobbyHint)
        room.guest.join(browsing.games.single())
        room.settle()
        assertTrue(room.guest.state.value.stage is Stage.Verifying)
        assertTrue(room.host.state.value.stage is Stage.Verifying)
    }

    @Test
    fun hostWaitingAloneShowsTheHintAndStaysVisible() = runTest {
        val room = Room(this)
        room.host.host(GameConfig.CLASSIC)
        room.settle()
        room.pass(20_500)
        assertTrue(room.host.state.value.lobbyHint)
        assertEquals(Stage.Hosting, room.host.state.value.stage)
        assertNotNull(room.hostDevice.advertising)
    }

    @Test
    fun theHintDoesNotRunInTheBackground() = runTest {
        val room = Room(this)
        room.guest.browse()
        room.settle()
        room.pass(15_000)
        room.guest.pauseLobby()
        room.pass(30_000)
        assertFalse(room.guest.state.value.lobbyHint)
        room.guest.resumeLobby()
        room.pass(15_000)
        assertFalse(room.guest.state.value.lobbyHint)
        room.pass(6_000)
        assertTrue(room.guest.state.value.lobbyHint)
    }

    @Test
    fun withRadiosOffTheLobbyWaitsAndResumesByItself() = runTest {
        val room = Room(this)
        room.host.radiosReady(false)
        room.guest.radiosReady(false)
        room.host.host(GameConfig.CLASSIC)
        room.guest.browse()
        room.settle()
        assertEquals(Stage.Hosting, room.host.state.value.stage)
        assertTrue(room.guest.state.value.stage is Stage.Browsing)
        assertNull(room.hostDevice.advertising)
        assertFalse(room.guestDevice.discovering)
        assertEquals(0, room.hostDevice.starts + room.guestDevice.starts)
        room.pass(30_000)
        assertFalse(room.guest.state.value.lobbyHint)

        room.host.radiosReady(true)
        room.guest.radiosReady(true)
        room.settle()
        assertNotNull(room.hostDevice.advertising)
        assertTrue(room.guestDevice.discovering)
        assertEquals(1, (room.guest.state.value.stage as Stage.Browsing).games.size)

        // Apagar a mitad de la búsqueda la detiene; encender la retoma.
        room.guest.radiosReady(false)
        assertFalse(room.guestDevice.discovering)
        room.guest.radiosReady(true)
        room.settle()
        assertTrue(room.guestDevice.discovering)
    }

    @Test
    fun aRejectedSearchEndsWithTheOperationAndItsCode() = runTest {
        val room = Room(this)
        room.guestDevice.failWith = 8034
        room.guest.browse()
        room.settle()
        assertEquals(
            Stage.Ended(EndReason.TRANSPORT_FAILED, TransportEvent.Failure(TransportEvent.Operation.DISCOVER, 8034)),
            room.guest.state.value.stage,
        )
        room.hostDevice.failWith = 8001
        room.host.host(GameConfig.CLASSIC)
        room.settle()
        val ended = room.host.state.value.stage as Stage.Ended
        assertEquals(TransportEvent.Operation.ADVERTISE, ended.failure?.operation)
        assertEquals(8001, ended.failure?.statusCode)
    }
}
