package com.battleship.nearby

import android.content.Context
import android.util.Log
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.google.android.gms.tasks.Task

/**
 * Registro de diagnóstico del modo dos dispositivos. Se lee con
 * `adb logcat -s BattleshipNearby NearbyConnections NearbyMediums` (las dos últimas etiquetas son
 * de Google Play Services y dicen qué medio falló y por qué).
 */
object NearbyLog {
    const val TAG = "BattleshipNearby"

    fun status(code: Int?): String =
        if (code == null) "sin código" else "$code ${ConnectionsStatusCodes.getStatusCodeString(code)}"

    fun i(message: String) {
        Log.i(TAG, message)
    }

    fun w(message: String, error: Throwable? = null) {
        Log.w(TAG, message, error)
    }
}

/**
 * [Transport] sobre Nearby Connections (Google Play Services). Conexión punto a punto: un
 * anfitrión y un invitado. Los mensajes viajan como payloads de bytes con el texto en UTF-8.
 * Los callbacks de Nearby llegan en el hilo principal. Todo lo que hace queda en [NearbyLog].
 */
class NearbyConnectionsTransport(context: Context) : Transport {
    private val client: ConnectionsClient = Nearby.getConnectionsClient(context.applicationContext)
    private var listener: ((TransportEvent) -> Unit)? = null

    private fun emit(event: TransportEvent) {
        listener?.invoke(event)
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            val endpoint = EndpointInfo.decode(info.endpointInfo)
            if (endpoint == null) {
                NearbyLog.w("Conexión iniciada por $endpointId con información ilegible: se rechaza")
                client.rejectConnection(endpointId).logFailure("rechazar $endpointId")
                return
            }
            NearbyLog.i(
                "Conexión iniciada con $endpointId (${endpoint.name}, ficha ${endpoint.token}, " +
                    "${if (info.isIncomingConnection) "entrante" else "saliente"})"
            )
            emit(TransportEvent.ConnectionInitiated(endpointId, endpoint, info.authenticationDigits))
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            val code = result.status.statusCode
            if (code == ConnectionsStatusCodes.STATUS_OK) {
                NearbyLog.i("Conectado con $endpointId")
                emit(TransportEvent.Connected(endpointId))
            } else {
                NearbyLog.w("Conexión con $endpointId no establecida: ${NearbyLog.status(code)}")
                emit(TransportEvent.ConnectionFailed(endpointId))
            }
        }

