package com.battleship.web.emulator

import com.battleship.engine.GameConfig
import com.battleship.nearby.Link
import com.battleship.nearby.NearbySession
import com.battleship.nearby.Stage
import com.battleship.online.MatchReport
import com.battleship.online.MatchStatus
import com.battleship.online.OnlineMatchStore
import com.battleship.online.PlayResult
import com.battleship.online.Room
import com.battleship.online.RoomTransport
import com.battleship.online.Tournament
import com.battleship.online.TournamentEnd
import com.battleship.online.TournamentGames
import com.battleship.online.TournamentJoin
import com.battleship.online.TournamentLink
import com.battleship.online.TournamentMatchStore
import com.battleship.online.TournamentService
import com.battleship.online.TournamentState
import com.battleship.online.TournamentTracker
import com.battleship.online.flushReports
import com.battleship.online.onlineSession
import com.battleship.web.BrowserStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** Los torneos desde el navegador, con las reglas reales de la base. */
class BrowserTournamentTest {
    private val config = GameConfig(salvo = true)

    /**
     * Una persona en su navegador; [reload] es la página recargada: lo que queda es lo guardado.
     * [secondDevice] es la misma cuenta en otro [device], sin nada guardado.
     */
    private class Player(val name: String, val browser: Browser, val device: String = browser.sub) {
        val uid = checkNotNull(browser.backend.uid())
        val service = TournamentService(browser.backend)
        val store = TournamentMatchStore(BrowserStorage("test_tournament_$device"))
        val online = OnlineMatchStore(BrowserStorage("test_online_$device"))

        suspend fun reload() = Player(name, Browser.open(name, browser.sub), device)

        suspend fun secondDevice() = Player(name, Browser.open(name, browser.sub), "$device-2")

        suspend fun play(code: String, rival: Player) = service.play(code, rival.uid, browser.rooms, online)

        suspend fun ready(code: String, rival: Player) = assertIs<PlayResult.Ready>(play(code, rival)).room

        /** Lo que hace la pantalla del torneo al abrirlo. */
        suspend fun settle(code: String) =
            TournamentGames.settle(service, browser.rooms, store, online, assertNotNull(service.fetch(code)))

        suspend fun await(code: String, what: (Tournament) -> Boolean): Tournament =
            withTimeout(20_000) { assertNotNull(service.watch(code).first { it == null || what(it) }) }
    }

    private suspend fun player(name: String) = Player(name, Browser.open(name))

    private suspend fun league(ana: Player, vararg others: Player): String {
        val code = ana.service.create("Copa", config, ana.name)
        for (other in others) assertEquals(TournamentJoin.Joined(code), other.service.join(code, other.name))
        assertTrue(ana.service.start(code))
        return code
    }

    /** [me] juega en [room] contra [rival] y anota el resultado cuando termina. */
    private fun CoroutineScope.follow(me: Player, rival: Player, code: String, room: Room): NearbySession {
        me.store.begin(TournamentLink(code, room.code, me.uid, rival.uid, rival.name))
        val session = onlineSession(RoomTransport(me.browser.backend, room), room, this, me.name).first
        launch {
            // Hasta el primer final: después, el enlace guardado ya puede ser el de la partida siguiente.
            when (session.state.mapNotNull { TournamentTracker(me.store).observe(it) }.first()) {
                is TournamentEnd.Counted -> flushReports(me.service, me.store)
                is TournamentEnd.Pending -> me.service.release(code, rival.uid, room.code)
            }
        }
        return session
    }

    /** La partida entre los dos, con las flotas puestas. */
    private suspend fun CoroutineScope.battle(ana: Player, beto: Player, code: String): Match {
        val hostRoom = ana.ready(code, beto)
        val guestRoom = beto.ready(code, ana)
        val host = follow(ana, beto, code, hostRoom)
        val guest = follow(beto, ana, code, guestRoom)
        guest.await { it == Stage.Rules }
        guest.startPlacing()
        return Match(hostRoom, guestRoom, host, guest).also { it.placeFleets() }
    }

    /** [what] no cambia nada de la partida de [match]: la sala, a qué sala apunta y quiénes figuran jugándola. */
    private suspend fun unchanged(code: String, match: Match, ana: Player, beto: Player, seer: Player = beto, what: suspend () -> Unit) {
        val before = assertNotNull(seer.service.fetch(code))
        assertEquals(match.hostRoom.code, before.match(ana.uid, beto.uid)?.game?.room)
        assertEquals(mapOf(ana.uid to beto.uid, beto.uid to ana.uid), before.playing)
        what()
        val after = assertNotNull(seer.service.fetch(code))
        assertEquals(before.games, after.games)
        assertEquals(before.playing, after.playing)
        assertNotNull(seer.browser.rooms.fetch(match.hostRoom.code), "la sala sigue")
    }

