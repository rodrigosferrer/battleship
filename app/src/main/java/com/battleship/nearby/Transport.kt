package com.battleship.nearby

/**
 * Lo que un dispositivo anuncia o envía al pedir conexión: el nombre del jugador y la ficha de la
 * sala. La ficha identifica la partida para reconectar sin volver a verificar el código, porque
 * Nearby asigna un `endpointId` nuevo en cada conexión.
 */
data class EndpointInfo(val name: String, val token: String) {
    fun encode(): ByteArray = "$token$SEPARATOR$name".toByteArray(Charsets.UTF_8)

    companion object {
        private const val SEPARATOR = '|'

        fun decode(bytes: ByteArray?): EndpointInfo? {
            val text = bytes?.toString(Charsets.UTF_8) ?: return null
            val split = text.indexOf(SEPARATOR)
            if (split <= 0) return null
            return EndpointInfo(name = text.substring(split + 1), token = text.substring(0, split))
        }
    }
}

/** Avisos del transporte. Llegan en cualquier hilo; la sesión los procesa en orden en el suyo. */
sealed interface TransportEvent {
    data class EndpointFound(val endpointId: String, val info: EndpointInfo) : TransportEvent
    data class EndpointLost(val endpointId: String) : TransportEvent

    /** Alguien pidió conectarse (o aceptó nuestro pedido): ambos ven el mismo [code]. */
    data class ConnectionInitiated(val endpointId: String, val info: EndpointInfo, val code: String) : TransportEvent

    /** Los dos lados aceptaron. */
    data class Connected(val endpointId: String) : TransportEvent

    /** El otro lado rechazó o la conexión no se pudo establecer. */
    data class ConnectionFailed(val endpointId: String) : TransportEvent
    data class Disconnected(val endpointId: String) : TransportEvent
    data class Received(val endpointId: String, val text: String) : TransportEvent

    /**
     * No se pudo anunciar o buscar (Bluetooth apagado, permisos revocados, etc.). [statusCode] es el
     * código de estado de Nearby (`ConnectionsStatusCodes`), o null si el error no trajo ninguno.
     */
    data class Failure(val operation: Operation, val statusCode: Int? = null) : TransportEvent

    enum class Operation { ADVERTISE, DISCOVER }
}

/**
 * Conexión entre dos dispositivos. La implementación real es [NearbyConnectionsTransport]; los
 * tests usan una falsa en memoria que conecta dos sesiones dentro del mismo proceso.
 */
interface Transport {
    fun setListener(listener: ((TransportEvent) -> Unit)?)
    fun startAdvertising(info: EndpointInfo)
    fun stopAdvertising()
    fun startDiscovery()
    fun stopDiscovery()
    fun requestConnection(endpointId: String, info: EndpointInfo)
    fun acceptConnection(endpointId: String)
    fun rejectConnection(endpointId: String)
    fun send(endpointId: String, text: String)
    fun disconnect(endpointId: String)

    /** Deja de anunciar y de buscar, y corta toda conexión. */
    fun stopAll()
}
