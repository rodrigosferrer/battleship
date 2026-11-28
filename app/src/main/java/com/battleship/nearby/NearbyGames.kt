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
 * Permisos que pide Nearby Connections según la versión de Android; coinciden con el manifest.
 * - Android 8 a 11: ubicación (Bluetooth y Wi‑Fi escanean con ella).
 * - Android 12: los de Bluetooth y además la ubicación precisa, que Nearby necesita para Wi‑Fi.
 * - Android 13 a 16: Bluetooth y NEARBY_WIFI_DEVICES. Los dos escaneos declaran neverForLocation
 *   en el manifest, así que no hace falta la ubicación.
 * - Android 17 o más: además ACCESS_LOCAL_NETWORK, para que Nearby use la red Wi‑Fi local.
 */
object NearbyPermissions {
    val required: Array<String> get() = forSdk(Build.VERSION.SDK_INT).toTypedArray()

    fun forSdk(sdk: Int): List<String> {
        val bluetooth = listOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT,
        )
        val location = listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        return when {
            sdk >= 37 -> bluetooth + Manifest.permission.NEARBY_WIFI_DEVICES + Manifest.permission.ACCESS_LOCAL_NETWORK
            sdk >= 33 -> bluetooth + Manifest.permission.NEARBY_WIFI_DEVICES
            sdk >= 31 -> bluetooth + location
            else -> location
        }
    }

    /** Los permisos que faltan; sirve para registrar cuáles negó la persona. */
    fun missing(context: Context): List<String> = required.filter {
        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
    }

    fun granted(context: Context): Boolean = missing(context).isEmpty()
}
