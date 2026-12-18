@file:OptIn(ExperimentalWasmJsInterop::class)

package com.battleship

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
internal actual fun rememberShare(onCopied: (Boolean) -> Unit): (title: String, text: String) -> Unit =
    { title, text -> share(title, text, onCopied) }

private fun share(title: String, text: String, onCopied: (Boolean) -> Unit): Unit = js(
    """{
        var full = text + "\n" + location.origin + location.pathname;
        function copy() {
            if (!navigator.clipboard) onCopied(false);
            else navigator.clipboard.writeText(full).then(function () { onCopied(true); }, function () { onCopied(false); });
        }
        if (!navigator.share) copy();
        else navigator.share({ title: title, text: full }).catch(function (error) {
            // AbortError: la persona cerró el menú sin compartir.
            if (error.name !== "AbortError") copy();
        });
    }"""
)

@Composable
internal actual fun ApplyLanguage(language: Language) = setPageLanguage(language.tag)

/** Compose toma el idioma de `navigator` y lo vuelve a leer con el evento `languagechange`. */
fun setPageLanguage(tag: String): Unit = js(
    """{
        if (window.appLanguage === tag) return;
        window.appLanguage = tag;
        Object.defineProperty(navigator, "language", { configurable: true, get: function () { return window.appLanguage; } });
        Object.defineProperty(navigator, "languages", { configurable: true, get: function () { return [window.appLanguage]; } });
        document.documentElement.lang = tag;
        window.dispatchEvent(new Event("languagechange"));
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

@Composable
internal actual fun rememberReducedMotion(): Boolean {
    var reduced by remember { mutableStateOf(reducedMotion()) }
    DisposableEffect(Unit) {
        val stop = onReducedMotionChange { reduced = reducedMotion() }
        onDispose { stop() }
    }
    return reduced
}

private fun reducedMotion(): Boolean = js("matchMedia('(prefers-reduced-motion: reduce)').matches")

private fun onReducedMotionChange(listener: () -> Unit): () -> Unit = js(
    """{
        var query = matchMedia("(prefers-reduced-motion: reduce)");
        query.addEventListener("change", listener);
        return function () { query.removeEventListener("change", listener); };
    }"""
)

/** Una página no puede apagar los gestos del navegador. */
internal actual fun Modifier.noBackGesture(): Modifier = this

internal actual fun elapsedMs(): Long = now().toLong()

private fun now(): Double = js("performance.now()")

internal actual fun logWarning(tag: String, message: String, error: Throwable?) =
    warn("$tag: $message" + error?.let { " ($it)" }.orEmpty())

private fun warn(text: String): Unit = js("console.warn(text)")
