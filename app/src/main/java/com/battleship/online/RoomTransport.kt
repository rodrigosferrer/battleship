package com.battleship.online

import com.battleship.nearby.EndpointInfo
import com.battleship.nearby.Role
import com.battleship.nearby.Transport
import com.battleship.nearby.TransportEvent
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.Query
import com.google.firebase.database.ValueEventListener
import android.os.SystemClock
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
 * y se saluda otra vez, así los dos repiten el saludo y reenvían lo pendiente.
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
    private val database: FirebaseDatabase,
    val room: Room,
    private val deleteRoomOnStop: Boolean = true,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    resumedInfo: EndpointInfo? = null,
    downForMs: Long? = null,
) : Transport {
    private val roomRef: DatabaseReference = database.reference.child("rooms").child(room.code)
    private val me: String = room.myUid
    private val presenceRef = roomRef.child("presence").child(me)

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

    /** El `hello` propio, que cambia cada vez que se empieza a anunciar o a buscar. */
    private var myHello: String = newHello()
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

    private val watches = mutableListOf<Pair<Query, Any>>()
    private var messages: Pair<Query, ChildEventListener>? = null
    private var peerWatches: List<Pair<Query, ValueEventListener>> = emptyList()

    init {
        watchValue(database.getReference(".info/connected")) { snapshot ->
            val now = snapshot.getValue(Boolean::class.java) == true
            if (now) announcePresence()
            serverUp = now
            _online.value = now
        }
        watchValue(roomRef.child("host"), onCancelled = { closeRoom() }) { snapshot ->
            if (!snapshot.exists()) closeRoom()
        }
        // La sala de una partida retomada ya trae al invitado: se lo vigila desde el principio.
        peerUid?.let(::watchPeer)
        if (room.role == Role.HOST) {
            watchValue(roomRef.child("guest"), onCancelled = { closeRoom() }) { snapshot ->
                val guest = snapshot.getValue(String::class.java)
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
        myHello = newHello()
        writeInfo(info)
        advertising = true
        evaluate()
    }

    override fun stopAdvertising() = synchronized(lock) { advertising = false }

    override fun startDiscovery() = synchronized(lock) {
        if (stopped || room.role != Role.GUEST) return
        myHello = newHello()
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
        roomRef.child("messages").child(me).push().setValue(mapOf("text" to text))
        Unit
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
        for (watch in peerWatches) watch.first.removeEventListener(watch.second)
        for ((query, l) in watches) when (l) {
            is ValueEventListener -> query.removeEventListener(l)
            is ChildEventListener -> query.removeEventListener(l)
        }
        watches.clear()
        // Sin onDisconnect pendiente: no puede reaparecer una presencia en una sala ya borrada.
        presenceRef.onDisconnect().cancel()
        if (deleteRoomOnStop) {
            // Lo mismo que RoomService.delete, sin esperar: si la sala ya no existe, no pasa nada.
            database.reference.updateChildren(mapOf("rooms/${room.code}" to null, "codes/${room.code}" to null))
        } else presenceRef.removeValue()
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
            presenceRef.setValue(true).addOnCompleteListener { done.complete(Unit) }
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
                    startMessages()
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
        roomRef.child("players").child(me).setValue(mapOf("name" to info.name, "token" to info.token, "hello" to myHello))
    }

    private fun newHello(): String = java.util.UUID.randomUUID().toString().take(12)

    private fun announcePresence() {
        if (stopped) return
        presenceRef.onDisconnect().removeValue()
        presenceRef.setValue(true)
    }

    private fun closeRoom() {
        if (roomGone) return
        downWhenClosedMs = linkDownAt?.let { clock() - it } ?: 0
        roomGone = true
        _roomClosed.value = true
    }

    private fun watchPeer(uid: String) {
        for (watch in peerWatches) watch.first.removeEventListener(watch.second)
        val presence = roomRef.child("presence").child(uid)
        val info = roomRef.child("players").child(uid)
        val onPresence = valueListener(null) {
            peerPresent = it.getValue(Boolean::class.java) == true
            if (!peerPresent) {
                blocked = false
                stale = false
            }
        }
        val onInfo = valueListener(null) {
            val name = it.child("name").getValue(String::class.java)
            val token = it.child("token").getValue(String::class.java)
            peerInfo = if (name != null && token != null) EndpointInfo(name, token) else null
            peerHello = it.child("hello").getValue(String::class.java)
        }
        presence.addValueEventListener(onPresence)
        info.addValueEventListener(onInfo)
        peerWatches = listOf(presence to onPresence, info to onInfo)
    }

    private fun startMessages() {
        val uid = peerUid ?: return
        stopMessages()
        val query = roomRef.child("messages").child(uid).orderByKey()
        val l = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val text = snapshot.child("text").getValue(String::class.java)
                synchronized(lock) {
                    val connected = phase as? Phase.Connected ?: return
                    if (messages?.second !== this || stopped) return
                    if (text != null) emit(TransportEvent.Received(connected.id, text))
                }
                snapshot.ref.removeValue()
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) = Unit
        }
        query.addChildEventListener(l)
        messages = query to l
    }

    private fun stopMessages() {
        messages?.let { (query, l) -> query.removeEventListener(l) }
        messages = null
    }

    private fun watchValue(ref: Query, onCancelled: (() -> Unit)? = null, onChange: (DataSnapshot) -> Unit) {
        val l = valueListener(onCancelled, onChange)
        ref.addValueEventListener(l)
        watches += ref to l
    }

    private fun valueListener(onCancelled: (() -> Unit)?, onChange: (DataSnapshot) -> Unit) = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) = synchronized(lock) {
            if (stopped) return
            onChange(snapshot)
            evaluate()
        }

        override fun onCancelled(error: DatabaseError) = synchronized(lock) {
            if (stopped) return
            onCancelled?.invoke()
            evaluate()
        }
    }
}

/** Cuánto se espera la confirmación del servidor antes de dar por cortado a este dispositivo. */
const val PROBE_TIMEOUT_MS = 5_000L
