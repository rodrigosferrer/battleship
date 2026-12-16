@file:OptIn(ExperimentalWasmJsInterop::class)

package com.battleship.web

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry

/**
 * La pestaña como la actividad de Android: oculta es segundo plano (ON_PAUSE y ON_STOP) y visible es
 * primer plano (ON_START y ON_RESUME). El ciclo de vida propio de Compose también pausa al perder
 * el foco; este no, para que una pestaña a la vista siga jugando al lado de otra ventana.
 */
class TabLifecycle : LifecycleOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry

    init {
        update()
        onVisibilityChange(::update)
    }

    private fun update() {
        registry.currentState = if (tabHidden()) Lifecycle.State.CREATED else Lifecycle.State.RESUMED
    }
}

private fun tabHidden(): Boolean = js("document.visibilityState === 'hidden'")

private fun onVisibilityChange(listener: () -> Unit): Unit = js("document.addEventListener('visibilitychange', listener)")
