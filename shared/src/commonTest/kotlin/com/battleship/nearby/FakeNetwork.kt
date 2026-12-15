package com.battleship.nearby

/**
 * Red en memoria que conecta transportes falsos dentro del mismo proceso, con la semántica de
 * Nearby que importa a la sesión: cada conexión usa `endpointId` nuevos, los dos lados ven el
 * mismo código y la conexión se establece cuando ambos aceptan. Permite retener mensajes, cortar
 * la conexión (perdiendo lo retenido) y apagar la radio para que nadie se encuentre.
 */
class FakeNetwork {
    private val devices = mutableListOf<FakeTransport>()
    private val links = mutableListOf<FakeLink>()
    private val held = mutableListOf<Held>()
    private val holding = mutableSetOf<FakeTransport>()
    private var counter = 0

    /** Todo lo que salió por el aire: emisor y texto. */
    val wire = mutableListOf<Pair<FakeTransport, String>>()

    /** Conexiones establecidas desde el principio (sirve para verificar que no se reconectó). */
    var connectionsMade = 0
        private set

    var radioOn = true
        set(value) {
            field = value
            if (value) for (device in devices) if (device.discovering) announceTo(device)
        }

    fun device(name: String): FakeTransport = FakeTransport(this, name).also { devices += it }

    val connectedLinks: Int get() = links.count { it.connected }

    /** Retiene los mensajes que envía [from] hasta [release] o [cut]. */
    fun hold(from: FakeTransport) {
        holding += from
    }

    fun heldCount(): Int = held.size

    fun release(reversed: Boolean = false) {
        holding.clear()
        val batch = if (reversed) held.reversed() else held.toList()
        held.clear()
        for (h in batch) deliver(h.link, h.from, h.text)
    }

    /** Corta todas las conexiones como un modo avión: ambos lados se enteran y lo retenido se pierde. */
    fun cut() {
        held.clear()
        holding.clear()
        val cutting = links.toList()
        links.clear()
        for (link in cutting) if (link.connected) {
            link.a.emit(TransportEvent.Disconnected(link.idAtA))
            link.b.emit(TransportEvent.Disconnected(link.idAtB))
        }
    }

    /** Entrega [text] a [to] como si lo hubiera enviado su par actual (para repetir mensajes). */
    fun inject(to: FakeTransport, text: String) {
        val link = links.first { it.connected && (it.a == to || it.b == to) }
        to.emit(TransportEvent.Received(if (link.a == to) link.idAtA else link.idAtB, text))
    }

    // ------------------------------------------------------------------ interno

    internal fun newId(target: FakeTransport): String = "${target.name}#${++counter}"

    internal fun announceTo(seeker: FakeTransport) {
        if (!radioOn) return
        for (device in devices) {
            val info = device.advertising ?: continue
            if (device == seeker) continue
            val id = newId(device)
            seeker.endpoints[id] = device
            seeker.emit(TransportEvent.EndpointFound(id, info))
        }
    }

    internal fun advertisingStarted(advertiser: FakeTransport) {
        for (device in devices) if (device != advertiser && device.discovering) announceTo(device)
    }

    internal fun request(from: FakeTransport, endpointId: String, info: EndpointInfo) {
        val target = from.endpoints[endpointId]
        val advertised = target?.advertising
        if (!radioOn || target == null || advertised == null) {
            from.emit(TransportEvent.ConnectionFailed(endpointId))
            return
        }
        val idAtTarget = newId(from)
        target.endpoints[idAtTarget] = from
        val link = FakeLink(from, target, endpointId, idAtTarget)
        links += link
        val code = (1000 + (counter * 7919) % 9000).toString()
        from.emit(TransportEvent.ConnectionInitiated(endpointId, advertised, code))
        target.emit(TransportEvent.ConnectionInitiated(idAtTarget, info, code))
    }

    internal fun accept(by: FakeTransport, endpointId: String) {
        val link = linkFor(by, endpointId) ?: return
        if (link.a == by) link.acceptedA = true else link.acceptedB = true
        if (link.acceptedA && link.acceptedB && !link.connected) {
            link.connected = true
            connectionsMade++
            link.a.emit(TransportEvent.Connected(link.idAtA))
            link.b.emit(TransportEvent.Connected(link.idAtB))
        }
    }

