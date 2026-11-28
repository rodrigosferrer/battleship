package com.battleship.nearby

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import androidx.core.location.LocationManagerCompat

/** Lo que la persona tiene que encender para que Nearby pueda anunciar o buscar. */
enum class Radio { BLUETOOTH, WIFI, LOCATION }

/**
 * Estado de las radios del dispositivo. Un dispositivo sin Bluetooth o sin Wi‑Fi (por ejemplo un
 * emulador) no se bloquea por esa radio: Nearby intenta con los medios que haya.
 */
data class RadioState(
    val bluetoothPresent: Boolean,
    val bluetoothOn: Boolean,
    val wifiPresent: Boolean,
    val wifiOn: Boolean,
    val locationOn: Boolean,
) {
    /**
     * Las radios apagadas, en el orden en que se avisan. La ubicación del sistema solo cuenta
     * hasta Android 12 (API 32): ahí Nearby escanea con el permiso de ubicación, que no sirve con
     * la ubicación apagada. Desde Android 13 la app declara neverForLocation y no la necesita.
     */
    fun missing(sdk: Int): List<Radio> = buildList {
        if (bluetoothPresent && !bluetoothOn) add(Radio.BLUETOOTH)
        if (wifiPresent && !wifiOn) add(Radio.WIFI)
        if (sdk <= 32 && !locationOn) add(Radio.LOCATION)
    }

    companion object {
        fun read(context: Context): RadioState {
            val bluetooth = context.getSystemService(BluetoothManager::class.java)?.adapter
            val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
                .takeIf { context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI) }
            val location = context.getSystemService(LocationManager::class.java)
            return RadioState(
                bluetoothPresent = bluetooth != null,
                // Si el sistema no deja leerlo, no se bloquea: Nearby informará el error.
                bluetoothOn = runCatching { bluetooth?.isEnabled == true }.getOrDefault(true),
                wifiPresent = wifi != null,
                wifiOn = runCatching { wifi?.isWifiEnabled == true }.getOrDefault(true),
                locationOn = location == null || LocationManagerCompat.isLocationEnabled(location),
            )
        }
    }
}
