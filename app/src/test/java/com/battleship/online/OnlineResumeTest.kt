package com.battleship.online

import com.battleship.engine.CellState
import com.battleship.engine.Coordinate
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.TurnTimer
import com.battleship.nearby.Decoded
import com.battleship.nearby.EndReason
import com.battleship.nearby.FakeNetwork
import com.battleship.nearby.FakeTransport
import com.battleship.nearby.Link
import com.battleship.nearby.NearbySession
import com.battleship.nearby.Role
import com.battleship.nearby.SessionSnapshot
import com.battleship.nearby.SnapshotCodec
import com.battleship.nearby.Stage
import com.battleship.nearby.Transport
import com.battleship.nearby.TurnClock
import com.battleship.nearby.WireCodec
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Volver a una partida en línea después de que el sistema mata la app: un lado muere de verdad (su
 * sesión se cancela y su transporte se cae, como la presencia en el servidor), se arma una sesión
 * nueva desde lo último que guardó y la partida sigue en el mismo punto, sin perder ni repetir tiros.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OnlineResumeTest {

    /**
     * El transporte que ve la sesión: antes de cada envío comprueba que lo guardado ya incluye ese
     * mensaje y esa confirmación (lo que se le dice al otro queda en disco antes de salir).
     */
    private class Checked(val inner: FakeTransport, val saved: () -> SessionSnapshot?) : Transport by inner {
        var violations = 0

        override fun send(endpointId: String, text: String) {
            val envelope = (WireCodec.decode(text) as? Decoded.Ok)?.envelope
            // Sin nada guardado (antes de conectarse con el otro) no hay partida que retomar.
            val snapshot = saved()
            if (envelope != null && snapshot != null &&
                (envelope.ack > snapshot.received || envelope.seq > snapshot.sentSeq)
            ) violations++
            inner.send(endpointId, text)
        }
    }

    private inner class Player(
        val harness: Harness,
        val label: String,
        val room: Room,
        val playerName: String,
        val seed: Int,
    ) {
        private var lives = 0
        lateinit var device: FakeTransport
        lateinit var transport: Checked
        lateinit var job: Job
        lateinit var session: NearbySession

        /** Lo último guardado, como texto (como quedaría en el disco). */
        var savedText: String? = null
        val checkpoints = mutableListOf<String?>()

        init {
            start { transport, scope -> onlineSession(transport, room, scope, playerName, Random(seed)).first }
        }

        private fun start(make: (Transport, CoroutineScope) -> NearbySession) {
            device = harness.network.device("$label-${lives++}")
            transport = Checked(device) { savedText?.let(SnapshotCodec::decode) }
            job = Job(harness.test.backgroundScope.coroutineContext[Job])
            session = make(transport, CoroutineScope(harness.test.backgroundScope.coroutineContext + job))
            session.onCheckpoint = { snapshot ->
                val text = snapshot?.let(SnapshotCodec::encode)
                savedText = text
                checkpoints += text
            }
        }

        /** El sistema mata el proceso: nada más corre ni sale, y el otro ve caer la conexión. */
        fun kill() {
            job.cancel()
            device.setListener(null)
            device.stopAll()
        }

        /** Abre la app de nuevo y retoma desde [text] (por defecto, lo último guardado). */
        fun resume(text: String? = savedText, remainingMs: Long = ONLINE_RECONNECT_WINDOW_MS) {
            val snapshot = assertNotNull_(SnapshotCodec.decode(assertNotNull_(text)))
            savedText = text
            start { transport, scope -> NearbySession.resume(transport, scope, snapshot, remainingMs, Random(seed + 100), OnlineTiming) }
        }
    }

    private fun <T> assertNotNull_(value: T?): T {
        assertNotNull(value)
        return value!!
    }

    private inner class Harness(val test: TestScope, config: GameConfig, seed: Int) {
        val network = FakeNetwork()
        val random = Random(seed + 2)
        val host = Player(this, "host", Room("ABCDEF", Role.HOST, "uid-host", null, config), "Ana", seed)
        val guest = Player(this, "guest", Room("ABCDEF", Role.GUEST, "uid-host", "uid-guest", config), "Beto", seed + 1)

        fun both() = listOf(host, guest)
        fun settle() = test.runCurrent()

        /** Deja pasar el tiempo para que se encuentren y reconecten. */
        fun reconnect() {
            repeat(10) {
                test.advanceTimeBy(1_000)
                settle()
            }
        }

        fun stageOf(player: Player) = player.session.state.value.stage

        fun placeBoth() {
            if (stageOf(guest) == Stage.Rules) guest.session.startPlacing()
            settle()
            for (player in both()) place(player)
        }

        fun place(player: Player) {
            val config = player.session.state.value.config!!
            player.session.ready(FleetLayout.random(config, random).toFleet().getOrNull()!!)
            settle()
        }

        fun shooter(): Player? = both().firstOrNull { player ->
            val battle = stageOf(player) as? Stage.Battle ?: return@firstOrNull false
            battle.pending == null && battle.state.currentPlayer == player.session.state.value.me
        }

        fun fireOnce() {
            val shooter = shooter()!!
            val state = (stageOf(shooter) as Stage.Battle).state
            val me = shooter.session.state.value.me!!
            val open = Coordinate.all.filter { state.targetBoard(me)[it] == CellState.Water }
            shooter.session.fire(open.shuffled(random).take(state.shotsAllowed))
            settle()
        }

        fun playToEnd() {
            var guard = 0
            while (both().any { stageOf(it) is Stage.Battle }) {
                fireOnce()
                check(++guard < 500) { "la partida no termina" }
            }
        }

        fun assertConnected() {
            for (player in both()) assertEquals(player.label, Link.CONNECTED, player.session.state.value.link)
        }

        /** Los dos ven el mismo historial, sin tiros repetidos. */
        fun assertSameBattle() {
            val hostHistory = history(host)
            assertEquals(hostHistory, history(guest))
            val perShooter = hostHistory.flatMap { turn -> turn.shots.map { turn.shooter to it.target } }
            assertEquals(perShooter.size, perShooter.toSet().size)
        }

        fun history(player: Player) = when (val stage = stageOf(player)) {
            is Stage.Battle -> stage.state.history
            is Stage.Over -> stage.state.history
            else -> error("${player.label} no está jugando: $stage")
        }

        fun assertNoViolations() {
            for (player in both()) assertEquals("${player.label} envió algo antes de guardarlo", 0, player.transport.violations)
        }
    }

    private fun TestScope.harness(config: GameConfig = GameConfig.CLASSIC, seed: Int = 0) =
        Harness(this, config, seed).also { it.settle() }

    @Test
    fun theHostDiesInBattleAndComesBackOnTheSameTurn() = runTest {
        val h = harness(seed = 1)
        h.placeBoth()
        repeat(5) { h.fireOnce() }
        val before = h.history(h.guest)
        val turnBefore = (h.stageOf(h.guest) as Stage.Battle).state.currentPlayer

        h.host.kill()
        h.settle()
        assertEquals(Link.RECONNECTING, h.guest.session.state.value.link)
        // Pasan 2 minutos con la app cerrada.
        advanceTimeBy(2 * 60_000)
        h.settle()
        assertEquals(Link.RECONNECTING, h.guest.session.state.value.link)

        h.host.resume(remainingMs = 3 * 60_000)
        assertTrue(h.stageOf(h.host) is Stage.Battle)
        assertEquals(Link.RECONNECTING, h.host.session.state.value.link)
        assertEquals(3 * 60_000L, h.host.session.state.value.reconnectWindowMs)
        h.reconnect()
        h.assertConnected()
        assertEquals(before, h.history(h.host))
        assertEquals(turnBefore, (h.stageOf(h.host) as Stage.Battle).state.currentPlayer)

        h.playToEnd()
        h.assertSameBattle()
        assertTrue(h.stageOf(h.host) is Stage.Over && h.stageOf(h.guest) is Stage.Over)
        h.assertNoViolations()
    }

    @Test
    fun theTurnClockComesBackWithWhatWasLeftButNeverLessThan10Seconds() = runTest {
        val h = harness(GameConfig(turnTimer = TurnTimer.SECONDS_30), seed = 2)
        h.placeBoth()
        val shooter = h.shooter()!!
        val rival = if (shooter == h.host) h.guest else h.host
        advanceTimeBy(OnlineTiming.drawLeadMs + 25_000)
        h.settle()

        // Quedan 5 s cuando se va al fondo (se corta) y el sistema mata la app.
        h.network.radioOn = false
        h.network.cut()
        h.settle()
        shooter.kill()
        h.settle()
        shooter.resume(remainingMs = 4 * 60_000)
        assertEquals(TurnClock(5_000, running = false, turn = 0), shooter.session.state.value.clock)

        h.network.radioOn = true
        var guard = 0
        while (shooter.session.state.value.link != Link.CONNECTED) {
            advanceTimeBy(100)
            h.settle()
            check(++guard < 200) { "no reconecta" }
        }
        assertEquals(TurnClock(10_000, running = true, turn = 0), shooter.session.state.value.clock)
        advanceTimeBy(9_800)
        h.settle()
        assertTrue(h.history(rival).isEmpty())
        advanceTimeBy(300)
        h.settle()
        assertEquals(1, h.history(rival).size)
        assertTrue((h.stageOf(shooter) as Stage.Battle).timedOut)
        h.assertNoViolations()
    }

    @Test
    fun aSalvoInFlightWhenTheShooterDiesIsNeitherLostNorRepeated() = runTest {
        for (seed in 10..13) {
            val h = harness(GameConfig(salvo = true), seed = seed)
            h.placeBoth()
            repeat(3) { h.fireOnce() }
            val shooter = h.shooter()!!
            val rival = if (shooter == h.host) h.guest else h.host
            // La salva sale (y queda guardada como pendiente) pero el otro todavía no la recibe.
            h.network.hold(shooter.device)
            h.fireOnce()
            assertNotNull((h.stageOf(shooter) as Stage.Battle).pending)
            shooter.kill()
            h.settle()

            shooter.resume()
            assertNotNull((h.stageOf(shooter) as Stage.Battle).pending)
            h.reconnect()
            h.assertConnected()
            // La salva retenida se perdió con la conexión y salió de nuevo desde lo guardado.
            assertNull((h.stageOf(shooter) as Stage.Battle).pending)
            assertEquals(h.history(shooter), h.history(rival))
            h.playToEnd()
            h.assertSameBattle()
            h.assertNoViolations()
        }
    }

    @Test
    fun aMessageProcessedWhoseAckNeverLeftIsResentAndNotRepeated() = runTest {
        for (seed in 20..23) {
            val h = harness(seed = seed)
            h.placeBoth()
            repeat(2) { h.fireOnce() }
            val shooter = h.shooter()!!
            val target = if (shooter == h.host) h.guest else h.host
            // El que recibe procesa la salva y guarda, pero el resultado (y su confirmación) no sale.
            h.network.hold(target.device)
            h.fireOnce()
            assertTrue(h.network.heldCount() > 0)
            target.kill()
            h.settle()

            target.resume()
            h.reconnect()
            h.assertConnected()
            h.assertSameBattle()
            h.playToEnd()
            h.assertSameBattle()
            h.assertNoViolations()
        }
    }

    @Test
    fun dyingBeforeSavingAStepIsTheSameAsNotHavingReceivedIt() = runTest {
        for (seed in 30..33) {
            val h = harness(seed = seed)
            h.placeBoth()
            repeat(3) { h.fireOnce() }
            val shooter = h.shooter()!!
            val target = if (shooter == h.host) h.guest else h.host
            val before = target.savedText
            h.network.hold(target.device)
            h.fireOnce()
            target.kill()
            h.settle()

            // Murió justo antes de guardar: vuelve con lo de antes y el otro le reenvía la salva.
            target.resume(before)
            h.reconnect()
            h.assertConnected()
            h.assertSameBattle()
            h.playToEnd()
            h.assertSameBattle()
            h.assertNoViolations()
        }
    }

    @Test
    fun resumingFromEveryCheckpointOfAGameEndsTheSameOnBothSides() = runTest {
        // Cada momento en que se guardó (cuando salen Result, Start, GameOver…) es un punto donde
        // el proceso pudo morir con el mensaje ya entregado.
        val reference = harness(seed = 40)
        reference.placeBoth()
        reference.playToEnd()
        val points = reference.host.checkpoints.count { it != null }
        for (point in listOf(1, 2, 3, points / 2, points - 2, points - 1)) {
            val h = harness(seed = 40)
            var saves = 0
            var killed = false
            val sink = h.host.session.onCheckpoint!!
            h.host.session.onCheckpoint = { snapshot ->
                sink(snapshot)
                if (snapshot != null && ++saves == point) killed = true
            }
            // Juega igual que la referencia hasta llegar al punto y mata ahí al anfitrión.
            h.placeBoth()
            var guard = 0
            while (!killed && h.both().any { h.stageOf(it) is Stage.Battle }) {
                h.fireOnce()
                check(++guard < 500)
            }
            if (!killed) continue
            h.host.kill()
            h.settle()
            h.host.resume()
            h.reconnect()
            h.assertConnected()
            h.playToEnd()
            h.assertSameBattle()
            assertTrue(h.stageOf(h.host) is Stage.Over && h.stageOf(h.guest) is Stage.Over)
            assertEquals((h.stageOf(h.host) as Stage.Over).state.winner, (h.stageOf(h.guest) as Stage.Over).state.winner)
            h.assertNoViolations()
        }
    }

    @Test
    fun theGuestDiesWhilePlacingAndKeepsItsDraft() = runTest {
        val h = harness(seed = 50)
        h.guest.session.startPlacing()
        h.settle()
        h.place(h.host)
        val layout = FleetLayout.random(h.guest.session.state.value.config!!, Random(7))
        h.guest.session.updateLayout(layout)
        h.settle()

        h.guest.kill()
        h.settle()
        assertEquals(Link.RECONNECTING, h.host.session.state.value.link)
        advanceTimeBy(2 * 60_000)
        h.guest.resume(remainingMs = 3 * 60_000)
        assertEquals(Stage.Placing(layout), h.stageOf(h.guest))
        assertTrue(h.guest.session.state.value.rivalReady)
        h.reconnect()
        h.assertConnected()

        h.place(h.guest)
        assertTrue(h.stageOf(h.host) is Stage.Battle && h.stageOf(h.guest) is Stage.Battle)
        h.playToEnd()
        h.assertSameBattle()
        h.assertNoViolations()
    }

    @Test
    fun theFinalScreenComesBackAndTheRematchStillWorks() = runTest {
        val h = harness(seed = 60)
        h.placeBoth()
        h.playToEnd()
        val over = h.stageOf(h.guest) as Stage.Over
        h.host.session.requestRematch()
        h.settle()

        h.guest.kill()
        h.settle()
        h.guest.resume()
        val back = h.stageOf(h.guest) as Stage.Over
        assertEquals(over.state.history, back.state.history)
        assertEquals(over.rivalBoard, back.rivalBoard)
        assertTrue(back.rivalWantsRematch)
        h.reconnect()
        h.assertConnected()

        h.guest.session.requestRematch()
        h.settle()
        for (player in h.both()) assertTrue(h.stageOf(player) is Stage.Placing)
        h.placeBoth()
        h.playToEnd()
        h.assertSameBattle()
        h.assertNoViolations()
    }

    @Test
    fun aResumedGameEndsWhenTheRestOfTheWaitRunsOut() = runTest {
        val h = harness(seed = 70)
        h.placeBoth()
        h.fireOnce()
        h.host.kill()
        h.guest.kill()
        h.settle()

        h.host.resume(remainingMs = 30_000)
        advanceTimeBy(29_000)
        h.settle()
        assertEquals(Link.RECONNECTING, h.host.session.state.value.link)
        advanceTimeBy(2_000)
        h.settle()
        assertEquals(Stage.Ended(EndReason.CONNECTION_LOST), h.stageOf(h.host))
        // Terminó: no queda nada para retomar.
        assertNull(h.host.savedText)

        h.guest.resume(remainingMs = 0)
        assertEquals(Stage.Ended(EndReason.CONNECTION_LOST), h.stageOf(h.guest))
    }

    @Test
    fun leavingOrEndingClearsWhatWasSaved() = runTest {
        val h = harness(seed = 80)
        h.placeBoth()
        h.fireOnce()
        assertNotNull(h.host.savedText)
        h.guest.session.leave()
        h.settle()
        assertNull(h.guest.savedText)
        assertNull(h.host.savedText)
    }
}
