package com.battleship.online

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.battleship.engine.GameConfig
import com.battleship.game.Storage
import com.battleship.nearby.Role
import com.google.firebase.FirebaseApp
import com.google.firebase.database.DatabaseError
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Jugar las partidas de un torneo contra el emulador de Firebase, con las reglas de
 * database.rules.json: quién crea la sala y quién entra, una partida a la vez, y el informe del
 * resultado (una sola vez, al reabrir, y que no suma si el torneo se cerró).
 *
 * Ana organiza; Beto y Caro están anotados. El torneo ya empezó.
 */
@RunWith(AndroidJUnit4::class)
class TournamentPlayTest {
    private val ana = FirebaseEmulator.app("ana")
    private val beto = FirebaseEmulator.app("beto")
    private val caro = FirebaseEmulator.app("caro")
    private lateinit var anaUid: String
    private lateinit var betoUid: String
    private lateinit var caroUid: String
    private lateinit var code: String
    private val config = GameConfig(salvo = true)

    private class MemoryStorage : Storage {
        val values = mutableMapOf<String, String>()
        override fun readAll(): Map<String, String> = values.toMap()
        override fun write(values: Map<String, String?>, sync: Boolean) {
            for ((key, value) in values) if (value == null) this.values.remove(key) else this.values[key] = value
        }
    }

    private fun db(app: FirebaseApp) = FirebaseEmulator.database(app)
    private fun service(app: FirebaseApp) = TournamentService(db(app), FirebaseEmulator.auth(app))
    private fun rooms(app: FirebaseApp) = RoomService(db(app), FirebaseEmulator.auth(app))
    private suspend fun play(app: FirebaseApp, rival: String) = service(app).play(code, rival, rooms(app))
    private suspend fun ready(app: FirebaseApp, rival: String) = (play(app, rival) as PlayResult.Ready).room

    /** Las salas que existen, vistas como administrador. */
    private fun roomCodes(): Set<String> =
        FirebaseEmulator.ownerGet("rooms").let { if (it == "null") emptySet() else JSONObject(it).keys().asSequence().toSet() }

    private fun played(tournament: Tournament) = tournament.standings.associate { it.uid to it.played }

    /** Un dispositivo con la partida contra [rival] recién terminada con [winner]: informe en la cola. */
    private fun finished(room: Room, me: String, rival: String, winner: String, shots: Int = 40, hits: Int = 17, storage: MemoryStorage = MemoryStorage()) =
        TournamentMatchStore(storage).apply {
            begin(TournamentLink(code, room.code, me, rival, "Rival"))
            progress(shots, hits)
            checkNotNull(finish(winner))
        }

    @Before
    fun setUp(): Unit = runBlocking {
        FirebaseEmulator.clear()
        anaUid = FirebaseEmulator.signIn(ana, "ana", "Ana")
        betoUid = FirebaseEmulator.signIn(beto, "beto", "Beto")
        caroUid = FirebaseEmulator.signIn(caro, "caro", "Caro")
        code = service(ana).create("Copa", config, "Ana")
        service(beto).join(code, "Beto")
        service(caro).join(code, "Caro")
        assertTrue(service(ana).start(code))
    }

    @Test
    fun theOneWhoTapsPlayWaitsAndTheRivalEntersWithOneTapWithoutACode(): Unit = runBlocking {
        val hosted = ready(ana, betoUid)
        assertEquals(Role.HOST, hosted.role)
        // La sala tiene las reglas del torneo.
        assertEquals(config, hosted.config)

        // Beto, con el torneo abierto, ve que Ana lo está esperando.
        val seen = withTimeout(10_000) { service(beto).watch(code).first { it?.match(betoUid, anaUid)?.game != null } }!!
        assertEquals(TournamentGame(hosted.code, anaUid), seen.match(betoUid, anaUid)!!.game)
        assertEquals(mapOf(anaUid to betoUid), seen.playing)
        assertNull(seen.match(betoUid, caroUid)!!.game)

        // Entra con un toque: sin escribir ningún código.
        val joined = ready(beto, anaUid)
        assertEquals(hosted.code, joined.code)
        assertEquals(Role.GUEST, joined.role)
        assertEquals(betoUid, joined.guestUid)
        assertEquals(mapOf(anaUid to betoUid, betoUid to anaUid), service(caro).fetch(code)!!.playing)
        assertEquals(setOf(hosted.code), roomCodes())

        // Volver a tocar «Jugar» (la app se cerró en la espera) lleva a la misma sala.
        assertEquals(hosted.code, ready(ana, betoUid).code)
        assertEquals(setOf(hosted.code), roomCodes())
    }

