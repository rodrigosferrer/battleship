package com.battleship.online

import com.battleship.engine.Coordinate
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.TurnTimer
import com.battleship.game.MemoryStorage
import com.battleship.nearby.Link
import com.battleship.nearby.NearbySession
import com.battleship.nearby.Stage
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** Las salas, su transporte y los torneos sobre una base en memoria, sin el SDK de ninguna plataforma. */
@OptIn(ExperimentalCoroutinesApi::class)
class OnlineServicesTest {
    private val config = GameConfig(salvo = true, turnTimer = TurnTimer.SECONDS_60)

    private fun TestScope.server() = FakeOnlineServer(backgroundScope) { 1_000_000 + currentTime }

    private fun battle(session: NearbySession) = session.state.value.stage as Stage.Battle

    @Test
    fun aRoomIsCreatedJoinedPlayedReconnectedAndDeleted() = runTest {
        val server = server()
        val ana = server.player("ana")
        val beto = server.player("beto")
        val created = RoomService(ana.backend, { "ABCDEF" }).create(config)
        val joined = assertIs<JoinResult.Joined>(RoomService(beto.backend).join("abcdef")).room
        assertEquals(config, joined.config)
        assertEquals(JoinResult.Full, RoomService(server.player("caro").backend).join("ABCDEF"))

        val host = onlineSession(RoomTransport(ana.backend, created), created, backgroundScope, "Ana", Random(1)).first
        val guest = onlineSession(RoomTransport(beto.backend, joined), joined, backgroundScope, "Beto", Random(2)).first
        val both = listOf(host, guest)
        runCurrent()
        assertEquals(listOf(Link.CONNECTED, Link.CONNECTED), both.map { it.state.value.link })
        assertEquals("Beto", host.state.value.rivalName)

        guest.startPlacing()
        for (session in both) session.ready(FleetLayout.random(config, Random(3)).toFleet().getOrNull()!!)
        runCurrent()
        fun shoot(from: Int) {
            val shooter = both.single { battle(it).state.currentPlayer == it.state.value.me }
            shooter.fire(List(battle(shooter).state.shotsAllowed) { Coordinate(from + it / 10, it % 10) })
            runCurrent()
        }
        shoot(0)
        assertEquals(1, battle(host).state.history.size)
        assertEquals(battle(host).state.history, battle(guest).state.history)

        beto.goOffline()
        runCurrent()
        assertEquals(Link.RECONNECTING, host.state.value.link)
        beto.goOnline()
        runCurrent()
        assertEquals(listOf(Link.CONNECTED, Link.CONNECTED), both.map { it.state.value.link })
        shoot(0)
        assertEquals(2, battle(guest).state.history.size)
        assertEquals(battle(host).state.history, battle(guest).state.history)
        assertFalse(server.exists("rooms/ABCDEF/messages"), "cada mensaje se borra al entregarlo")

        host.leave()
        advanceTimeBy(OnlineTiming.farewellMs + 1)
        assertFalse(server.exists("rooms/ABCDEF"))
        assertFalse(server.exists("codes/ABCDEF"))
    }