    internal fun reject(by: FakeTransport, endpointId: String) {
        val link = linkFor(by, endpointId) ?: return
        links -= link
        link.a.emit(TransportEvent.ConnectionFailed(link.idAtA))
        link.b.emit(TransportEvent.ConnectionFailed(link.idAtB))
    }

    internal fun send(from: FakeTransport, endpointId: String, text: String) {
        val link = linkFor(from, endpointId)?.takeIf { it.connected } ?: return
        wire += from to text
        if (from in holding) held += Held(link, from, text) else deliver(link, from, text)
    }

    /** Desconexión pedida por un lado: solo el otro recibe el aviso, como en Nearby. */
    internal fun disconnect(by: FakeTransport, endpointId: String) {
        val link = linkFor(by, endpointId) ?: return
        links -= link
        held.removeAll { it.link == link }
        if (!link.connected) return
        if (link.a == by) link.b.emit(TransportEvent.Disconnected(link.idAtB))
        else link.a.emit(TransportEvent.Disconnected(link.idAtA))
    }

    internal fun disconnectAll(by: FakeTransport) {
        for (link in links.filter { it.a == by || it.b == by }) {
            disconnect(by, if (link.a == by) link.idAtA else link.idAtB)
        }
    }

    private fun deliver(link: FakeLink, from: FakeTransport, text: String) {
        if (link !in links) return
        if (link.a == from) link.b.emit(TransportEvent.Received(link.idAtB, text))
        else link.a.emit(TransportEvent.Received(link.idAtA, text))
    }

    private fun linkFor(device: FakeTransport, endpointId: String): FakeLink? =
        links.firstOrNull { (it.a == device && it.idAtA == endpointId) || (it.b == device && it.idAtB == endpointId) }

    private class FakeLink(val a: FakeTransport, val b: FakeTransport, val idAtA: String, val idAtB: String) {
        var acceptedA = false
        var acceptedB = false
        var connected = false
    }

    private class Held(val link: FakeLink, val from: FakeTransport, val text: String)
}

class FakeTransport internal constructor(private val network: FakeNetwork, val name: String) : Transport {
    private var listener: ((TransportEvent) -> Unit)? = null
    internal val endpoints = mutableMapOf<String, FakeTransport>()
    var advertising: EndpointInfo? = null
        private set
    var discovering = false
        private set
    var stopped = false
        private set

    internal fun emit(event: TransportEvent) {
        listener?.invoke(event)
    }

    override fun setListener(listener: ((TransportEvent) -> Unit)?) {
        this.listener = listener
    }

    /** Si no es null, anunciar y buscar fallan con este código de estado, como Nearby al rechazarlos. */
    var failWith: Int? = null

    /** Cuántas veces se empezó a anunciar o a buscar. */
    var starts = 0
        private set

    override fun startAdvertising(info: EndpointInfo) {
        starts++
        failWith?.let { emit(TransportEvent.Failure(TransportEvent.Operation.ADVERTISE, it)); return }
        advertising = info
        network.advertisingStarted(this)
    }

    override fun stopAdvertising() {
        advertising = null
    }

    override fun startDiscovery() {
        starts++
        failWith?.let { emit(TransportEvent.Failure(TransportEvent.Operation.DISCOVER, it)); return }
        discovering = true
        network.announceTo(this)
    }

    override fun stopDiscovery() {
        discovering = false
    }

    override fun requestConnection(endpointId: String, info: EndpointInfo) = network.request(this, endpointId, info)
    override fun acceptConnection(endpointId: String) = network.accept(this, endpointId)
    override fun rejectConnection(endpointId: String) = network.reject(this, endpointId)
    override fun send(endpointId: String, text: String) = network.send(this, endpointId, text)
    override fun disconnect(endpointId: String) = network.disconnect(this, endpointId)

    override fun stopAll() {
        stopped = true
        advertising = null
        discovering = false
        network.disconnectAll(this)
    }
}