    /** La partida de [match] sigue hasta el final y la tabla la suma una sola vez. */
    private suspend fun finishAndCountOnce(code: String, match: Match, ana: Player, beto: Player) {
        playToTheEnd(match.both)
        assertSameShots(match.both)
        val done = ana.await(code) { t -> t.matches.any { it.status == MatchStatus.CONFIRMED } && t.games.isEmpty() && t.playing.isEmpty() }
        assertEquals(mapOf(ana.uid to 1, beto.uid to 1), played(done).filterValues { it > 0 })
        assertEquals(1, done.standings.sumOf { it.won })
        match.both.forEach { it.leave() }
    }

    private fun played(tournament: Tournament) = tournament.standings.associate { it.uid to it.played }

    @Test
    fun signUpFromCreateToDelete() = emulatorTest {
        val ana = player("Ana")
        val beto = player("Beto")
        val caro = player("Caro")
        val dani = player("Dani")
        val code = ana.service.create("  Copa de verano ", config, "Ana")
        assertFalse(ana.service.start(code), "con uno solo no empieza")
        assertEquals(TournamentJoin.Joined(code), beto.service.join(code.lowercase(), "Beto"))
        assertEquals(TournamentJoin.Joined(code), caro.service.join("${code.take(3)} ${code.drop(3)}", "Caro"))
        assertEquals(TournamentJoin.Joined(code), dani.service.join(code, "Dani"))
        val seen = assertNotNull(dani.service.fetch(code))
        assertEquals("Copa de verano", seen.name)
        assertEquals(config, seen.config)
        assertEquals(listOf("Ana", "Beto", "Caro", "Dani"), seen.players.map { it.name })

        beto.service.leave(code)
        assertTrue(beto.service.mine().isEmpty())
        ana.service.kick(code, caro.uid)
        assertNull(caro.service.fetch(code))
        assertTrue(caro.service.mine().isEmpty())
        assertFalse(ana.service.start(code), "quedaron dos")
        assertEquals(TournamentJoin.Joined(code), caro.service.join(code, "Caro"))
        assertTrue(ana.service.start(code))
        assertEquals(3, assertNotNull(caro.service.fetch(code)).matches.size)

        ana.service.close(code)
        assertEquals(TournamentState.CLOSED, dani.service.mine().single().state)
        ana.service.delete(code)
        assertTrue(ana.service.mine().isEmpty())
        assertTrue(dani.service.mine().isEmpty())
    }

    @Test
    fun joiningTellsApartUnknownStartedAndFull() = emulatorTest {
        val ana = player("Ana")
        val eva = player("Eva")
        assertEquals(TournamentJoin.NotFound, eva.service.join("ABC", "Eva"))
        val code = ana.service.create("Copa", config, "Ana")
        repeat(Tournament.MAX_PLAYERS - 1) { player("P$it").let { p -> assertEquals(TournamentJoin.Joined(code), p.service.join(code, p.name)) } }
        assertEquals(TournamentJoin.Full, eva.service.join(code, "Eva"))
        assertTrue(ana.service.start(code))
        assertEquals(TournamentJoin.Started, eva.service.join(code, "Eva"))
        ana.service.delete(code)
        assertEquals(TournamentJoin.NotFound, eva.service.join(code, "Eva"))
    }

    @Test
    fun threePlayersPlayEveryMatchAndSeeTheSameFinalTable() = emulatorTest {
        val ana = player("Ana")
        val beto = player("Beto")
        val caro = player("Caro")
        val everyone = listOf(ana, beto, caro)
        val code = league(ana, beto, caro)
        for ((count, pair) in listOf(ana to beto, caro to ana, beto to caro).withIndex()) {
            val (one, other) = pair
            val match = battle(one, other, code)
            playToTheEnd(match.both)
            one.await(code) { t -> t.matches.count { it.status == MatchStatus.CONFIRMED } == count + 1 && t.playing.isEmpty() && t.games.isEmpty() }
            match.both.forEach { it.leave() }
            listOf(one, other).forEach { TournamentTracker(it.store).leave(null) }
        }
        ana.service.close(code)
        val tables = everyone.map { it.await(code) { t -> t.state == TournamentState.CLOSED }.standings }
        assertEquals(1, tables.toSet().size, "los tres ven la misma tabla")
        assertEquals(listOf(2, 2, 2), tables.first().map { it.played })
        assertEquals(3, tables.first().sumOf { it.won })
    }