    @Test
    fun bothTapPlayAtTheSameTimeAndEndInTheSameRoom(): Unit = runBlocking {
        repeat(6) { round ->
            val first = async { play(ana, betoUid) }
            val second = async { play(beto, anaUid) }
            val anaRoom = (first.await() as PlayResult.Ready).room
            val betoRoom = (second.await() as PlayResult.Ready).room

            assertEquals("ronda $round", anaRoom.code, betoRoom.code)
            assertEquals(setOf(Role.HOST, Role.GUEST), setOf(anaRoom.role, betoRoom.role))
            // Queda una sola sala: la que perdió la carrera se borró.
            assertEquals("ronda $round", setOf(anaRoom.code), roomCodes())
            val tournament = service(caro).fetch(code)!!
            assertEquals(anaRoom.code, tournament.match(anaUid, betoUid)!!.game!!.room)
            assertEquals(mapOf(anaUid to betoUid, betoUid to anaUid), tournament.playing)

            // Los dos salen (la partida vuelve a pendiente) para la ronda siguiente.
            service(ana).release(code, betoUid, anaRoom.code)
            service(beto).release(code, anaUid, betoRoom.code)
            rooms(ana).delete(anaRoom.code)
            FirebaseEmulator.awaitGone("rooms/${anaRoom.code}")
            val after = service(caro).fetch(code)!!
            assertTrue(after.games.isEmpty() && after.playing.isEmpty())
        }
    }

    @Test
    fun cancellingTheWaitLeavesTheMatchPending(): Unit = runBlocking {
        val hosted = ready(ana, betoUid)
        service(ana).release(code, betoUid, hosted.code)
        rooms(ana).delete(hosted.code)

        val after = service(beto).fetch(code)!!
        assertNull(after.match(betoUid, anaUid)!!.game)
        assertTrue(after.playing.isEmpty())
        assertEquals(MatchStatus.PENDING, after.match(betoUid, anaUid)!!.status)
        // Se puede jugar de nuevo: ahora la crea Beto.
        val again = ready(beto, anaUid)
        assertEquals(Role.HOST, again.role)
        assertNotEquals(hosted.code, again.code)
    }

    @Test
    fun aWaitAbandonedWithoutNoticeDoesNotBlockTheMatch(): Unit = runBlocking {
        // Ana esperaba y su sala desapareció sin que soltara la partida.
        val hosted = ready(ana, betoUid)
        rooms(ana).delete(hosted.code)
        FirebaseEmulator.awaitGone("rooms/${hosted.code}")

        val again = ready(beto, anaUid)
        assertEquals(Role.HOST, again.role)
        assertEquals(TournamentGame(again.code, betoUid), service(caro).fetch(code)!!.match(anaUid, betoUid)!!.game)
        // Y Ana entra a la de Beto.
        assertEquals(again.code, ready(ana, betoUid).code)
        assertEquals(setOf(again.code), roomCodes())
    }

