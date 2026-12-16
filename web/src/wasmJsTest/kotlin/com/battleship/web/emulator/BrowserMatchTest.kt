package com.battleship.web.emulator

import com.battleship.engine.BoardSize
import com.battleship.engine.GameConfig
import com.battleship.engine.TurnTimer
import com.battleship.nearby.EndReason
import com.battleship.nearby.EndpointInfo
import com.battleship.nearby.Link
import com.battleship.nearby.NearbySession
import com.battleship.nearby.PROTOCOL_VERSION
import com.battleship.nearby.SnapshotCodec
import com.battleship.nearby.Stage
import com.battleship.online.DataNode
import com.battleship.online.JoinResult
import com.battleship.online.ONLINE_RECONNECT_WINDOW_MS
import com.battleship.online.OnlineBackend
import com.battleship.online.OnlineDatabase
import com.battleship.online.OnlineTiming
import com.battleship.online.RoomTransport
import com.battleship.online.onlineSession
import com.battleship.online.playInRoom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay

/** Partidas entre dos navegadores por salas de Firebase, con las reglas reales de la base. */
class BrowserMatchTest {
    @Test
    fun aFullClassicGameWithRematchAndAbandon() = emulatorTest {
        val match = startMatch(Browser.open("ana"), Browser.open("beto"), GameConfig(salvo = true))
        playToTheEnd(match.both)
        assertSameShots(match.both)
        match.both.forEach { session -> session.await { it is Stage.Over && it.rivalBoard != null } }

        match.guest.requestRematch()
        match.host.await { it is Stage.Over && it.rivalWantsRematch }
        match.host.requestRematch()
        match.placeFleets()
        playTurns(match.both, 2)
        assertSameShots(match.both)

        match.host.leave()
        match.guest.await { it == Stage.RivalAbandoned }
        awaitGone("rooms/${match.hostRoom.code}")
        awaitGone("codes/${match.hostRoom.code}")
        match.guest.leave()
    }

    @Test
    fun aFullSmallGameWithSpecialShots() = fullGame(GameConfig(salvo = true, specialShots = true, boardSize = BoardSize.SMALL))

    @Test
    fun aFullLargeGameWithSpecialShotsAndTimer() =
        fullGame(GameConfig(salvo = true, specialShots = true, boardSize = BoardSize.LARGE, turnTimer = TurnTimer.SECONDS_30))

    private fun fullGame(config: GameConfig) = emulatorTest {
        val match = startMatch(Browser.open("ana"), Browser.open("beto"), config)
        playToTheEnd(match.both)
        assertSameShots(match.both)
        assertEquals(4, match.host.history.count { it.special != null }, "dos tiros especiales por jugador")
        match.both.forEach { it.leave() }
    }

    @Test
    fun theTimerFiresForWhoDoesNotPlay() = emulatorTest {
        val match = startMatch(Browser.open("ana"), Browser.open("beto"), GameConfig(turnTimer = TurnTimer.SECONDS_30))
        match.both.forEach { session ->
            session.await(45_000) { it is Stage.Battle && it.pending == null && it.state.history.size == 1 }
        }
        assertSameShots(match.both)
        match.both.forEach { it.leave() }
    }

    @Test
    fun aBrowserThatLosesTheServerComesBackWithoutLostOrRepeatedShots() = emulatorTest {
        val ana = Browser.open("ana")
        val beto = Browser.open("beto")
        val match = startMatch(ana, beto, GameConfig(salvo = true))
        playTurns(match.both, 2)

        // Dispara y pierde el servidor enseguida, con la salva en el aire.
        val shooter = fireOnce(match.both)
        val database = (if (shooter === match.host) ana else beto).backend.database
        database.goOffline()
        match.both.forEach { it.awaitLink(Link.RECONNECTING) }
        delay(15_000)
        match.both.forEach { assertIs<Stage.Battle>(it.state.value.stage) }
        database.goOnline()
        match.both.forEach { it.awaitLink(Link.CONNECTED) }
        awaitTurns(match.both, 3)
        assertEquals(3, match.host.history.size)

        playTurns(match.both, 3)
        assertEquals(6, match.host.history.size)
        assertSameShots(match.both)
        match.both.forEach { it.leave() }
    }

