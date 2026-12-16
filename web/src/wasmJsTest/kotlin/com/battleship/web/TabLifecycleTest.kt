@file:OptIn(ExperimentalWasmJsInterop::class)

package com.battleship.web

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import androidx.lifecycle.Lifecycle.Event.ON_CREATE
import androidx.lifecycle.Lifecycle.Event.ON_PAUSE
import androidx.lifecycle.Lifecycle.Event.ON_RESUME
import androidx.lifecycle.Lifecycle.Event.ON_START
import androidx.lifecycle.Lifecycle.Event.ON_STOP
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.battleship.ui.remote.OnLifecycle
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest

class TabLifecycleTest {
    @AfterTest
    fun showTheRealTab() = restoreVisibility()

    /** La pantalla está dentro de la navegación, como las de la app, y recibe los cambios por ella. */
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun hidingAndShowingTheTabReachesAScreenOnceForEachChange() = runTest {
        setHidden(false)
        val tab = TabLifecycle()
        val events = mutableListOf<androidx.lifecycle.Lifecycle.Event>()
        val shown = CompletableDeferred<Unit>()
        addContainer("screen")
        ComposeViewport("screen") {
            CompositionLocalProvider(LocalLifecycleOwner provides tab) {
                NavHost(rememberNavController(), startDestination = "screen") {
                    composable("screen") {
                        OnLifecycle { event ->
                            events += event
                            if (event == ON_RESUME) shown.complete(Unit)
                        }
                    }
                }
            }
        }
        shown.await()
        assertEquals(listOf(ON_CREATE, ON_START, ON_RESUME), events)

        repeat(2) {
            events.clear()
            setHidden(true)
            assertEquals(listOf(ON_PAUSE, ON_STOP), events)
            events.clear()
            setHidden(false)
            assertEquals(listOf(ON_START, ON_RESUME), events)
        }

        events.clear()
        setHidden(false)
        assertEquals(emptyList(), events, "un aviso sin cambio no llega")
    }
}

private fun addContainer(id: String): Unit = js(
    """{
        var container = document.createElement("div");
        container.id = id;
        container.style.width = container.style.height = "100px";
        document.body.appendChild(container);
    }"""
)

/** Una prueba no puede ocultar su pestaña: cambia lo que dice el navegador y avisa como él. */
private fun setHidden(hidden: Boolean): Unit = js(
    """{
        Object.defineProperty(document, "visibilityState", {
            configurable: true, get: function () { return hidden ? "hidden" : "visible"; }
        });
        document.dispatchEvent(new Event("visibilitychange"));
    }"""
)

private fun restoreVisibility(): Unit = js("{ delete document.visibilityState; }")