    @Test
    fun aSecondMatchCannotStartWhilePlayingAnother(): Unit = runBlocking {
        val first = ready(ana, betoUid)
        ready(beto, anaUid)

        // Ana está jugando contra Beto: no empieza la de Caro.
        assertEquals(PlayResult.Busy, play(ana, caroUid))
        assertEquals(setOf(first.code), roomCodes())
        // Tampoco escribiendo directo en la base: las reglas lo rechazan.
        val (a, c) = Tournament.pair(anaUid, caroUid)
        val byHand = db(ana).tryUpdate(
            mapOf(
                "tournaments/$code/games/$a/$c" to mapOf("room" to "QQQQQQ", "host" to anaUid),
                "tournaments/$code/playing/$anaUid" to caroUid,
            ),
        )
        assertEquals(DatabaseError.PERMISSION_DENIED, byHand?.code)
        assertNull(service(caro).fetch(code)!!.match(anaUid, caroUid)!!.game)

        // Caro puede esperarla, pero Ana no entra hasta terminar la suya.
        val waiting = ready(caro, anaUid)
        assertEquals(PlayResult.Busy, play(ana, caroUid))
        assertEquals(mapOf(anaUid to betoUid, betoUid to anaUid, caroUid to anaUid), service(caro).fetch(code)!!.playing)

        // Termina la primera (se suelta) y entonces sí.
        service(ana).release(code, betoUid, first.code)
        val second = ready(ana, caroUid)
        assertEquals(waiting.code, second.code)
        assertEquals(Role.GUEST, second.role)
    }

    @Test
    fun onlyPendingMatchesOfATournamentBeingPlayed(): Unit = runBlocking {
        // Una partida con los dos informes ya no se juega de nuevo.
        assertTrue(service(ana).report(code, betoUid, MatchReport(anaUid, 40, 17)))
        assertTrue(service(beto).report(code, anaUid, MatchReport(anaUid, 38, 12)))
        assertEquals(PlayResult.NotPending, play(ana, betoUid))
        assertEquals(PlayResult.NotPending, play(beto, anaUid))
        // Ni contra uno mismo ni contra quien no está anotado.
        assertEquals(PlayResult.NotPending, play(ana, anaUid))
        assertEquals(PlayResult.NotPending, play(ana, "nadie"))
        assertTrue(roomCodes().isEmpty())

        // En un torneo cerrado no se juega nada.
        service(ana).close(code)
        assertEquals(PlayResult.NotPending, play(beto, caroUid))
        assertTrue(roomCodes().isEmpty())

        // Ni en uno que todavía no empezó.
        val other = service(ana).create("Otra", config, "Ana")
        service(beto).join(other, "Beto")
        assertEquals(PlayResult.NotPending, service(ana).play(other, betoUid, rooms(ana)))
        assertTrue(roomCodes().isEmpty())
    }

    @Test
    fun theReportIsWrittenOnceAndTheTableCountsTheMatchOnce(): Unit = runBlocking {
        val room = ready(ana, betoUid)
        ready(beto, anaUid)
        val anaStorage = MemoryStorage()
        val anaStore = finished(room, anaUid, betoUid, winner = anaUid, shots = 40, hits = 17, storage = anaStorage)
        val betoStore = finished(room, betoUid, anaUid, winner = anaUid, shots = 38, hits = 12)

        // Solo el informe de Ana: sin confirmar, todavía no suma.
        flushReports(service(ana), anaStore)
        assertTrue(anaStore.queue.isEmpty())
        val single = service(caro).fetch(code)!!
        assertEquals(MatchStatus.UNCONFIRMED, single.match(anaUid, betoUid)!!.status)
        assertEquals(mapOf(anaUid to 0, betoUid to 0, caroUid to 0), played(single))

        // Girar, volver a la pantalla final, reabrir: no hay nada más que escribir.
        repeat(3) { flushReports(service(ana), anaStore) }
        flushReports(service(ana), TournamentMatchStore(anaStorage))
        assertNull(TournamentTracker(TournamentMatchStore(anaStorage)).leave(null))

        flushReports(service(beto), betoStore)
        flushReports(service(beto), betoStore)
        val done = service(caro).fetch(code)!!
        assertEquals(MatchStatus.CONFIRMED, done.match(anaUid, betoUid)!!.status)
        assertEquals(mapOf(anaUid to 1, betoUid to 1, caroUid to 0), played(done))
        val first = done.standings.first { it.uid == anaUid }
        assertEquals(listOf(1, 1, 0, 40, 17), listOf(first.position, first.won, first.lost, first.shots, first.hits))
        val second = done.standings.first { it.uid == betoUid }
        assertEquals(listOf(0, 1, 38, 12), listOf(second.won, second.lost, second.shots, second.hits))
        assertEquals(MatchReport(anaUid, 40, 17), done.reports[anaUid]!![betoUid])
        assertEquals(MatchReport(anaUid, 38, 12), done.reports[betoUid]!![anaUid])
        // La partida terminó: ya no apunta a la sala ni figuran jugando.
        assertTrue(done.games.isEmpty() && done.playing.isEmpty())

        // El informe quedó en la cola aunque el servidor ya lo tenía (la app murió antes de
        // anotarlo como escrito): al reabrir no cambia nada y sale de la cola.
        val stale = finished(room, anaUid, betoUid, winner = anaUid, shots = 40, hits = 17)
        flushReports(service(ana), stale)
        assertTrue(stale.queue.isEmpty())
        assertEquals(done.reports, service(caro).fetch(code)!!.reports)
        assertEquals(played(done), played(service(caro).fetch(code)!!))
    }

