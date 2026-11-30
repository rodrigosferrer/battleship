package com.battleship.online

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.battleship.nearby.EndpointInfo
import com.battleship.nearby.Link
import com.battleship.nearby.NearbySession
import com.battleship.nearby.Timing
import com.battleship.nearby.Transport
import com.google.firebase.database.FirebaseDatabase
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
    private val job: Job?,
    private val store: OnlineMatchStore?,
) {
    /** En segundo plano ([background]). */
    @Volatile
    var away: Boolean = false
        private set

    /**
     * En segundo plano la app se desconecta del servidor a propósito: el otro ve enseguida que no
     * está (en vez de esperar a que el servidor note una app congelada) y la partida queda en pausa
     * hasta que vuelva, dentro de la espera de reconexión. Desde ese momento el otro cuenta su espera:
     * es el último «sigue viva» que se guarda ([OnlineMatchStore.touch]).
     */
    fun background(away: Boolean) {
        if (away) alive()
        this.away = away
        if (away) database.goOffline() else database.goOnline()
    }

    /** Marca que la partida sigue viva, si está al frente y conectada con el otro. */
    internal fun alive() {
        if (!away && session.state.value.link == Link.CONNECTED) store?.touch(System.currentTimeMillis())
    }

    internal fun close() {
        job?.cancel()
        // Primero de vuelta en línea, para que el aviso de abandono salga antes de borrar la sala.
        database.goOnline()
        // Avisa al rival si hace falta y, al cerrar el transporte, borra la sala.
        session.leave()
    }
}

/**
 * La partida en línea en curso. Vive a nivel de proceso, como la de dos dispositivos, para que la
 * conexión sobreviva a la recreación de la actividad; se cierra al salir del modo o al cancelar.
 * Con un [OnlineMatchStore] se guarda en cada cambio para volver a ella si el sistema cierra la app
 * ([resume]).
 */
object OnlineGames {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ticker: Job? = null

    /** Cada cuánto se marca que la partida sigue viva mientras la app está al frente. */
    private const val ALIVE_EVERY_MS = 5_000L

    var game by mutableStateOf<OnlineGame?>(null)
        private set

    fun open(database: FirebaseDatabase, room: Room, playerName: String, store: OnlineMatchStore? = null): OnlineGame {
        game?.let { if (it.room.code == room.code) return it else close() }
        val transport = RoomTransport(database, room)
        val (session, job) = onlineSession(transport, room, scope, playerName)
        return start(OnlineGame(room, transport, session, database, job, store), store)
    }

    /**
     * Vuelve a la partida guardada [saved] en la sala [room] (leída del servidor): transporte nuevo
     * sobre la misma sala y la sesión retomada, esperando al otro durante [remainingMs].
     */
    fun resume(database: FirebaseDatabase, saved: SavedOnlineMatch, room: Room, remainingMs: Long, store: OnlineMatchStore): OnlineGame {
        game?.let { if (it.room.code == room.code) return it else close() }
        val snapshot = saved.snapshot
        val transport = RoomTransport(
            database,
            room,
            resumedInfo = EndpointInfo(snapshot.myName, snapshot.token),
            downForMs = (OnlineTiming.reconnectWindowMs - remainingMs).coerceAtLeast(0),
        )
        val session = NearbySession.resume(transport, scope, snapshot, remainingMs, timing = OnlineTiming)
        return start(OnlineGame(room, transport, session, database, null, store), store)
    }

    private fun start(game: OnlineGame, store: OnlineMatchStore?): OnlineGame {
        if (store != null) {
            game.session.onCheckpoint = { snapshot -> store.save(game.room, snapshot, System.currentTimeMillis()) }
            ticker?.cancel()
            ticker = scope.launch {
                while (isActive) {
                    game.alive()
                    delay(ALIVE_EVERY_MS)
                }
            }
        }
        this.game = game
        return game
    }

    fun close() {
        ticker?.cancel()
        ticker = null
        game?.close()
        game = null
    }

    /**
     * Descarta la partida guardada desde el menú: cuenta como abandonarla. Se borra la sala, así el
     * otro, que la está esperando, ve que salió. Si la partida sigue abierta en este proceso, se
     * cierra como cualquier abandono.
     */
    fun discardSaved(store: OnlineMatchStore, setup: OnlineSetup?) {
        val saved = store.saved
        store.discard()
        if (game != null && (saved == null || game?.room?.code == saved.code)) {
            close()
            return
        }
        if (saved == null || setup !is OnlineSetup.Ready) return
        if (setup.auth.currentUser?.uid != saved.myUid) return
        val service = RoomService(setup.database, setup.auth)
        scope.launch {
            try {
                service.delete(saved.code)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Sin conexión: el otro termina al vencer su espera.
            }
        }
    }
}
