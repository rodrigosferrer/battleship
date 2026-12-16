@file:OptIn(ExperimentalWasmJsInterop::class)

package com.battleship.web

import com.battleship.game.Storage

/**
 * [Storage] sobre localStorage, con las claves `battleship.<nombre>.<clave>`. Si el navegador no deja
 * guardar (cookies bloqueadas, espacio lleno), la app sigue y no recuerda nada al recargar.
 */
class BrowserStorage(name: String) : Storage {
    private val prefix = "battleship.$name."

    override fun readAll(): Map<String, String> {
        val keys = storedKeys().toList().map { it.toString() }.filter { it.startsWith(prefix) }
        return buildMap { for (key in keys) getItem(key)?.let { put(key.removePrefix(prefix), it) } }
    }

    override fun write(values: Map<String, String?>, sync: Boolean) {
        for ((key, value) in values) if (value == null) removeItem(prefix + key) else setItem(prefix + key, value)
    }
}

private fun storedKeys(): JsArray<JsString> =
    js("(function () { try { return Object.keys(localStorage); } catch (e) { return []; } })()")

private fun getItem(key: String): String? = js("localStorage.getItem(key)")

private fun setItem(key: String, value: String): Unit = js(
    """{
        try { localStorage.setItem(key, value); } catch (e) { console.warn("No se pudo guardar " + key + ": " + e); }
    }"""
)

private fun removeItem(key: String): Unit = js("{ try { localStorage.removeItem(key); } catch (e) {} }")
