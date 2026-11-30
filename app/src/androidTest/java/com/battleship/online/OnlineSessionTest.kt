package com.battleship.online

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.battleship.engine.CellState
import com.battleship.engine.Coordinate
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.nearby.Link
import com.battleship.nearby.NearbySession
import com.battleship.nearby.Stage
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Dos sesiones de juego (la misma NearbySession del modo cercano, sin cambios) jugando unos tiros
 * por salas de Firebase en el emulador.
 */
@RunWith(AndroidJUnit4::class)
class OnlineSessionTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @After
    fun tearDown() = scope.cancel()

    private suspend fun NearbySession.await(timeoutMs: Long = 20_000, what: (Stage) -> Boolean): Stage =
        withTimeout(timeoutMs) { state.first { what(it.stage) }.stage }

    @Test
    fun twoSessionsPlaySomeShotsOverRooms(): Unit = runBlocking {
        FirebaseEmulator.clear()
        val ana = FirebaseEmulator.app("ana")
        val beto = FirebaseEmulator.app("beto")
        FirebaseEmulator.signIn(ana, "ana", "Ana")
        FirebaseEmulator.signIn(beto, "beto", "Beto")
        val config = GameConfig(repeatTurnOnHit = false, shipsCanTouch = true, salvo = false)
        val hostRoom = RoomService(FirebaseEmulator.database(ana), FirebaseEmulator.auth(ana)).create(config)
        val guestRoom = (RoomService(FirebaseEmulator.database(beto), FirebaseEmulator.auth(beto)).join(hostRoom.code) as JoinResult.Joined).room

        val random = Random(7)
        val (host, guest) = withContext(Dispatchers.Main) {
            val host = NearbySession(RoomTransport(FirebaseEmulator.database(ana), hostRoom), scope, "Ana", Random(1))
            val guest = NearbySession(RoomTransport(FirebaseEmulator.database(beto), guestRoom), scope, "Beto", Random(2))
            host.playInRoom(hostRoom, scope)
            guest.playInRoom(guestRoom, scope)
            host to guest
        }

        guest.await { it == Stage.Rules }
        assertEquals(config, guest.state.value.config)
        assertEquals("Ana", guest.state.value.rivalName)
        assertEquals("Beto", host.state.value.rivalName)
        assertEquals(Link.CONNECTED, host.state.value.link)

        withContext(Dispatchers.Main) { guest.startPlacing() }
        for (session in listOf(host, guest)) {
            session.await { it is Stage.Placing }
            withContext(Dispatchers.Main) {
                session.ready(FleetLayout.random(config, random).toFleet().getOrNull()!!)
            }
        }
        host.await { it is Stage.Battle }
        guest.await { it is Stage.Battle }

        // Seis tiros, alternando según quién tiene el turno.
        var shots = 0
        while (shots < 6) {
            val shooter = withContext(Dispatchers.Main) {
                listOf(host, guest).first { session ->
                    val battle = session.state.value.stage as? Stage.Battle
                    battle != null && battle.pending == null && battle.state.currentPlayer == session.state.value.me
                }.also { session ->
                    val battle = session.state.value.stage as Stage.Battle
                    val board = battle.state.targetBoard(session.state.value.me!!)
                    val open = Coordinate.all.filter { board[it] == CellState.Water }
                    session.fire(open.shuffled(random).take(battle.state.shotsAllowed))
                }
            }
            // Espera el resultado: la salva sale de «pendiente».
            shooter.await { (it as? Stage.Battle)?.pending == null }
            shots++
            // Y que el otro la haya recibido.
            val other = if (shooter === host) guest else host
            other.await { stage ->
                val battle = stage as? Stage.Battle ?: return@await false
                battle.state.history.size >= shots
            }
        }
        val hostState = (host.state.value.stage as Stage.Battle).state
        val guestState = (guest.state.value.stage as Stage.Battle).state
        assertEquals(hostState.history, guestState.history)
        assertTrue(hostState.history.size >= 6)

        // El invitado abandona: el anfitrión gana por abandono y la sala se borra.
        withContext(Dispatchers.Main) { guest.leave() }
        host.await { it == Stage.RivalAbandoned }
        FirebaseEmulator.awaitGone("rooms/${hostRoom.code}")
        FirebaseEmulator.awaitGone("codes/${hostRoom.code}")
        withContext(Dispatchers.Main) { host.leave() }
    }
}
