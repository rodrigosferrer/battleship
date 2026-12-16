@file:OptIn(ExperimentalWasmJsInterop::class)

package com.battleship

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) =
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = enabled, onBackCompleted = onBack)

/** El navegador no guarda capturas de la pestaña que se puedan evitar. */
@Composable
internal actual fun HideFromRecents() = Unit

@Composable
internal actual fun rememberShare(): (title: String, text: String) -> Unit = ::share

private fun share(title: String, text: String): Unit = js(
    """{
        if (navigator.share) navigator.share({ title: title, text: text }).catch(function () {});
        else if (navigator.clipboard) navigator.clipboard.writeText(text).catch(function () {});
    }"""
)

@Composable
internal actual fun rememberInternet(): Boolean {
    var internet by remember { mutableStateOf(onLine()) }
    DisposableEffect(Unit) {
        val stop = onConnectionChange { internet = onLine() }
        onDispose { stop() }
    }
    return internet
}

private fun onLine(): Boolean = js("navigator.onLine")

private fun onConnectionChange(listener: () -> Unit): () -> Unit = js(
    """{
        window.addEventListener("online", listener);
        window.addEventListener("offline", listener);
        return function () {
            window.removeEventListener("online", listener);
            window.removeEventListener("offline", listener);
        };
    }"""
)

internal actual fun elapsedMs(): Long = now().toLong()

private fun now(): Double = js("performance.now()")

internal actual fun logWarning(tag: String, message: String, error: Throwable?) =
    warn("$tag: $message" + error?.let { " ($it)" }.orEmpty())

private fun warn(text: String): Unit = js("console.warn(text)")