    @Test
    fun aReloadedPageResumesFromWhatItSaved() = emulatorTest {
        val ana = Browser.open("ana")
        val beto = Browser.open("beto")
        val page = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val match = startMatch(ana, beto, GameConfig(salvo = true), hostScope = page)
        var saved: String? = null
        match.host.onCheckpoint = { snapshot -> saved = snapshot?.let(SnapshotCodec::encode) }
        playTurns(match.both, 3)
        val turn = assertIs<Stage.Battle>(match.guest.state.value.stage).state.currentPlayer

        page.cancel()
        ana.backend.database.goOffline()
        match.guest.awaitLink(Link.RECONNECTING)

        val reloaded = Browser.open("ana-reloaded", sub = ana.sub)
        val room = assertNotNull(reloaded.rooms.fetch(match.hostRoom.code))
        val snapshot = assertNotNull(SnapshotCodec.decode(assertNotNull(saved)))
        val transport = RoomTransport(reloaded.backend, room, resumedInfo = EndpointInfo(snapshot.myName, snapshot.token), downForMs = 5_000)
        val resumed = NearbySession.resume(transport, this, snapshot, ONLINE_RECONNECT_WINDOW_MS - 5_000, timing = OnlineTiming)
        val both = listOf(resumed, match.guest)
        both.forEach { it.awaitLink(Link.CONNECTED) }
        assertEquals(turn, assertIs<Stage.Battle>(resumed.state.value.stage).state.currentPlayer)

        playTurns(both, 3)
        assertEquals(6, resumed.history.size)
        assertSameShots(both)
        both.forEach { it.leave() }
    }

    /** Con una espera corta: lo que se prueba es qué pasa cuando vence, no los 5 minutos. */
    @Test
    fun bothSidesEndWithoutAWinnerWhenTheWaitExpires() = emulatorTest {
        val ana = Browser.open("ana")
        val beto = Browser.open("beto")
        val timing = OnlineTiming.copy(reconnectWindowMs = 4_000)
        val hostRoom = ana.rooms.create(GameConfig())
        val guestRoom = assertIs<JoinResult.Joined>(beto.rooms.join(hostRoom.code)).room
        val host = onlineSession(RoomTransport(ana.backend, hostRoom), hostRoom, this, "Ana", timing = timing).first
        val guest = onlineSession(RoomTransport(beto.backend, guestRoom), guestRoom, this, "Beto", timing = timing).first
        guest.await { it == Stage.Rules }
        guest.startPlacing()
        Match(hostRoom, guestRoom, host, guest).placeFleets()

        beto.backend.database.goOffline()
        listOf(host, guest).forEach { session ->
            assertEquals(EndReason.CONNECTION_LOST, assertIs<Stage.Ended>(session.await { it is Stage.Ended }).reason)
        }
        beto.backend.database.goOnline()
        host.leave()
        guest.leave()
    }

    @Test
    fun bothSidesNoticeAnotherProtocolVersion() = emulatorTest {
        val ana = Browser.open("ana")
        val beto = Browser.open("beto")
        val hostRoom = ana.rooms.create(GameConfig())
        val guestRoom = assertIs<JoinResult.Joined>(beto.rooms.join(hostRoom.code)).room
        val host = onlineSession(RoomTransport(ana.backend, hostRoom), hostRoom, this, "Ana").first
        val guest = NearbySession(
            RoomTransport(beto.backend, guestRoom), this, "Beto", timing = OnlineTiming, protocolVersion = PROTOCOL_VERSION + 1,
        )
        guest.playInRoom(guestRoom, this)
        listOf(host, guest).forEach { session ->
            assertEquals(EndReason.VERSION_MISMATCH, assertIs<Stage.Ended>(session.await { it is Stage.Ended }).reason)
        }
        host.leave()
        guest.leave()
    }

    @Test
    fun theRivalFleetNeverArrivesBeforeTheEnd() = emulatorTest {
        val beto = Browser.open("beto")
        val received = mutableListOf<String>()
        val recorded = object : OnlineDatabase by beto.backend.database {
            override fun watchChildren(path: String, onAdded: (DataNode) -> Unit): AutoCloseable =
                beto.backend.database.watchChildren(path) { node ->
                    received += checkNotNull(node.child("text").string)
                    onAdded(node)
                }
        }
        val backend = OnlineBackend(recorded, beto.backend.uid, beto.backend.clock)
        val match = startMatch(Browser.open("ana"), beto, GameConfig(salvo = true), guestBackend = backend)
        playToTheEnd(match.both)
        match.guest.await { it is Stage.Over && it.rivalBoard != null }

        // La única lista de barcos es la del final, y llega después del último resultado.
        val fleets = received.filter { "\"fleet\"" in it }
        assertEquals(1, fleets.size)
        assertTrue("\"game_over\"" in fleets.single())
        val lastShot = received.indexOfLast { "\"result\"" in it || "\"salvo\"" in it }
        assertTrue(received.indexOf(fleets.single()) > lastShot)
        match.both.forEach { it.leave() }
    }
}
