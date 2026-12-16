@file:OptIn(ExperimentalWasmJsInterop::class)

package com.battleship.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.navigationevent.NavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner

/** El «atrás» del navegador hace lo mismo que el de Android; en el menú, sale del sitio. */
@Composable
fun BrowserBack() {
    val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
    DisposableEffect(dispatcher) {
        val input = BrowserBackInput()
        dispatcher.addInput(input)
        onDispose { dispatcher.removeInput(input) }
    }
}

/**
 * Mientras la app tiene a dónde volver, deja [GUARDS] entradas de más en el historial; cada «atrás»
 * gasta una y la app vuelve una pantalla. Son varias porque Chrome saltea una entrada que se agregó
 * sin un toque de la persona, y entre dos «atrás» seguidos no hay ninguno. La cantidad cubre las
 * pantallas que se pueden tener abiertas una sobre otra.
 */
private class BrowserBackInput : NavigationEventInput() {
    private var canGoBack = false
    private var removingGuards = false

    /** La entrada actual: 0 es la de la página, y las de arriba son de más. */
    private var level = historyLevel()

    private val stopListening = onHistory(onPop = ::onPop, onTouch = ::sync)

    override fun onAdded(dispatcher: androidx.navigationevent.NavigationEventDispatcher) = sync()

    override fun onRemoved() = stopListening()

    override fun onHasEnabledHandlersChanged(hasEnabledHandlers: Boolean) {
        canGoBack = hasEnabledHandlers
        sync()
    }

    private fun onPop() {
        val previous = level
        level = historyLevel()
        if (removingGuards) removingGuards = false
        else if (level < previous && canGoBack) dispatchOnBackCompleted()
        sync()
    }

    private fun sync() {
        if (removingGuards) return
        if (canGoBack) while (level < GUARDS) pushLevel(++level)
        else if (level > 0) {
            removingGuards = true
            goBack(level)
        }
    }

    private companion object {
        const val GUARDS = 4
    }
}

private fun historyLevel(): Int = js("(history.state && history.state.battleshipLevel) || 0")

private fun pushLevel(level: Int): Unit = js("history.pushState({ battleshipLevel: level }, '')")

private fun goBack(levels: Int): Unit = js("history.go(-levels)")

private fun onHistory(onPop: () -> Unit, onTouch: () -> Unit): () -> Unit = js(
    """{
        var pop = function () { onPop(); };
        var touch = function () { onTouch(); };
        window.addEventListener("popstate", pop);
        window.addEventListener("pointerup", touch);
        return function () {
            window.removeEventListener("popstate", pop);
            window.removeEventListener("pointerup", touch);
        };
    }"""
)