    /**
     * Los dos pierden la conexión a la vez y vuelven con la demora de una red: cada uno saluda de nuevo
     * al ver el saludo del otro. El enlace tiene que quedar quieto y el reloj del turno seguir corriendo.
     */
    @Test
    fun afterBothDropTheLinkSettlesAndTheTurnClockGoesOn() = runTest {
        for (gapMs in listOf(0L, 50L, 100L, 150L, 250L, 1_000L)) for (hostFirst in listOf(true, false)) {
            val server = server()
            val ana = server.player("ana")
            val beto = server.player("beto")
            val created = RoomService(ana.backend, { "ABCDEF" }).create(config)
            val joined = assertIs<JoinResult.Joined>(RoomService(beto.backend).join("ABCDEF")).room
            server.latencyMs = 100
            val host = onlineSession(RoomTransport(ana.backend, created), created, backgroundScope, "Ana", Random(1)).first
            val guest = onlineSession(RoomTransport(beto.backend, joined), joined, backgroundScope, "Beto", Random(2)).first
            val both = listOf(host, guest)
            advanceTimeBy(2_000)
            guest.startPlacing()
            for (session in both) session.ready(FleetLayout.random(config, Random(3)).toFleet().getOrNull()!!)
            advanceTimeBy(2_000)

            val (first, second) = if (hostFirst) ana to beto else beto to ana
            first.goOffline()
            advanceTimeBy(5_000)
            second.goOffline()
            advanceTimeBy(5_000)
            first.goOnline()
            advanceTimeBy(gapMs)
            second.goOnline()
            advanceTimeBy(70_000)
            val case = "$gapMs ms, vuelve primero ${if (hostFirst) "el anfitrión" else "el invitado"}"
            assertEquals(listOf(Link.CONNECTED, Link.CONNECTED), both.map { it.state.value.link }, case)
            assertEquals(listOf(1, 1), both.map { battle(it).state.history.size }, "$case: tiro automático")
            assertEquals(battle(host).state.history, battle(guest).state.history, case)
            host.leave()
            advanceTimeBy(2_000)
        }
    }

    /** La app se cierra mientras espera: no queda partida guardada, y la persona escribe el código de su sala. */
    @Test
    fun theHostComesBackToTheRoomWithItsCodeBeforeOrAfterTheRivalEnters() = runTest {
        for (rivalEntered in listOf(false, true)) {
            val server = server()
            val storage = MemoryStorage()
            val before = server.player("ana", "antes")
            val created = RoomService(before.backend, { "ABCDEF" }).create(config)
            OnlineMatchStore(storage).entering(created.code)
            onlineSession(RoomTransport(before.backend, created), created, backgroundScope, "Ana", Random(1))
            runCurrent()
            before.goOffline()

            val beto = server.player("beto")
            suspend fun rival(): NearbySession {
                val room = assertIs<JoinResult.Joined>(RoomService(beto.backend).join("ABCDEF", OnlineMatchStore(MemoryStorage()))).room
                return onlineSession(RoomTransport(beto.backend, room), room, backgroundScope, "Beto", Random(2)).first.also { runCurrent() }
            }
            val early = if (rivalEntered) rival() else null

            val ana = server.player("ana", "después")
            val room = assertIs<JoinResult.Joined>(RoomService(ana.backend).join("abcdef", OnlineMatchStore(storage))).room
            val host = onlineSession(RoomTransport(ana.backend, room), room, backgroundScope, "Ana", Random(3)).first
            runCurrent()
            val guest = early ?: rival()
            assertEquals(listOf(Link.CONNECTED, Link.CONNECTED), listOf(host, guest).map { it.state.value.link })
            guest.startPlacing()
            for (session in listOf(host, guest)) session.ready(FleetLayout.random(config, Random(4)).toFleet().getOrNull()!!)
            runCurrent()
            val shooter = listOf(host, guest).single { battle(it).state.currentPlayer == it.state.value.me }
            shooter.fire(List(battle(shooter).state.shotsAllowed) { Coordinate(0, it) })
            runCurrent()
            assertEquals(1, battle(host).state.history.size)
            assertEquals(battle(host).state.history, battle(guest).state.history)
        }
    }