    @Test
    fun aReportNotWrittenBeforeTheAppClosedIsWrittenWhenTheTournamentIsReopened(): Unit = runBlocking {
        val room = ready(ana, betoUid)
        ready(beto, anaUid)
        // Los dos terminaron la partida y la app se cerró sin escribir: queda lo guardado.
        val anaStorage = MemoryStorage()
        val betoStorage = MemoryStorage()
        finished(room, anaUid, betoUid, winner = betoUid, shots = 30, hits = 9, storage = anaStorage)
        finished(room, betoUid, anaUid, winner = betoUid, shots = 31, hits = 17, storage = betoStorage)
        assertTrue(service(caro).fetch(code)!!.reports.isEmpty())

        // Otro proceso: se abre el torneo y se pone al día.
        for ((app, storage) in listOf(ana to anaStorage, beto to betoStorage)) {
            val store = TournamentMatchStore(storage)
            TournamentGames.settle(service(app), rooms(app), store, OnlineMatchStore(MemoryStorage()), service(app).fetch(code)!!)
            assertTrue(store.queue.isEmpty())
            assertNull(store.link)
            // Abrirlo otra vez no escribe nada más.
            TournamentGames.settle(service(app), rooms(app), TournamentMatchStore(storage), OnlineMatchStore(MemoryStorage()), service(app).fetch(code)!!)
        }
        val done = service(caro).fetch(code)!!
        assertEquals(MatchStatus.CONFIRMED, done.match(anaUid, betoUid)!!.status)
        assertEquals(mapOf(anaUid to 1, betoUid to 1, caroUid to 0), played(done))
        assertEquals(betoUid, done.standings.first().uid)
        assertTrue(done.games.isEmpty() && done.playing.isEmpty())
    }

    @Test
    fun aMatchThatCanNoLongerBeResumedGoesBackToPendingWhenTheTournamentIsReopened(): Unit = runBlocking {
        val room = ready(ana, betoUid)
        ready(beto, anaUid)
        // Ana estaba en la batalla y ya no puede volver (pasó el plazo): no hay partida guardada.
        val anaStorage = MemoryStorage()
        TournamentMatchStore(anaStorage).apply {
            begin(TournamentLink(code, room.code, anaUid, betoUid, "Beto"))
            progress(12, 4)
        }
        val store = TournamentMatchStore(anaStorage)
        TournamentGames.settle(service(ana), rooms(ana), store, OnlineMatchStore(MemoryStorage()), service(ana).fetch(code)!!)
        assertNull(store.link)
        assertTrue(store.queue.isEmpty())
        val after = service(caro).fetch(code)!!
        assertNull(after.match(anaUid, betoUid)!!.game)
        assertFalse(anaUid in after.playing)
        assertEquals(MatchStatus.PENDING, after.match(anaUid, betoUid)!!.status)
        assertTrue(after.reports.isEmpty())
        // Y se puede volver a jugar.
        service(beto).tidy(service(beto).fetch(code)!!, rooms = rooms(beto))
        assertTrue(play(beto, anaUid) is PlayResult.Ready)
    }

