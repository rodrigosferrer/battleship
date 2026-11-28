package com.battleship.nearby

import android.content.Context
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
 * [Transport] sobre Nearby Connections (Google Play Services). Conexión punto a punto: un
 * anfitrión y un invitado. Los mensajes viajan como payloads de bytes con el texto en UTF-8.
 * Los callbacks de Nearby llegan en el hilo principal.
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
                client.rejectConnection(endpointId).ignoreFailure()
                return
            }
            emit(TransportEvent.ConnectionInitiated(endpointId, endpoint, info.authenticationDigits))
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            emit(
                if (result.status.statusCode == ConnectionsStatusCodes.STATUS_OK) TransportEvent.Connected(endpointId)
                else TransportEvent.ConnectionFailed(endpointId)
            )
        }

        override fun onDisconnected(endpointId: String) = emit(TransportEvent.Disconnected(endpointId))
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (info.serviceId != SERVICE_ID) return
            val endpoint = EndpointInfo.decode(info.endpointInfo) ?: return
            emit(TransportEvent.EndpointFound(endpointId, endpoint))
        }

        override fun onEndpointLost(endpointId: String) = emit(TransportEvent.EndpointLost(endpointId))
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            emit(TransportEvent.Received(endpointId, bytes.toString(Charsets.UTF_8)))
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    override fun setListener(listener: ((TransportEvent) -> Unit)?) {
        this.listener = listener
    }

    override fun startAdvertising(info: EndpointInfo) {
        val options = AdvertisingOptions.Builder().setStrategy(STRATEGY).build()
        client.startAdvertising(info.encode(), SERVICE_ID, lifecycle, options)
            .addOnFailureListener { error ->
                if (error.statusCode() != ConnectionsStatusCodes.STATUS_ALREADY_ADVERTISING) {
                    emit(TransportEvent.Failure(TransportEvent.Operation.ADVERTISE))
                }
            }
    }

    override fun stopAdvertising() = client.stopAdvertising()

    override fun startDiscovery() {
        val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
        client.startDiscovery(SERVICE_ID, discovery, options)
            .addOnFailureListener { error ->
                if (error.statusCode() != ConnectionsStatusCodes.STATUS_ALREADY_DISCOVERING) {
                    emit(TransportEvent.Failure(TransportEvent.Operation.DISCOVER))
                }
            }
    }

    override fun stopDiscovery() = client.stopDiscovery()

    override fun requestConnection(endpointId: String, info: EndpointInfo) {
        client.requestConnection(info.encode(), endpointId, lifecycle)
            .addOnFailureListener { error ->
                // Ya conectado o pedido en curso: el resultado llega por el callback de la conexión.
                when (error.statusCode()) {
                    ConnectionsStatusCodes.STATUS_ALREADY_CONNECTED_TO_ENDPOINT,
                    ConnectionsStatusCodes.STATUS_OUT_OF_ORDER_API_CALL -> Unit
                    else -> emit(TransportEvent.ConnectionFailed(endpointId))
                }
            }
    }

    override fun acceptConnection(endpointId: String) {
        client.acceptConnection(endpointId, payloads)
            .addOnFailureListener { emit(TransportEvent.ConnectionFailed(endpointId)) }
    }

    override fun rejectConnection(endpointId: String) {
        client.rejectConnection(endpointId).ignoreFailure()
    }

    override fun send(endpointId: String, text: String) {
        // Si falla, el mensaje queda en la bandeja de la sesión y se reenvía al reconectar.
        client.sendPayload(endpointId, Payload.fromBytes(text.toByteArray(Charsets.UTF_8))).ignoreFailure()
    }

    override fun disconnect(endpointId: String) = client.disconnectFromEndpoint(endpointId)

    override fun stopAll() {
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
    }

    private fun Exception.statusCode(): Int? = (this as? ApiException)?.statusCode

    private fun <T> Task<T>.ignoreFailure() {
        addOnFailureListener { }
    }

    private companion object {
        const val SERVICE_ID = "com.battleship.nearby"
        val STRATEGY: Strategy = Strategy.P2P_POINT_TO_POINT
    }
}
