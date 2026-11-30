package com.battleship.online

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.battleship.nearby.NearbySession
import com.battleship.nearby.Timing
import com.battleship.nearby.Transport
import com.google.firebase.database.FirebaseDatabase
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob

/** En línea se espera hasta 5 minutos a que el otro vuelva (en dos dispositivos, 1 minuto). */
const val ONLINE_RECONNECT_WINDOW_MS: Long = 5 * 60_000L

/** Los tiempos de la sesión en línea: los de dos dispositivos, con la espera de reconexión larga. */
val OnlineTiming: Timing = Timing(reconnectWindowMs = ONLINE_RECONNECT_WINDOW_MS)

/**
 * La sesión de juego de una sala: la misma [NearbySession] del modo dos dispositivos, sobre el
 * transporte de la sala y con [OnlineTiming], ya puesta a jugar ([playInRoom]). La usan la app y
 * las pruebas.
 */
fun onlineSession(
    transport: Transport,
    room: Room,
    scope: CoroutineScope,
    playerName: String,
    random: Random = Random.Default,
    timing: Timing = OnlineTiming,
): Pair<NearbySession, Job> {
    val session = NearbySession(transport, scope, playerName, random, timing)
    return session to session.playInRoom(room, scope)
}

/** Una partida en línea abierta: la sala, su transporte y la sesión que juega encima. */
class OnlineGame internal constructor(
    val room: Room,
    val transport: RoomTransport,
    val session: NearbySession,
    private val database: FirebaseDatabase,
    private val job: Job,
) {
    /**
     * En segundo plano la app se desconecta del servidor a propósito: el otro ve enseguida que no
     * está (en vez de esperar a que el servidor note una app congelada) y la partida queda en pausa
     * hasta que vuelva, dentro de la espera de reconexión.
     */
    fun background(away: Boolean) {
        if (away) database.goOffline() else database.goOnline()
    }

    internal fun close() {
        job.cancel()
        // Primero de vuelta en línea, para que el aviso de abandono salga antes de borrar la sala.
        database.goOnline()
        // Avisa al rival si hace falta y, al cerrar el transporte, borra la sala.
        session.leave()
    }
}

/**
 * La partida en línea en curso. Vive a nivel de proceso, como la de dos dispositivos, para que la
 * conexión sobreviva a la recreación de la actividad; se cierra al salir del modo o al cancelar.
 */
object OnlineGames {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var game by mutableStateOf<OnlineGame?>(null)
        private set

    fun open(database: FirebaseDatabase, room: Room, playerName: String): OnlineGame {
        game?.let { if (it.room.code == room.code) return it else close() }
        val transport = RoomTransport(database, room)
        val (session, job) = onlineSession(transport, room, scope, playerName)
        return OnlineGame(room, transport, session, database, job).also { game = it }
    }

    fun close() {
        game?.close()
        game = null
    }
}
