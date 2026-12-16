package com.battleship.online

import com.battleship.engine.synchronized
import com.battleship.nearby.EndpointInfo
import com.battleship.nearby.Role
import com.battleship.nearby.Transport
import com.battleship.nearby.TransportEvent
import kotlin.concurrent.Volatile
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * [Transport] entre los dos jugadores de una [Room], sobre Realtime Database. La sesión de juego
 * ([com.battleship.nearby.NearbySession]) corre encima sin cambios, con su enlace confiable
 * (Envelope con seq y ack, reenvío y descarte de repetidos).
 *
 * Imita lo que la sesión espera de Nearby:
 * - el anfitrión «anuncia» escribiendo su [EndpointInfo] en `players/{uid}`; el invitado que
 *   «busca» lo encuentra ([TransportEvent.EndpointFound]) cuando el anfitrión está presente;
 * - al pedir la conexión el invitado escribe su [EndpointInfo] y los dos ven
 *   [TransportEvent.ConnectionInitiated] con el código de la sala como código de verificación;
 * - cada lado queda [TransportEvent.Connected] al aceptar: no espera al otro, porque lo que se
 *   envía queda guardado en la base hasta que el otro lo lee;
 * - la conexión cae ([TransportEvent.Disconnected]) cuando este dispositivo pierde el servidor
 *   (`.info/connected`) o el otro deja de estar presente (`presence/{uid}`, que el servidor
 *   borra con onDisconnect si el otro pierde la conexión). Al volver, se repite el saludo con
 *   `endpointId` nuevos, como Nearby.
 *
 * La sesión también corta sola cuando no recibe nada durante un rato (su vigilante de silencio),
 * aunque la base todavía vea presentes a los dos: pasa con un corte de red que el servidor tarda
 * en notar o con la app del otro congelada. Para que la espera de reconexión no se reinicie con un
 * saludo inmediato que nadie contesta, tras ese corte no se vuelve a saludar hasta tener una señal
 * de vida del otro: que su presencia caiga y vuelva, o que cambie su `hello` (un valor nuevo que
 * cada lado escribe en `players/{uid}` cada vez que empieza a anunciar o a buscar). Al revés, si
 * cambia el `hello` del otro mientras estamos conectados, el otro está saludando de nuevo: se corta
 * y se saluda otra vez, así los dos repiten el saludo y reenvían lo pendiente. Ese saludo lleva un
 * `hello` nuevo solo si el otro espera una señal de vida. Si no la espera lo avisa con [NO_REPLY] al
 * final del suyo, y se saluda con el mismo: si cada uno contestara siempre con uno nuevo, los dos se
 * cortarían sin parar y el reloj del turno no avanzaría.
 *
 * Los mensajes van a `messages/{uid del emisor}/{push id}`; el receptor los lee en orden de
 * clave (los push id de un mismo cliente crecen) y borra cada uno al entregarlo.
 *
 * [stopAll] borra la sala si [deleteRoomOnStop]: al salir o terminar la partida, la sala se borra.
 *
 * Al retomar una partida guardada (el proceso anterior murió) se crea un transporte nuevo sobre la
 * misma sala con [resumedInfo], el nombre y la ficha de la partida, para que el invitado vuelva a
 * saludar con un `hello` nuevo ya al buscar, como en cualquier reconexión; y con [downForMs], lo
 * que lleva el otro esperando, para [downWhenClosedMs].
 */
