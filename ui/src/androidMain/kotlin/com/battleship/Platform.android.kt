package com.battleship

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) =
    androidx.activity.compose.BackHandler(enabled, onBack)

@Composable
internal actual fun HideFromRecents() {
    val activity = LocalContext.current as? Activity ?: return
    DisposableEffect(activity) {
        if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(false)
        else activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(true)
            else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

@Composable
internal actual fun rememberShare(onCopied: (Boolean) -> Unit): (title: String, text: String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { title, text ->
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(send, title))
        }
    }
}

@Composable
internal actual fun ApplyLanguage(language: Language) {
    // Android vuelve a poner el idioma del teléfono en cada cambio de configuración: leerla acá
    // recompone y lo corrige antes de que se lean los textos.
    LocalConfiguration.current
    Locale.setDefault(Locale.forLanguageTag(language.tag))
}

@Composable
internal actual fun rememberInternet(): Boolean {
    val context = LocalContext.current
    var internet by remember { mutableStateOf(hasInternet(context)) }
    DisposableEffect(context) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                internet = hasInternet(context)
            }

            override fun onLost(network: Network) {
                internet = hasInternet(context)
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                internet = hasInternet(context)
            }
        }
        runCatching { manager?.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { manager?.unregisterNetworkCallback(callback) } }
    }
    return internet
}

private fun hasInternet(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/** «Quitar animaciones» pone en 0 la escala de las animaciones. */
@Composable
internal actual fun rememberReducedMotion(): Boolean = !ValueAnimator.areAnimatorsEnabled()

internal actual fun Modifier.noBackGesture(): Modifier = systemGestureExclusion()

internal actual fun elapsedMs(): Long = SystemClock.elapsedRealtime()

internal actual fun logWarning(tag: String, message: String, error: Throwable?) {
    Log.w(tag, message, error)
}
