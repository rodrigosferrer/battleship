package com.battleship.nearby

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Sesión del modo dos dispositivos. Vive a nivel de proceso para que la conexión sobreviva a la
 * recreación de la actividad; se cierra al salir del modo.
 */
object NearbyGames {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var session by mutableStateOf<NearbySession?>(null)
        private set

    fun open(context: Context, playerName: String): NearbySession =
        session ?: NearbySession(NearbyConnectionsTransport(context), scope, playerName).also { session = it }

    /** Avisa al rival si hace falta, deja de anunciar y buscar, y corta la conexión. */
    fun close() {
        session?.leave()
        session = null
    }

    /** Cierra la sesión actual y empieza otra en la sala (por ejemplo, al cancelar una partida creada). */
    fun restart(context: Context, playerName: String): NearbySession {
        close()
        return open(context, playerName)
    }

    fun playServicesAvailable(context: Context): Boolean =
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
}

/**
 * Permisos que pide Nearby Connections según la versión de Android. En Android 12 se pide
 * también la ubicación precisa: sin ella Nearby no puede usar Wi‑Fi para conectar.
 */
object NearbyPermissions {
    val required: Array<String>
        get() = when {
            Build.VERSION.SDK_INT >= 33 -> arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.NEARBY_WIFI_DEVICES,
            )
            Build.VERSION.SDK_INT >= 31 -> arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION,
            )
            else -> arrayOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION,
            )
        }

    fun granted(context: Context): Boolean = required.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
}