    @Test
    fun abandoningInBattleIsADefeatConfirmedByTheRivalEvenIfTheyComeBackLate(): Unit = runBlocking {
        val room = ready(ana, betoUid)
        ready(beto, anaUid)
        // Beto abandona en la batalla: su informe dice que perdió.
        val betoStore = TournamentMatchStore(MemoryStorage()).apply {
            begin(TournamentLink(code, room.code, betoUid, anaUid, "Ana"))
            progress(10, 3)
        }
        val left = TournamentTracker(betoStore).discard() as TournamentEnd.Counted
        assertEquals(anaUid, left.report.winner)
        flushReports(service(beto), betoStore)
        rooms(beto).delete(room.code)

        // Ana tenía la app cerrada y vuelve cuando la sala ya no existe: al abrir el torneo se
        // confirma la victoria.
        val anaStorage = MemoryStorage()
        TournamentMatchStore(anaStorage).apply {
            begin(TournamentLink(code, room.code, anaUid, betoUid, "Beto"))
            progress(11, 5)
        }
        val store = TournamentMatchStore(anaStorage)
        TournamentGames.settle(service(ana), rooms(ana), store, OnlineMatchStore(MemoryStorage()), service(ana).fetch(code)!!)
        assertTrue(store.queue.isEmpty())
        val done = service(caro).fetch(code)!!
        assertEquals(MatchStatus.CONFIRMED, done.match(anaUid, betoUid)!!.status)
        val winner = done.standings.first { it.uid == anaUid }
        val loser = done.standings.first { it.uid == betoUid }
        assertEquals(listOf(1, 0, 11, 5), listOf(winner.won, winner.lost, winner.shots, winner.hits))
        assertEquals(listOf(0, 1, 10, 3), listOf(loser.won, loser.lost, loser.shots, loser.hits))
        assertTrue(done.games.isEmpty() && done.playing.isEmpty())
    }

    @Test
    fun theResultOfATournamentClosedMidMatchDoesNotCount(): Unit = runBlocking {
        // Una partida anterior, completa, sí cuenta.
        assertTrue(service(beto).report(code, caroUid, MatchReport(caroUid, 50, 17)))
        assertTrue(service(caro).report(code, betoUid, MatchReport(caroUid, 44, 17)))
        val room = ready(ana, betoUid)
        ready(beto, anaUid)
        val before = service(caro).fetch(code)!!

        // La organizadora cierra el torneo con la partida en juego; la partida termina igual.
        service(ana).close(code)
        val anaStore = finished(room, anaUid, betoUid, winner = anaUid)
        val betoStore = finished(room, betoUid, anaUid, winner = anaUid)
        assertFalse(service(ana).report(code, betoUid, MatchReport(anaUid, 40, 17)))
        flushReports(service(ana), anaStore)
        flushReports(service(beto), betoStore)
        // El servidor contestó que no: no queda en la cola para insistir.
        assertTrue(anaStore.queue.isEmpty() && betoStore.queue.isEmpty())

        val closed = service(caro).fetch(code)!!
        assertEquals(TournamentState.CLOSED, closed.state)
        assertEquals(before.reports, closed.reports)
        assertEquals(before.standings, closed.standings)
        assertEquals(MatchStatus.PENDING, closed.match(anaUid, betoUid)!!.status)
        assertEquals(mapOf(anaUid to 0, betoUid to 1, caroUid to 1), played(closed))
        // Lo que quedó de la partida se limpia igual.
        assertTrue(closed.games.isEmpty() && closed.playing.isEmpty())
    }

    @Test
    fun openingTheTournamentClearsWhatWasLeftOfOldWaits(): Unit = runBlocking {
        // Ana esperaba a Beto y la app murió: la sala y el puntero quedaron.
        val stale = ready(ana, betoUid)
        // Caro espera a Ana: eso no es de Ana y no se toca.
        val caroRoom = ready(caro, anaUid)

        TournamentGames.settle(service(ana), rooms(ana), TournamentMatchStore(MemoryStorage()), OnlineMatchStore(MemoryStorage()), service(ana).fetch(code)!!)
        FirebaseEmulator.awaitGone("rooms/${stale.code}")
        val after = service(beto).fetch(code)!!
        assertNull(after.match(anaUid, betoUid)!!.game)
        assertEquals(TournamentGame(caroRoom.code, caroUid), after.match(anaUid, caroUid)!!.game)
        assertEquals(mapOf(caroUid to anaUid), after.playing)
        assertEquals(setOf(caroRoom.code), roomCodes())
    }
}