    @Test
    fun bothTapPlayAtTheSameTimeAndEndInTheSameRoom() = emulatorTest {
        val ana = player("Ana")
        val beto = player("Beto")
        val code = league(ana, beto, player("Caro"))
        repeat(6) { round ->
            val first = async { ana.ready(code, beto) }
            val second = async { beto.ready(code, ana) }
            val one = first.await()
            val other = second.await()
            assertEquals(one.code, other.code, "ronda $round")
            assertEquals(2, setOf(one.role, other.role).size)
            ana.service.release(code, beto.uid, one.code)
            beto.service.release(code, ana.uid, one.code)
            ana.browser.rooms.delete(one.code)
            awaitGone("rooms/${one.code}")
        }
    }

    @Test
    fun aSecondMatchCannotStartWhilePlayingAnother() = emulatorTest {
        val ana = player("Ana")
        val beto = player("Beto")
        val caro = player("Caro")
        val code = league(ana, beto, caro)
        val room = ana.ready(code, beto)
        beto.ready(code, ana)
        assertEquals(PlayResult.Busy, ana.play(code, caro))
        val waiting = caro.ready(code, ana)
        assertEquals(PlayResult.Busy, ana.play(code, caro))
        ana.service.release(code, beto.uid, room.code)
        assertEquals(waiting.code, ana.ready(code, caro).code)
    }

    @Test
    fun reloadingOnTheEndScreenCountsTheMatchOnce() = emulatorTest {
        val ana = player("Ana")
        val beto = player("Beto")
        val code = league(ana, beto, player("Caro"))
        val match = battle(ana, beto, code)
        playToTheEnd(match.both)
        val done = ana.await(code) { t -> t.matches.any { it.status == MatchStatus.CONFIRMED } && t.games.isEmpty() && t.playing.isEmpty() }
        assertEquals(listOf(1, 1, 0), done.standings.map { it.played })

        repeat(2) {
            val reloaded = ana.reload()
            reloaded.settle(code)
            assertTrue(reloaded.store.queue.isEmpty())
            val after = assertNotNull(reloaded.service.fetch(code))
            assertEquals(done.reports, after.reports)
            assertEquals(done.standings, after.standings)
            assertEquals(PlayResult.NotPending, reloaded.play(code, beto))
        }
        match.both.forEach { it.leave() }
    }

    /** También si la pestaña que se vuelve dueña ya estaba abierta cuando la otra guardó el informe. */
    @Test
    fun aReportNotWrittenBeforeClosingIsWrittenWhenTheTournamentIsReopened() = emulatorTest {
        val ana = player("Ana")
        val beto = player("Beto")
        val code = league(ana, beto, player("Caro"))
        val room = ana.ready(code, beto)
        beto.ready(code, ana)
        val otherTab = ana.reload()
        ana.store.begin(TournamentLink(code, room.code, ana.uid, beto.uid, beto.name))
        ana.store.progress(30, 9)
        assertNotNull(ana.store.finish(beto.uid))
        assertTrue(beto.service.report(code, ana.uid, MatchReport(beto.uid, 31, 17)))

        assertTrue(otherTab.store.queue.isEmpty())
        otherTab.store.reload()
        otherTab.settle(code)
        val done = assertNotNull(otherTab.service.fetch(code))
        assertEquals(MatchReport(beto.uid, 30, 9), done.reports[ana.uid]?.get(beto.uid))
        assertEquals(mapOf(ana.uid to 1, beto.uid to 1), played(done).filterValues { it > 0 })
        assertTrue(ana.reload().store.queue.isEmpty())
    }

    @Test
    fun abandoningInBattleIsADefeatAndWhilePlacingLeavesTheMatchPending() = emulatorTest {
        val ana = player("Ana")
        val beto = player("Beto")
        val code = league(ana, beto, player("Caro"))
        for (inBattle in listOf(false, true)) {
            // Ana usa lo mismo que la pantalla: la partida abierta de la página.
            val rival = assertNotNull(ana.service.fetch(code)?.player(beto.uid))
            TournamentGames.open(ana.browser.backend, ana.service, ana.store, ana.online, code, rival, ana.ready(code, beto), "Ana")
            val host = assertNotNull(TournamentGames.playing).game
            val guestRoom = beto.ready(code, ana)
            val guest = follow(beto, ana, code, guestRoom)
            guest.await { it == Stage.Rules }
            guest.startPlacing()
            host.session.await { it is Stage.Placing }
            if (inBattle) {
                val match = Match(host.room, guestRoom, host.session, guest)
                match.placeFleets()
                playTurns(match.both, 2)
            }

            TournamentGames.leave()
            guest.await { it == Stage.RivalAbandoned }
            val after = beto.await(code) { t ->
                t.games.isEmpty() && t.playing.isEmpty() && (!inBattle || t.matches.any { it.status == MatchStatus.CONFIRMED })
            }
            val match = assertNotNull(after.match(ana.uid, beto.uid))
            if (inBattle) assertEquals(beto.uid, match.winner?.uid) else assertEquals(MatchStatus.PENDING, match.status)
            guest.leave()
            TournamentTracker(beto.store).leave(null)
        }
    }

