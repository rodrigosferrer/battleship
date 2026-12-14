package com.battleship.nearby

import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.Special
import com.battleship.engine.SpecialShot
import com.battleship.online.Room
import com.battleship.online.onlineSession
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** El texto guardado de una sesión: ida y vuelta en cada etapa, y lo roto o inválido no se lee. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionSnapshotTest {

    /** Todas las instantáneas de una partida completa con salvas y una revancha pedida. */
    private fun TestScope.snapshotsOfAGame(config: GameConfig = GameConfig(salvo = true)): List<SessionSnapshot> {
        val network = FakeNetwork()
        val random = Random(5)
        val saved = mutableListOf<SessionSnapshot>()
        val host = onlineSession(network.device("host"), Room("ABCDEF", Role.HOST, "h", null, config), backgroundScope, "Ana", Random(1)).first
        val guest = onlineSession(network.device("guest"), Room("ABCDEF", Role.GUEST, "h", "g", config), backgroundScope, "Beto", Random(2)).first
        for (session in listOf(host, guest)) session.onCheckpoint = { it?.let(saved::add) }
        runCurrent()
        guest.startPlacing()
        guest.updateLayout(FleetLayout.random(config, random))
        runCurrent()
        for (session in listOf(host, guest)) {
            session.ready(FleetLayout.random(config, random).toFleet().getOrNull()!!)
            runCurrent()
        }
        while (listOf(host, guest).any { it.state.value.stage is Stage.Battle }) {
            val shooter = listOf(host, guest).first {
                val battle = it.state.value.stage as? Stage.Battle
                battle != null && battle.pending == null && battle.state.currentPlayer == it.state.value.me
            }
            val state = (shooter.state.value.stage as Stage.Battle).state
            val me = shooter.state.value.me!!
            val open = com.battleship.engine.Coordinate.all.filter { state.targetBoard(me)[it].let { it == com.battleship.engine.CellState.Water || it is com.battleship.engine.CellState.Scanned } }
            val special = state.specialsLeft(me).firstOrNull()
            if (special != null) shooter.fireSpecial(SpecialShot(special, com.battleship.engine.Coordinate(4, 4)))
            else shooter.fire(open.shuffled(random).take(state.shotsAllowed))
            runCurrent()
        }
        host.requestRematch()
        runCurrent()
        return saved
    }

    @Test
    fun everyStageRoundTrips() = runTest {
        val snapshots = snapshotsOfAGame()
        val stages = snapshots.map { it.stage::class }.toSet()
        for (kind in listOf(SavedStage.Rules::class, SavedStage.Placing::class, SavedStage.Ready::class, SavedStage.Battle::class, SavedStage.Over::class)) {
            assertTrue("falta $kind", kind in stages)
        }
        assertTrue(snapshots.any { (it.stage as? SavedStage.Battle)?.pending != null })
        assertTrue(snapshots.any { it.outbox.isNotEmpty() && it.received > 0 })
        assertTrue(snapshots.any { (it.stage as? SavedStage.Over)?.rematchRequested == true })
        assertTrue(snapshots.any { (it.stage as? SavedStage.Over)?.rivalWantsRematch == true })
        for (snapshot in snapshots) assertEquals(snapshot, SnapshotCodec.decode(SnapshotCodec.encode(snapshot)))
    }

    @Test
    fun aBattleWithSpecialShotsResumesWithTheKitLeftAndTheSonarMarks() = runTest {
        val battles = snapshotsOfAGame(GameConfig(specialShots = true)).filter { it.stage is SavedStage.Battle }
        assertTrue(battles.isNotEmpty())
        var sawScan = false
        var sawKitUsed = false
        for (snapshot in battles) {
            val back = SnapshotCodec.decode(SnapshotCodec.encode(snapshot))!!
            assertEquals(snapshot, back)
            val state = SnapshotCodec.restoreState((back.stage as SavedStage.Battle).state, back.config!!)!!
            val me = back.role.player
            sawScan = sawScan || state.targetBoard(me).rows.flatten().any { it is com.battleship.engine.CellState.Scanned }
            sawKitUsed = sawKitUsed || state.specialsLeft(me).size < Special.entries.size
        }
        assertTrue(sawScan && sawKitUsed)
    }

    @Test
    fun brokenOrInvalidTextIsNotRead() = runTest {
        val snapshot = snapshotsOfAGame().last { it.stage is SavedStage.Battle }
        val text = SnapshotCodec.encode(snapshot)
        assertNull(SnapshotCodec.decode(""))
        assertNull(SnapshotCodec.decode("{"))
        assertNull(SnapshotCodec.decode(text.dropLast(5)))
        assertNull(SnapshotCodec.decode("""{"role":"HOST"}"""))
        // Un mensaje sin confirmar con un número que nunca se envió.
        assertNull(SnapshotCodec.decode(SnapshotCodec.encode(snapshot.copy(outbox = listOf(Outgoing(snapshot.sentSeq + 1, Wire.Ready(1)))))))
        // Una flota que no cumple las reglas.
        assertNull(SnapshotCodec.decode(SnapshotCodec.encode(snapshot.copy(fleet = snapshot.fleet!!.drop(1)))))
        // Una batalla sin flota propia, o con un historial que el motor no acepta.
        assertNull(SnapshotCodec.decode(SnapshotCodec.encode(snapshot.copy(fleet = null))))
        val battle = snapshot.stage as SavedStage.Battle
        assertNull(SnapshotCodec.decode(SnapshotCodec.encode(snapshot.copy(stage = battle.copy(state = "{}")))))
        // Reglas distintas en la colocación.
        assertNull(SnapshotCodec.decode(SnapshotCodec.encode(snapshot.copy(
            stage = SavedStage.Placing(FleetLayout.random(GameConfig.CLASSIC, Random(1))),
        ))))
    }
}