        override fun onDisconnected(endpointId: String) {
            NearbyLog.i("Desconectado de $endpointId")
            emit(TransportEvent.Disconnected(endpointId))
        }
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (info.serviceId != SERVICE_ID) {
                NearbyLog.i("Endpoint $endpointId descartado: otro serviceId (${info.serviceId})")
                return
            }
            val endpoint = EndpointInfo.decode(info.endpointInfo)
            if (endpoint == null) {
                NearbyLog.w("Endpoint $endpointId descartado: información ilegible")
                return
            }
            NearbyLog.i("Endpoint encontrado: $endpointId (${endpoint.name}, ficha ${endpoint.token})")
            emit(TransportEvent.EndpointFound(endpointId, endpoint))
        }

        override fun onEndpointLost(endpointId: String) {
            NearbyLog.i("Endpoint perdido: $endpointId")
            emit(TransportEvent.EndpointLost(endpointId))
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes()
            if (bytes == null) {
                NearbyLog.w("Payload de $endpointId descartado: no es de bytes (tipo ${payload.type})")
                return
            }
            emit(TransportEvent.Received(endpointId, bytes.toString(Charsets.UTF_8)))
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    override fun setListener(listener: ((TransportEvent) -> Unit)?) {
        this.listener = listener
    }

    override fun startAdvertising(info: EndpointInfo) {
        NearbyLog.i("Anuncio: empieza (${info.name}, ficha ${info.token}, $STRATEGY_NAME, $SERVICE_ID)")
        val options = AdvertisingOptions.Builder().setStrategy(STRATEGY).build()
        client.startAdvertising(info.encode(), SERVICE_ID, lifecycle, options)
            .addOnSuccessListener { NearbyLog.i("Anuncio: en curso (${NearbyLog.status(ConnectionsStatusCodes.STATUS_OK)})") }
            .addOnFailureListener { error ->
                val code = error.statusCode()
                if (code == ConnectionsStatusCodes.STATUS_ALREADY_ADVERTISING) {
                    NearbyLog.i("Anuncio: ya estaba en curso")
                } else {
                    NearbyLog.w("Anuncio: falló con ${NearbyLog.status(code)}", error)
                    emit(TransportEvent.Failure(TransportEvent.Operation.ADVERTISE, code))
                }
            }
    }

    override fun stopAdvertising() {
        NearbyLog.i("Anuncio: se detiene")
        client.stopAdvertising()
    }

    override fun startDiscovery() {
        NearbyLog.i("Búsqueda: empieza ($STRATEGY_NAME, $SERVICE_ID)")
        val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
        client.startDiscovery(SERVICE_ID, discovery, options)
            .addOnSuccessListener { NearbyLog.i("Búsqueda: en curso (${NearbyLog.status(ConnectionsStatusCodes.STATUS_OK)})") }
            .addOnFailureListener { error ->
                val code = error.statusCode()
                if (code == ConnectionsStatusCodes.STATUS_ALREADY_DISCOVERING) {
                    NearbyLog.i("Búsqueda: ya estaba en curso")
                } else {
                    NearbyLog.w("Búsqueda: falló con ${NearbyLog.status(code)}", error)
                    emit(TransportEvent.Failure(TransportEvent.Operation.DISCOVER, code))
                }
            }
    }

    override fun stopDiscovery() {
        NearbyLog.i("Búsqueda: se detiene")
        client.stopDiscovery()
    }

    override fun requestConnection(endpointId: String, info: EndpointInfo) {
        NearbyLog.i("Pedido de conexión a $endpointId")
        client.requestConnection(info.encode(), endpointId, lifecycle)
            .addOnFailureListener { error ->
                val code = error.statusCode()
                // Ya conectado o pedido en curso: el resultado llega por el callback de la conexión.
                when (code) {
                    ConnectionsStatusCodes.STATUS_ALREADY_CONNECTED_TO_ENDPOINT,
                    ConnectionsStatusCodes.STATUS_OUT_OF_ORDER_API_CALL ->
                        NearbyLog.i("Pedido de conexión a $endpointId: ${NearbyLog.status(code)}, se espera el resultado")
                    else -> {
                        NearbyLog.w("Pedido de conexión a $endpointId: falló con ${NearbyLog.status(code)}", error)
                        emit(TransportEvent.ConnectionFailed(endpointId))
                    }
                }
            }
    }

    override fun acceptConnection(endpointId: String) {
        NearbyLog.i("Conexión con $endpointId: aceptada por este dispositivo")
        client.acceptConnection(endpointId, payloads)
            .addOnFailureListener { error ->
                NearbyLog.w("Aceptar $endpointId: falló con ${NearbyLog.status(error.statusCode())}", error)
                emit(TransportEvent.ConnectionFailed(endpointId))
            }
    }

    override fun rejectConnection(endpointId: String) {
        NearbyLog.i("Conexión con $endpointId: rechazada por este dispositivo")
        client.rejectConnection(endpointId).logFailure("rechazar $endpointId")
    }

    override fun send(endpointId: String, text: String) {
        // Si falla, el mensaje queda en la bandeja de la sesión y se reenvía al reconectar.
        client.sendPayload(endpointId, Payload.fromBytes(text.toByteArray(Charsets.UTF_8)))
            .logFailure("enviar a $endpointId")
    }

    override fun disconnect(endpointId: String) {
        NearbyLog.i("Desconexión pedida de $endpointId")
        client.disconnectFromEndpoint(endpointId)
    }

    override fun stopAll() {
        NearbyLog.i("Se detiene todo (anuncio, búsqueda y conexiones)")
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
    }

    private fun Exception.statusCode(): Int? = (this as? ApiException)?.statusCode

    /** Un error que no cambia el flujo, pero queda en el registro. */
    private fun <T> Task<T>.logFailure(what: String) {
        addOnFailureListener { error -> NearbyLog.w("No se pudo $what: ${NearbyLog.status(error.statusCode())}", error) }
    }

    private companion object {
        const val SERVICE_ID = "com.battleship.nearby"
        val STRATEGY: Strategy = Strategy.P2P_POINT_TO_POINT
        const val STRATEGY_NAME = "P2P_POINT_TO_POINT"
    }
}