class RoomTransport(
    backend: OnlineBackend,
    val room: Room,
    private val deleteRoomOnStop: Boolean = true,
    resumedInfo: EndpointInfo? = null,
    downForMs: Long? = null,
) : Transport {
    private val database = backend.database
    private val clock = backend.clock::elapsed
    private val roomPath = "rooms/${room.code}"
    private val me: String = room.myUid
    private val myPresence = "$roomPath/presence/$me"

    private val lock = Any()
    private var listener: ((TransportEvent) -> Unit)? = null
    private var stopped = false

    private var serverUp = false
    private var peerUid: String? = if (room.role == Role.GUEST) room.hostUid else room.guestUid
    private var peerPresent = false
    private var peerInfo: EndpointInfo? = null
    private var roomGone = false

    /** El `hello` del otro: el último leído y el que tenía al conectar o al cortar. */
    private var peerHello: String? = null
    private var helloAtConnect: String? = null
    private var helloAtStale: String? = null

    /** La sesión cortó por silencio: no se saluda hasta ver una señal de vida del otro. */
    private var stale = false

    /** El `hello` propio, que cambia cada vez que se empieza a anunciar o a buscar, salvo con [keepHello]. */
    private var myHello: String = newHello()

    /** El próximo saludo repite [myHello]: contesta a uno que no espera respuesta. */
    private var keepHello = false
    private var myInfo: EndpointInfo? = resumedInfo

    private var advertising = false
    private var discovering = false
    private var attempt = 0

    /** Lo que la sesión sabe del enlace: nada, encontrado, saludando o conectado. */
    private sealed interface Phase {
        data object Idle : Phase
        data class Found(val id: String) : Phase
        data class Initiated(val id: String, val accepted: Boolean) : Phase
        data class Connected(val id: String) : Phase
    }

    private var phase: Phase = Phase.Idle

    /** Tras un rechazo no se vuelve a saludar hasta que el otro se vaya y vuelva. */
    private var blocked = false

    private val _peerOnline = MutableStateFlow(false)

    /** Si el otro jugador está conectado a la sala ahora. */
    val peerOnline: StateFlow<Boolean> = _peerOnline.asStateFlow()

    private val _online = MutableStateFlow(false)

    /** Si este dispositivo está conectado al servidor ahora. */
    val online: StateFlow<Boolean> = _online.asStateFlow()

    private val _roomClosed = MutableStateFlow(false)

    /** La sala se borró (el otro salió) o ya no se puede leer. */
    val roomClosed: StateFlow<Boolean> = _roomClosed.asStateFlow()

    /** Desde cuándo ([clock]) está caído el enlace; null mientras está conectado o antes de conectar. */
    private var linkDownAt: Long? = downForMs?.let { clock() - it }

    /**
     * Cuánto llevaba caído el enlace cuando se borró la sala; 0 si estaba conectado. Sirve para
     * saber si el otro se rindió tras esperar todo el plazo o salió antes.
     */
    @Volatile
    var downWhenClosedMs: Long = 0
        private set

    private val _reachable = MutableStateFlow(true)

    /**
     * Si el servidor confirmó la última escritura de prueba ([probeServer]). En un corte silencioso
     * `.info/connected` sigue en true un buen rato, y esto es lo que delata que el que no llega es
     * este dispositivo.
     */
    val reachable: StateFlow<Boolean> = _reachable.asStateFlow()

    private val watches = mutableListOf<AutoCloseable>()
    private var messages: AutoCloseable? = null
    private var peerWatches: List<AutoCloseable> = emptyList()

    init {
        watches += watchValue(CONNECTED_PATH) { node ->
            val now = node.boolean == true
            if (now) announcePresence()
            serverUp = now
            _online.value = now
        }
        watches += watchValue("$roomPath/host", onCancelled = { closeRoom() }) { node ->
            if (!node.exists) closeRoom()
        }
        // La sala de una partida retomada ya trae al invitado: se lo vigila desde el principio.
        peerUid?.let(::watchPeer)
        if (room.role == Role.HOST) {
            watches += watchValue("$roomPath/guest", onCancelled = { closeRoom() }) { node ->
                val guest = node.string
                if (guest != null && guest != peerUid) {
                    peerUid = guest
                    watchPeer(guest)
                }
            }
        }
    }

    // ---------------------------------------------------------------- Transport

    override fun setListener(listener: ((TransportEvent) -> Unit)?) = synchronized(lock) {
        this.listener = listener
    }

    override fun startAdvertising(info: EndpointInfo) = synchronized(lock) {
        if (stopped || room.role != Role.HOST) return
        nextHello()
        writeInfo(info)
        advertising = true
        evaluate()
    }

    override fun stopAdvertising() = synchronized(lock) { advertising = false }

    override fun startDiscovery() = synchronized(lock) {
        if (stopped || room.role != Role.GUEST) return
        nextHello()
        // Antes de pedir la conexión por primera vez todavía no hay nombre que escribir.
        myInfo?.let(::writeInfo)
        discovering = true
        evaluate()
    }

    override fun stopDiscovery() = synchronized(lock) {
        discovering = false
        val found = phase as? Phase.Found ?: return
        phase = Phase.Idle
        emit(TransportEvent.EndpointLost(found.id))
    }

    override fun requestConnection(endpointId: String, info: EndpointInfo) = synchronized(lock) {
        val found = phase as? Phase.Found
        val host = peerInfo
        if (stopped || found?.id != endpointId || host == null || !linkUp) {
            emit(TransportEvent.ConnectionFailed(endpointId))
            return
        }
        writeInfo(info)
        phase = Phase.Initiated(endpointId, accepted = false)
        emit(TransportEvent.ConnectionInitiated(endpointId, host, room.code))
    }

    override fun acceptConnection(endpointId: String) = synchronized(lock) {
        val initiated = phase as? Phase.Initiated ?: return
        if (initiated.id != endpointId) return
        phase = initiated.copy(accepted = true)
        evaluate()
    }

    override fun rejectConnection(endpointId: String) = synchronized(lock) {
        val initiated = phase as? Phase.Initiated ?: return
        if (initiated.id != endpointId) return
        phase = Phase.Idle
        blocked = true
    }

    override fun send(endpointId: String, text: String) = synchronized(lock) {
        val connected = phase as? Phase.Connected ?: return
        if (connected.id != endpointId || stopped) return
        database.push("$roomPath/messages/$me", mapOf("text" to text))
    }

    override fun disconnect(endpointId: String) = synchronized(lock) {
        val id = when (val p = phase) {
            is Phase.Connected -> p.id
            is Phase.Initiated -> p.id
            else -> return
        }
        if (id != endpointId) return
        stopMessages()
        if (phase is Phase.Connected) linkDownAt = clock()
        phase = Phase.Idle
        stale = true
        helloAtStale = peerHello
    }

    override fun stopAll() = synchronized(lock) {
        if (stopped) return
        stopped = true
        advertising = false
        discovering = false
        stopMessages()
        for (watch in peerWatches + watches) watch.close()
        watches.clear()
        // Sin onDisconnect pendiente: no puede reaparecer una presencia en una sala ya borrada.
        database.cancelOnDisconnect(myPresence)
        if (deleteRoomOnStop) {
            // Lo mismo que RoomService.delete, sin esperar: si la sala ya no existe, no pasa nada.
            database.update(mapOf("rooms/${room.code}" to null, "codes/${room.code}" to null))
        } else database.set(myPresence, null)
        _peerOnline.value = false
        _online.value = false
    }

    /**
     * Reescribe la presencia propia y espera a que el servidor la confirme. Actualiza [reachable]:
     * false si no hubo respuesta en [timeoutMs]. Un rechazo también es una respuesta.
     */
    suspend fun probeServer(timeoutMs: Long = PROBE_TIMEOUT_MS): Boolean {
        val done = CompletableDeferred<Unit>()
        synchronized(lock) {
            if (stopped) return false
            database.set(myPresence, true) { done.complete(Unit) }
        }
        val ok = withTimeoutOrNull(timeoutMs) { done.await() } != null
        _reachable.value = ok
        return ok
    }

    // ---------------------------------------------------------------- Interno

    private val linkUp: Boolean get() = serverUp && peerPresent && peerUid != null && !roomGone

    /** Recalcula qué tiene que saber la sesión después de cada cambio. */
    private fun evaluate() {
        if (stopped) return
        _peerOnline.value = peerPresent && !roomGone
        val up = linkUp
        if (stale && peerHello != helloAtStale) stale = false
        when (val p = phase) {
            is Phase.Connected -> if (!up || peerHello != helloAtConnect) {
                // Sin enlace, o el otro está saludando de nuevo.
                keepHello = up && peerHello?.endsWith(NO_REPLY) == true
                stopMessages()
                phase = Phase.Idle
                linkDownAt = clock()
                emit(TransportEvent.Disconnected(p.id))
                evaluate()
            }
            is Phase.Initiated -> when {
                !up -> {
                    phase = Phase.Idle
                    emit(TransportEvent.ConnectionFailed(p.id))
                }
                p.accepted -> {
                    phase = Phase.Connected(p.id)
                    linkDownAt = null
                    _reachable.value = true
                    helloAtConnect = peerHello
                    startMessages(p.id)
                    emit(TransportEvent.Connected(p.id))
                }
            }
            is Phase.Found -> if (!up) {
                phase = Phase.Idle
                emit(TransportEvent.EndpointLost(p.id))
            }
            Phase.Idle -> {
                val info = peerInfo ?: return
                if (!up || blocked || stale) return
                if (room.role == Role.HOST && advertising) {
                    val id = nextId()
                    phase = Phase.Initiated(id, accepted = false)
                    emit(TransportEvent.ConnectionInitiated(id, info, room.code))
                } else if (room.role == Role.GUEST && discovering) {
                    val id = nextId()
                    phase = Phase.Found(id)
                    emit(TransportEvent.EndpointFound(id, info))
                }
            }
        }
    }

    private fun nextId(): String = "${peerUid}#${++attempt}"

    private fun emit(event: TransportEvent) {
        listener?.invoke(event)
    }

    private fun writeInfo(info: EndpointInfo) {
        myInfo = info
        database.set("$roomPath/players/$me", mapOf("name" to info.name, "token" to info.token, "hello" to myHello))
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun newHello(): String = Uuid.random().toString().take(12) + if (stale) "" else NO_REPLY

    private fun nextHello() {
        if (!keepHello) myHello = newHello()
        keepHello = false
    }

    private fun announcePresence() {
        if (stopped) return
        database.removeOnDisconnect(myPresence)
        database.set(myPresence, true)
    }

    private fun closeRoom() {
        if (roomGone) return
        downWhenClosedMs = linkDownAt?.let { clock() - it } ?: 0
        roomGone = true
        _roomClosed.value = true
    }

    private fun watchPeer(uid: String) {
        for (watch in peerWatches) watch.close()
        val presence = watchValue("$roomPath/presence/$uid") {
            peerPresent = it.boolean == true
            if (!peerPresent) {
                blocked = false
                stale = false
            }
        }
        val info = watchValue("$roomPath/players/$uid") {
            val name = it.child("name").string
            val token = it.child("token").string
            peerInfo = if (name != null && token != null) EndpointInfo(name, token) else null
            peerHello = it.child("hello").string
        }
        peerWatches = listOf(presence, info)
    }

    /** Lee los mensajes del otro mientras dure la conexión [endpointId]. */
    private fun startMessages(endpointId: String) {
        val uid = peerUid ?: return
        stopMessages()
        val path = "$roomPath/messages/$uid"
        messages = database.watchChildren(path) { message ->
            val text = message.child("text").string
            synchronized(lock) {
                if ((phase as? Phase.Connected)?.id != endpointId || stopped) return@watchChildren
                if (text != null) emit(TransportEvent.Received(endpointId, text))
            }
            database.set("$path/${message.key}", null)
        }
    }

    private fun stopMessages() {
        messages?.close()
        messages = null
    }

    private fun watchValue(path: String, onCancelled: () -> Unit = {}, onChange: (DataNode) -> Unit): AutoCloseable {
        fun update(change: () -> Unit) = synchronized(lock) {
            if (!stopped) {
                change()
                evaluate()
            }
        }
        return database.watch(path, onCancelled = { update(onCancelled) }) { node -> update { onChange(node) } }
    }
}

/** Cuánto se espera la confirmación del servidor antes de dar por cortado a este dispositivo. */
const val PROBE_TIMEOUT_MS = 5_000L

/** Al final de un `hello`: el que saluda no espera una señal de vida del otro. */
private const val NO_REPLY = "~"
