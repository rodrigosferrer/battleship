package com.battleship.online

import com.battleship.engine.CellState
import com.battleship.engine.Coordinate
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.Special
import com.battleship.engine.SpecialShot
import com.battleship.nearby.FakeNetwork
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El resultado de una partida del torneo, decidido mirando la partida en línea de verdad (la sesión
 * que arma la app sobre un transporte falso): quién gana, qué queda pendiente y que el informe se
 * decide una sola vez aunque el final se vuelva a ver (girar, restaurar la pantalla, reabrir).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TournamentTrackerTest {

    private class MemoryStorage : OnlineMatchStore.Storage {
        val values = mutableMapOf<String, String>()
        override fun read(key: String): String? = values[key]
        override fun write(values: Map<String, String?>, sync: Boolean) {
            for ((key, value) in values) if (value == null) this.values.remove(key) else this.values[key] = value
        }
    }

    /** Una partida del torneo entre Ana (anfitriona) y Beto, con lo que guarda cada dispositivo. */
    private class Match(val test: TestScope, seed: Int, config: GameConfig = GameConfig.CLASSIC) {
        val network = FakeNetwork()
        val hostDevice = network.device("host")
        val guestDevice = network.device("guest")
        val host: NearbySession =
            onlineSession(hostDevice, Room(ROOM, Role.HOST, ANA, null, config), test.backgroundScope, "Ana", Random(seed)).first
        val guest: NearbySession =
            onlineSession(guestDevice, Room(ROOM, Role.GUEST, ANA, BETO, config), test.backgroundScope, "Beto", Random(seed + 1)).first
        val random = Random(seed + 2)
        val hostStorage = MemoryStorage()
        val guestStorage = MemoryStorage()
        val hostStore = TournamentMatchStore(hostStorage).apply { begin(TournamentLink(CUP, ROOM, ANA, BETO, "Beto")) }
        val guestStore = TournamentMatchStore(guestStorage).apply { begin(TournamentLink(CUP, ROOM, BETO, ANA, "Ana")) }
        val hostEnds = mutableListOf<TournamentEnd>()
        val guestEnds = mutableListOf<TournamentEnd>()

        fun storeOf(session: NearbySession) = if (session == host) hostStore else guestStore
        fun endsOf(session: NearbySession) = if (session == host) hostEnds else guestEnds
        fun both() = listOf(host, guest)

        /** Lo que hace la app cada vez que cambia el estado de la sesión. */
        fun settle() {
            test.runCurrent()
            for (session in both()) TournamentTracker(storeOf(session)).observe(session.state.value)?.let { endsOf(session) += it }
        }

        fun placeBoth() {
            if (guest.state.value.stage == Stage.Rules) guest.startPlacing()
            for (session in both()) {
                session.ready(FleetLayout.random(session.state.value.config!!, random).toFleet().getOrNull()!!)
                settle()
            }
        }

        fun fireOnce() {
            val shooter = both().first { session ->
                val battle = session.state.value.stage as? Stage.Battle ?: return@first false
                battle.pending == null && battle.state.currentPlayer == session.state.value.me
            }
            val state = (shooter.state.value.stage as Stage.Battle).state
            val me = shooter.state.value.me!!
            // Con tiros especiales, cada uno tira primero la bomba en el medio y después el sonar.
            val special = state.specialsLeft(me).let { if (Special.BOMB in it) Special.BOMB else it.firstOrNull() }
            if (special != null) {
                shooter.fireSpecial(SpecialShot(special, Coordinate(4, 4 + if (special == Special.SONAR) 3 else 0)))
            } else {
                val open = Coordinate.all.filter { state.targetBoard(me)[it].let { it == CellState.Water || it is CellState.Scanned } }
                shooter.fire(open.shuffled(random).take(state.shotsAllowed))
            }
            settle()
        }

        fun playToEnd() {
            var guard = 0
            while (both().any { it.state.value.stage is Stage.Battle }) {
                fireOnce()
                check(++guard < 500) { "la partida no termina" }
            }
        }
    }

    @Test
    fun aFinishedGameGivesBothReportsWithTheSameWinnerAndOwnShots() = runTest {
        val match = Match(this, seed = 60)
        match.settle()
        match.placeBoth()
        assertTrue(match.hostEnds.isEmpty() && match.guestEnds.isEmpty())
        match.playToEnd()

        val over = match.host.state.value.stage as Stage.Over
        val winner = if (over.state.winner == match.host.state.value.me) ANA else BETO
        for (session in match.both()) {
            val report = (match.endsOf(session).single() as TournamentEnd.Counted).report
            val stats = (session.state.value.stage as Stage.Over).state.stats().of(session.state.value.me!!)
            assertEquals(CUP, report.tournament)
            assertEquals(ROOM, report.room)
            assertEquals(winner, report.winner)
            assertEquals(stats.shots, report.shots)
            assertEquals(stats.hits, report.hits)
            assertEquals(listOf(report), match.storeOf(session).queue)
        }
        assertEquals(ANA to BETO, match.hostEnds.single().let { (it as TournamentEnd.Counted).report.run { myUid to rival } })
        assertEquals(BETO to ANA, match.guestEnds.single().let { (it as TournamentEnd.Counted).report.run { myUid to rival } })
    }

    @Test
    fun withSpecialShotsEachBombCellIsAShotAndTheSonarIsNone() = runTest {
        val match = Match(this, seed = 62, config = GameConfig(specialShots = true))
        match.settle()
        match.placeBoth()
        match.playToEnd()
        for (session in match.both()) {
            val me = session.state.value.me!!
            val state = (session.state.value.stage as Stage.Over).state
            val mine = state.history.filter { it.shooter == me }
            val bomb = mine.single { it.special?.kind == Special.BOMB }
            val sonar = mine.single { it.special?.kind == Special.SONAR }
            assertEquals(5, bomb.shots.size)
            assertTrue(sonar.shots.isEmpty())
            val report = (match.endsOf(session).single() as TournamentEnd.Counted).report
            assertEquals(mine.sumOf { it.shots.size }, report.shots)
            assertEquals(mine.sumOf { it.hits }, report.hits)
            val stats = state.stats().of(me)
            assertEquals(stats.shots, report.shots)
            assertEquals(stats.hits, report.hits)
        }
        // La precisión de la tabla sale de esos informes: aciertos sobre tiros, con los cinco de la bomba.
        val reports = match.both().associate { session ->
            (if (session == match.host) ANA else BETO) to (match.endsOf(session).single() as TournamentEnd.Counted).report
        }
        val winner = reports.getValue(ANA).winner
        val loser = if (winner == ANA) BETO else ANA
        val table = standings(
            listOf(ANA, BETO),
            listOf(MatchResult(winner, loser, reports.getValue(winner).shots, reports.getValue(winner).hits,
                reports.getValue(loser).shots, reports.getValue(loser).hits)),
        )
        for (row in table) {
            val report = reports.getValue(row.uid)
            assertEquals(report.hits.toDouble() / report.shots, row.accuracy!!, 0.0)
        }
    }

    @Test
    fun theReportIsDecidedOnceThroughRotationRestoredFinalScreenAndReopening() = runTest {
        val match = Match(this, seed = 61)
        match.settle()
        match.placeBoth()
        match.playToEnd()
        val report = (match.hostEnds.single() as TournamentEnd.Counted).report

        // Girar: la pantalla final se vuelve a componer y el estado se observa otra vez.
        repeat(3) { match.settle() }
        assertEquals(1, match.hostEnds.size)
        assertEquals(listOf(report), match.hostStore.queue)

        // El proceso murió en la pantalla final y se restaura: otro almacén sobre lo mismo guardado.
        val restored = TournamentMatchStore(match.hostStorage)
        assertEquals(true, restored.link?.reported)
        assertNull(TournamentTracker(restored).observe(match.host.state.value))
        assertEquals(listOf(report), restored.queue)

        // Salir de la pantalla final («Volver al torneo») no decide nada nuevo.
        assertNull(TournamentTracker(restored).leave(match.host.state.value))
        assertNull(restored.link)
        assertEquals(listOf(report), restored.queue)

        // El servidor contestó: sale de la cola, y al reabrir ya no hay nada que escribir.
        restored.written(report)
        val reopened = TournamentMatchStore(match.hostStorage)
        assertTrue(reopened.queue.isEmpty())
        assertNull(reopened.link)
        assertNull(TournamentTracker(reopened).observe(match.host.state.value))
        assertNull(TournamentTracker(reopened).lost(null))
        assertTrue(reopened.queue.isEmpty())
    }

    @Test
    fun aReportNotWrittenBeforeTheAppClosedIsStillQueuedWhenReopening() = runTest {
        val match = Match(this, seed = 62)
        match.settle()
        match.placeBoth()
        match.playToEnd()
        val report = (match.guestEnds.single() as TournamentEnd.Counted).report
        // La app se cerró sin que el servidor contestara.
        val reopened = TournamentMatchStore(match.guestStorage)
        assertEquals(listOf(report), reopened.queue)
        // Ya no se puede volver a la partida: no se decide otra cosa.
        assertNull(TournamentTracker(reopened).lost(null))
        assertEquals(listOf(report), reopened.queue)
    }

    @Test
    fun abandoningWithTheBattleStartedIsADefeatInBothReports() = runTest {
        val match = Match(this, seed = 63)
        match.settle()
        match.placeBoth()
        match.fireOnce()
        match.fireOnce()

        val left = TournamentTracker(match.guestStore).leave(match.guest.state.value) as TournamentEnd.Counted
        match.guest.leave()
        match.settle()
        assertEquals(Stage.RivalAbandoned, match.host.state.value.stage)
        val seen = match.hostEnds.single() as TournamentEnd.Counted

        assertEquals(ANA, left.report.winner)
        assertEquals(ANA, seen.report.winner)
        val guestStats = match.guestStore.queue.single()
        assertEquals(left.report, guestStats)
        assertTrue(left.report.shots + seen.report.shots >= 2)
        assertNull(match.guestStore.link)
        // El aviso de abandono se sigue viendo y no se decide de nuevo.
        match.settle()
        assertEquals(1, match.hostEnds.size)
        assertEquals(1, match.hostStore.queue.size)
    }

    @Test
    fun abandoningDuringPlacementLeavesItPending() = runTest {
        val match = Match(this, seed = 64)
        match.settle()
        match.guest.startPlacing()
        match.settle()

        assertTrue(TournamentTracker(match.guestStore).leave(match.guest.state.value) is TournamentEnd.Pending)
        match.guest.leave()
        match.settle()
        assertEquals(Stage.RivalAbandoned, match.host.state.value.stage)
        assertTrue(match.hostEnds.single() is TournamentEnd.Pending)
        for (store in listOf(match.hostStore, match.guestStore)) {
            assertTrue(store.queue.isEmpty())
            assertNull(store.link)
        }
    }

    @Test
    fun cancellingTheWaitLeavesItPending() {
        val store = TournamentMatchStore(MemoryStorage()).apply { begin(TournamentLink(CUP, ROOM, ANA, BETO, "Beto")) }
        assertEquals(TournamentEnd.Pending(TournamentLink(CUP, ROOM, ANA, BETO, "Beto")), TournamentTracker(store).leave(null))
        assertNull(store.link)
        assertTrue(store.queue.isEmpty())
    }

    @Test
    fun fiveMinutesWithoutConnectionEndWithoutWinnerAndPending() = runTest {
        val match = Match(this, seed = 65)
        match.settle()
        match.placeBoth()
        match.fireOnce()
        match.network.radioOn = false
        match.network.cut()
        match.settle()
        advanceTimeBy(ONLINE_RECONNECT_WINDOW_MS - 1_000)
        match.settle()
        assertTrue(match.hostEnds.isEmpty() && match.guestEnds.isEmpty())
        assertEquals(true, match.hostStore.link?.battle)

        advanceTimeBy(2_000)
        match.settle()
        for (session in match.both()) {
            assertTrue(session.state.value.stage is Stage.Ended)
            assertTrue(match.endsOf(session).single() is TournamentEnd.Pending)
            assertTrue(match.storeOf(session).queue.isEmpty())
            assertNull(match.storeOf(session).link)
        }
    }

    @Test
    fun theRoomDeletedWhileDisconnectedCountsOnlyIfTheRivalAbandonedTheBattle() = runTest {
        // Con la batalla empezada y sin conexión, el rival borra la sala antes del plazo: abandonó.
        val abandoned = Match(this, seed = 66)
        abandoned.settle()
        abandoned.placeBoth()
        abandoned.fireOnce()
        abandoned.network.radioOn = false
        abandoned.network.cut()
        abandoned.settle()
        val state = abandoned.host.state.value
        assertNull(TournamentTracker(abandoned.hostStore).observe(state, roomClosed = false))
        val won = TournamentTracker(abandoned.hostStore).observe(state, roomClosed = true, gaveUp = false) as TournamentEnd.Counted
        assertEquals(ANA, won.report.winner)
        // Del otro lado, la sala se borró porque pasó todo el plazo: nadie abandonó.
        val waited = TournamentTracker(abandoned.guestStore).observe(abandoned.guest.state.value, roomClosed = true, gaveUp = true)
        assertTrue(waited is TournamentEnd.Pending)

        // En la colocación, la sala borrada sin conexión deja la partida pendiente.
        val early = Match(this, seed = 67)
        early.settle()
        early.guest.startPlacing()
        early.settle()
        early.network.radioOn = false
        early.network.cut()
        early.settle()
        assertTrue(TournamentTracker(early.hostStore).observe(early.host.state.value, roomClosed = true) is TournamentEnd.Pending)
        assertTrue(early.hostStore.queue.isEmpty())
    }

    @Test
    fun discardingTheSavedMatchFromTheMenuLosesOnlyIfTheBattleHadStarted() = runTest {
        val match = Match(this, seed = 68)
        match.settle()
        match.placeBoth()
        // En la colocación (todavía sin batalla para lo guardado antes de colocar).
        val early = TournamentMatchStore(MemoryStorage()).apply { begin(TournamentLink(CUP, ROOM, BETO, ANA, "Ana")) }
        assertTrue(TournamentTracker(early).discard() is TournamentEnd.Pending)
        assertTrue(early.queue.isEmpty())

        match.fireOnce()
        // La app se cerró en la batalla; desde el menú se abandona la partida guardada.
        val saved = TournamentMatchStore(match.guestStorage)
        assertEquals(true, saved.link?.battle)
        val end = TournamentTracker(saved).discard() as TournamentEnd.Counted
        assertEquals(ANA, end.report.winner)
        assertNull(saved.link)
        assertNull(TournamentTracker(saved).discard())
        assertEquals(1, saved.queue.size)
    }

    @Test
    fun aMatchThatCanNoLongerBeResumedIsPendingUnlessTheRivalAlreadyConceded() = runTest {
        val match = Match(this, seed = 69)
        match.settle()
        match.placeBoth()
        match.fireOnce()

        // Volvió tarde y el rival no informó nada: pendiente.
        val late = TournamentMatchStore(match.hostStorage)
        assertTrue(TournamentTracker(late).lost(null) is TournamentEnd.Pending)
        assertTrue(late.queue.isEmpty())
        assertNull(late.link)

        // Volvió tarde y el rival ya informó que perdió (abandonó mientras tanto): se confirma.
        val conceded = TournamentMatchStore(match.guestStorage)
        val end = TournamentTracker(conceded).lost(MatchReport(BETO, 3, 1)) as TournamentEnd.Counted
        assertEquals(BETO, end.report.winner)
        // Un informe del rival que dice que ganó él no alcanza para darle la partida.
        val other = TournamentMatchStore(MemoryStorage()).apply {
            begin(TournamentLink(CUP, ROOM, BETO, ANA, "Ana"))
            progress(4, 2)
        }
        assertTrue(TournamentTracker(other).lost(MatchReport(ANA, 3, 1)) is TournamentEnd.Pending)
        assertFalse(other.queue.any { it.winner == ANA })
    }

    @Test
    fun damagedStorageIsIgnored() {
        val storage = MemoryStorage()
        storage.values["link"] = "{no es json"
        storage.values["queue"] = "[{\"x\":1}]"
        val store = TournamentMatchStore(storage)
        assertNull(store.link)
        assertTrue(store.queue.isEmpty())
    }

    private companion object {
        const val CUP = "KKKKKK"
        const val ROOM = "ABCDEF"
        const val ANA = "uid-ana"
        const val BETO = "uid-beto"
    }
}