    @Test
    fun anotherDeviceOfTheSameAccountStaysOutOfTheRoomAlsoInTheBackground() = runTest {
        val server = server()
        val phone = server.player("ana", "teléfono")
        val beto = server.player("beto")
        val created = RoomService(phone.backend, { "ABCDEF" }).create(config)
        val host = onlineSession(RoomTransport(phone.backend, created), created, backgroundScope, "Ana", Random(1)).first
        runCurrent()
        val web = RoomService(server.player("ana", "navegador").backend)
        val webStore = OnlineMatchStore(MemoryStorage())
        suspend fun webStaysOut() = assertEquals(JoinResult.AlreadyIn, web.join("ABCDEF", webStore))
        webStaysOut()

        // Con el amigo adentro y el teléfono en segundo plano, todavía sin partida.
        phone.goOffline()
        val joined = assertIs<JoinResult.Joined>(RoomService(beto.backend).join("ABCDEF")).room
        val guest = onlineSession(RoomTransport(beto.backend, joined), joined, backgroundScope, "Beto", Random(2)).first
        runCurrent()
        webStaysOut()
        phone.goOnline()
        runCurrent()
        assertEquals(Link.CONNECTED, host.state.value.link)

        // Con la partida empezada, al frente y en segundo plano.
        webStaysOut()
        phone.goOffline()
        runCurrent()
        webStaysOut()
        phone.goOnline()
        runCurrent()
        assertEquals(listOf(Link.CONNECTED, Link.CONNECTED), listOf(host, guest).map { it.state.value.link })
        assertNull(webStore.lastRoom)
    }

    @Test
    fun aTakenCodeIsSkippedAndAMissingOrOldRoomIsNotFound() = runTest {
        val server = server()
        val ana = server.player("ana").backend
        server.deny = { "codes/AAAAAA" in it }
        val codes = ArrayDeque(listOf("AAAAAA", "BBBBBB"))
        assertEquals("BBBBBB", RoomService(ana, { codes.removeFirst() }).create(config).code)

        val beto = server.player("beto").backend
        assertEquals(JoinResult.NotFound, RoomService(beto).join("CCCCCC"))
        advanceTimeBy(RoomService.MAX_AGE_MS + 1)
        assertEquals(JoinResult.NotFound, RoomService(beto).join("BBBBBB"))
    }

    @Test
    fun aTournamentIsSignedUpPlayedReportedAndClosed() = runTest {
        val server = server()
        val uids = listOf("ana", "beto", "caro")
        val backends = uids.map { server.player(it).backend }
        val (ana, beto, caro) = backends.map { TournamentService(it, { "TTTTTT" }) }
        val code = ana.create(" Liga ", config, "Ana")
        assertFalse(ana.start(code), "con menos de tres no empieza")
        assertEquals(TournamentJoin.Joined(code), beto.join(code, "Beto"))
        assertEquals(TournamentJoin.Joined(code), caro.join(code, "Caro"))
        var seen: Tournament? = null
        backgroundScope.launch { ana.watch(code).collect { seen = it } }
        val presence = beto.present(code)
        runCurrent()
        assertEquals(setOf("beto"), seen!!.online)
        presence.close()
        assertTrue(ana.start(code))
        runCurrent()
        assertEquals("Liga", seen!!.name)
        assertEquals(config, seen!!.config)
        assertEquals(uids, seen!!.players.map { it.uid })
        assertEquals(emptySet(), seen!!.online)

        val room = assertIs<PlayResult.Ready>(ana.play(code, "beto", RoomService(backends[0]))).room
        val same = assertIs<PlayResult.Ready>(beto.play(code, "ana", RoomService(backends[1]))).room
        assertEquals(room.code, same.code)
        assertEquals(PlayResult.Busy, ana.play(code, "caro", RoomService(backends[0])))
        assertTrue(ana.report(code, "beto", MatchReport("ana", 40, 17)))
        assertTrue(beto.report(code, "ana", MatchReport("ana", 38, 9)))
        ana.release(code, "beto", room.code)
        beto.release(code, "ana", room.code)
        ana.close(code)

        val closed = caro.fetch(code)!!
        assertEquals(TournamentState.CLOSED, closed.state)
        assertEquals(MatchResult("ana", "beto", 40, 17, 38, 9), closed.match("ana", "beto")!!.result)
        assertEquals(emptyMap(), closed.games)
        assertEquals(emptyMap(), closed.playing)
        assertEquals(listOf(code), caro.mine().map { it.code })
        ana.delete(code)
        runCurrent()
        assertNull(seen)
    }
}
