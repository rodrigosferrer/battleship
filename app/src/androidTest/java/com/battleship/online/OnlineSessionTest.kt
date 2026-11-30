package com.battleship.online

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.battleship.engine.CellState
import com.battleship.engine.Coordinate
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.nearby.EndpointInfo
import com.battleship.nearby.Link
import com.battleship.nearby.SnapshotCodec
import com.battleship.nearby.NearbySession
import com.battleship.nearby.Stage
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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

    /** Quien tiene el turno dispara a celdas libres; devuelve quién disparó. */
    private suspend fun fireOnce(host: NearbySession, guest: NearbySession, random: Random): NearbySession =
        withContext(Dispatchers.Main) {
            val shooter = listOf(host, guest).firstOrNull { session ->
                val battle = session.state.value.stage as? Stage.Battle
                battle != null && battle.pending == null && battle.state.currentPlayer == session.state.value.me
            } ?: error("nadie puede disparar: ${host.state.value} / ${guest.state.value}")
            shooter.also { session ->
                val battle = session.state.value.stage as Stage.Battle
                val board = battle.state.targetBoard(session.state.value.me!!)
                val open = Coordinate.all.filter { board[it] == CellState.Water }
                session.fire(open.shuffled(random).take(battle.state.shotsAllowed))
            }
        }

    private suspend fun NearbySession.awaitHistory(size: Int, timeoutMs: Long = 30_000) =
        await(timeoutMs) { stage -> stage is Stage.Battle && stage.pending == null && stage.state.history.size >= size }

    private suspend fun NearbySession.awaitLink(link: Link, timeoutMs: Long = 30_000) =
        withTimeout(timeoutMs) { state.first { it.link == link } }

    @Test
    fun aDeviceThatLosesTheServerMidBattleComesBackWithoutLostOrRepeatedShots(): Unit = runBlocking {
        FirebaseEmulator.clear()
        val ana = FirebaseEmulator.app("ana")
        val beto = FirebaseEmulator.app("beto")
        FirebaseEmulator.signIn(ana, "ana", "Ana")
        FirebaseEmulator.signIn(beto, "beto", "Beto")
        val config = GameConfig(salvo = true)
        val hostRoom = RoomService(FirebaseEmulator.database(ana), FirebaseEmulator.auth(ana)).create(config)
        val guestRoom = (RoomService(FirebaseEmulator.database(beto), FirebaseEmulator.auth(beto)).join(hostRoom.code) as JoinResult.Joined).room
        val random = Random(11)
        val (host, guest) = withContext(Dispatchers.Main) {
            // Como en la app: onlineSession, con la espera de reconexión de 5 minutos.
            onlineSession(RoomTransport(FirebaseEmulator.database(ana), hostRoom), hostRoom, scope, "Ana", Random(3)).first to
                onlineSession(RoomTransport(FirebaseEmulator.database(beto), guestRoom), guestRoom, scope, "Beto", Random(4)).first
        }
        guest.await { it == Stage.Rules }
        withContext(Dispatchers.Main) { guest.startPlacing() }
        for (session in listOf(host, guest)) {
            session.await { it is Stage.Placing }
            withContext(Dispatchers.Main) { session.ready(FleetLayout.random(config, random).toFleet().getOrNull()!!) }
        }
        host.await { it is Stage.Battle }
        guest.await { it is Stage.Battle }
        for (shot in 1..2) {
            fireOnce(host, guest, random)
            host.awaitHistory(shot)
            guest.awaitHistory(shot)
        }

        // Dispara y pierde el servidor enseguida, con la salva todavía en el aire.
        val shooter = fireOnce(host, guest, random)
        val defender = if (shooter === host) guest else host
        val shooterDb = FirebaseEmulator.database(if (shooter === host) ana else beto)
        withContext(Dispatchers.Main) { shooterDb.goOffline() }
        try {
        // Más que el vigilante de silencio: los dos quedan esperando la reconexión.
        shooter.awaitLink(Link.RECONNECTING)
        defender.awaitLink(Link.RECONNECTING)
        delay(20_000)
        for (session in listOf(host, guest)) {
            assertEquals(Link.RECONNECTING, session.state.value.link)
            assertTrue(session.state.value.stage is Stage.Battle)
        }
        } finally {
            withContext(Dispatchers.Main) { shooterDb.goOnline() }
        }
        host.awaitLink(Link.CONNECTED, 60_000)
        guest.awaitLink(Link.CONNECTED, 60_000)
        shooter.awaitHistory(3)
        defender.awaitHistory(3)

        // Sigue la partida con los mismos tiros en los dos lados, sin repetidos.
        for (shot in 4..5) {
            fireOnce(host, guest, random)
            host.awaitHistory(shot)
            guest.awaitHistory(shot)
        }
        val hostHistory = (host.state.value.stage as Stage.Battle).state.history
        val guestHistory = (guest.state.value.stage as Stage.Battle).state.history
        assertEquals(hostHistory, guestHistory)
        assertEquals(5, hostHistory.size)
        val shots = hostHistory.flatMap { turn -> turn.shots.map { turn.shooter to it.target } }
        assertEquals(shots.size, shots.toSet().size)
        withContext(Dispatchers.Main) { host.leave(); guest.leave() }
    }

    @Test
    fun aDeviceKilledMidBattleResumesFromWhatItSavedOnTheSameTurn(): Unit = runBlocking {
        FirebaseEmulator.clear()
        val ana = FirebaseEmulator.app("ana")
        val beto = FirebaseEmulator.app("beto")
        FirebaseEmulator.signIn(ana, "ana", "Ana")
        FirebaseEmulator.signIn(beto, "beto", "Beto")
        val config = GameConfig(salvo = true)
        val hostRoom = RoomService(FirebaseEmulator.database(ana), FirebaseEmulator.auth(ana)).create(config)
        val guestRoom = (RoomService(FirebaseEmulator.database(beto), FirebaseEmulator.auth(beto)).join(hostRoom.code) as JoinResult.Joined).room
        val random = Random(13)
        // El proceso del anfitrión: su sesión corre en su propio scope, que muere con él.
        val doomed = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        var saved: String? = null
        val (host, guest) = withContext(Dispatchers.Main) {
            val host = onlineSession(RoomTransport(FirebaseEmulator.database(ana), hostRoom), hostRoom, doomed, "Ana", Random(5)).first
            host.onCheckpoint = { snapshot -> saved = snapshot?.let(SnapshotCodec::encode) }
            host to onlineSession(RoomTransport(FirebaseEmulator.database(beto), guestRoom), guestRoom, scope, "Beto", Random(6)).first
        }
        guest.await { it == Stage.Rules }
        withContext(Dispatchers.Main) { guest.startPlacing() }
        for (session in listOf(host, guest)) {
            session.await { it is Stage.Placing }
            withContext(Dispatchers.Main) { session.ready(FleetLayout.random(config, random).toFleet().getOrNull()!!) }
        }
        host.await { it is Stage.Battle }
        guest.await { it is Stage.Battle }
        for (shot in 1..3) {
            fireOnce(host, guest, random)
            host.awaitHistory(shot)
            guest.awaitHistory(shot)
        }
        val turn = (guest.state.value.stage as Stage.Battle).state.currentPlayer

        // El sistema mata la app: nada más corre y el servidor ve caer la conexión.
        withContext(Dispatchers.Main) {
            doomed.cancel()
            FirebaseEmulator.database(ana).goOffline()
        }
        try {
        guest.awaitLink(Link.RECONNECTING)
        delay(5_000)

        // Abre la app de nuevo: otra instancia de Firebase con la misma cuenta y la sala leída del servidor.
        val again = FirebaseEmulator.app("ana-again")
        FirebaseEmulator.signIn(again, "ana", "Ana")
        val room = RoomService(FirebaseEmulator.database(again), FirebaseEmulator.auth(again)).fetch(hostRoom.code)
        assertEquals(hostRoom.copy(guestUid = guestRoom.guestUid), room)
        val snapshot = SnapshotCodec.decode(saved!!)!!
        val resumed = withContext(Dispatchers.Main) {
            val transport = RoomTransport(
                FirebaseEmulator.database(again), room!!,
                resumedInfo = EndpointInfo(snapshot.myName, snapshot.token),
                downForMs = 5_000,
            )
            NearbySession.resume(transport, scope, snapshot, ONLINE_RECONNECT_WINDOW_MS - 5_000, timing = OnlineTiming)
        }
        resumed.awaitLink(Link.CONNECTED, 60_000)
        guest.awaitLink(Link.CONNECTED, 60_000)
        assertEquals(turn, (resumed.state.value.stage as Stage.Battle).state.currentPlayer)

        for (shot in 4..6) {
            fireOnce(resumed, guest, random)
            resumed.awaitHistory(shot)
            guest.awaitHistory(shot)
        }
        val hostHistory = (resumed.state.value.stage as Stage.Battle).state.history
        val guestHistory = (guest.state.value.stage as Stage.Battle).state.history
        assertEquals(hostHistory, guestHistory)
        assertEquals(6, hostHistory.size)
        val shots = hostHistory.flatMap { t -> t.shots.map { t.shooter to it.target } }
        assertEquals(shots.size, shots.toSet().size)
        withContext(Dispatchers.Main) { resumed.leave(); guest.leave() }
        } finally {
            // La instancia de Firebase del proceso «muerto» se comparte con las otras pruebas.
            withContext(Dispatchers.Main) { FirebaseEmulator.database(ana).goOnline() }
        }
    }
}