    @Test
    fun aSecondDeviceOpeningTheTournamentDoesNotTouchTheBattle() = emulatorTest {
        val ana = player("Ana")
        val beto = player("Beto")
        val code = league(ana, beto, player("Caro"))
        val match = battle(ana, beto, code)
        playTurns(match.both, 2)
        // La cuenta que creó la sala y la que entró.
        for (one in listOf(ana, beto)) unchanged(code, match, ana, beto) { one.secondDevice().settle(code) }
        finishAndCountOnce(code, match, ana, beto)
    }

    @Test
    fun aSecondDeviceDoesNotTouchTheBattleWhileTheFirstIsInTheBackground() = emulatorTest {
        for (hostIsAway in listOf(true, false)) {
            val ana = player("Ana")
            val beto = player("Beto")
            val code = league(ana, beto, player("Caro"))
            val match = battle(ana, beto, code)
            playTurns(match.both, 2)
            val (away, waiting) = if (hostIsAway) ana to beto else beto to ana
            val presence = "rooms/${match.hostRoom.code}/presence"
            away.browser.backend.database.goOffline()
            awaitGone("$presence/${away.uid}")
            awaitThere("$presence/${waiting.uid}")
            unchanged(code, match, ana, beto, seer = waiting) {
                val second = away.secondDevice()
                second.settle(code)
                assertEquals(PlayResult.AlreadyIn, second.play(code, waiting))
            }
            away.browser.backend.database.goOnline()
            match.both.forEach { it.awaitLink(Link.CONNECTED) }
            finishAndCountOnce(code, match, ana, beto)
        }
    }

    @Test
    fun playOnASecondDeviceSaysTheAccountIsAlreadyInTheMatch() = emulatorTest {
        val ana = player("Ana")
        val beto = player("Beto")
        val caro = player("Caro")
        val code = league(ana, beto, caro)
        val match = battle(ana, beto, code)
        playTurns(match.both, 2)
        for ((one, rival) in listOf(ana to beto, beto to ana)) {
            unchanged(code, match, ana, beto) {
                val second = one.secondDevice()
                assertEquals(PlayResult.AlreadyIn, second.play(code, rival))
                assertEquals(PlayResult.Busy, second.play(code, caro))
                // El primero, con la página recargada, sí vuelve a su sala.
                assertEquals(match.hostRoom.code, one.reload().ready(code, rival).code)
            }
        }
        finishAndCountOnce(code, match, ana, beto)
    }

    @Test
    fun aMatchNobodyIsInIsClearedFromASecondDevice() = emulatorTest {
        // Al abrir el torneo, o al tocar «Jugar» con el torneo ya abierto: contra el mismo rival o contra otro.
        for (way in listOf("abrir", "mismo rival", "otro rival")) {
            for (hostIsLost in listOf(true, false)) {
                val ana = player("Ana")
                val beto = player("Beto")
                val caro = player("Caro")
                val code = league(ana, beto, caro)
                val match = battle(ana, beto, code)
                val old = "rooms/${match.hostRoom.code}"
                for (one in listOf(ana, beto)) one.browser.backend.database.goOffline()
                awaitGone("$old/presence")
                awaitThere(old)
                val (lost, rival) = if (hostIsLost) ana to beto else beto to ana
                val second = lost.secondDevice()
                if (way == "abrir") {
                    second.settle(code)
                    assertNull(assertNotNull(second.service.fetch(code)).playing[lost.uid], "$way, $hostIsLost")
                }
                if (way == "otro rival") {
                    second.ready(code, caro)
                } else {
                    val room = second.ready(code, rival)
                    assertTrue(room.code != match.hostRoom.code, "$way, $hostIsLost")
                    assertEquals(room.code, rival.reload().ready(code, lost).code)
                }
                awaitGone(old)
            }
        }
    }

    @Test
    fun presenceGoesAwayWhenThePageLosesTheServer() = emulatorTest {
        val ana = player("Ana")
        val beto = player("Beto")
        val code = league(ana, beto, player("Caro"))
        ana.service.present(code).use {
            beto.service.present(code)
            ana.await(code) { it.online == setOf(ana.uid, beto.uid) }
            // Como al cerrar la página: se corta la conexión, sin avisar antes.
            beto.browser.backend.database.goOffline()
            ana.await(code) { it.online == setOf(ana.uid) }
            beto.browser.backend.database.goOnline()
            ana.await(code) { it.online == setOf(ana.uid, beto.uid) }
        }
    }
}
