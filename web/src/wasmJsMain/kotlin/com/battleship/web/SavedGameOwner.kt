@file:OptIn(ExperimentalWasmJsInterop::class)

package com.battleship.web

import kotlin.js.Promise
import kotlinx.coroutines.await

/**
 * Deja que una sola pestaña sea dueña de una partida guardada. El almacenamiento del navegador es
 * uno para todas las pestañas: sin esto, dos pestañas pisarían la misma partida.
 *
 * Un modo llama a [own] antes de leer o escribir su partida y, si da false, avisa que la partida está
 * abierta en otra pestaña. La pestaña es dueña hasta que se cierra o se recarga: lo libera el
 * navegador (Web Locks), también si la pestaña se cuelga.
 *
 * Web Locks solo existe en https y en localhost. En otra dirección [own] siempre da true y lo avisa
 * en la consola.
 */
class SavedGameOwner(private val locks: JsAny? = webLocks()) {
    private val owned = mutableSetOf<String>()

    /** Toma la partida [game] si ninguna otra pestaña la tiene. Da true si esta pestaña es la dueña. */
    suspend fun own(game: String): Boolean {
        if (game in owned) return true
        if (locks == null) {
            warn("Web Locks no está disponible: otra pestaña puede abrir la partida $game")
            return true
        }
        if (request(locks, lockName(game)).await<JsBoolean>().toBoolean()) owned += game
        return game in owned
    }

    /** Si otra pestaña es la dueña de la partida [game]. No la toma. */
    suspend fun takenByAnotherTab(game: String): Boolean =
        game !in owned && locks != null && held(locks, lockName(game)).await<JsBoolean>().toBoolean()

    private fun lockName(game: String) = "battleship.$game"
}

private fun webLocks(): JsAny? = js("navigator.locks || null")

private fun warn(text: String): Unit = js("console.warn(text)")

/** El candado se suelta cuando termina la promesa que devuelve la función: acá, nunca. */
private fun request(locks: JsAny, name: String): Promise<JsBoolean> = js(
    """new Promise(function (resolve, reject) {
        locks.request(name, { ifAvailable: true }, function (lock) {
            resolve(lock !== null);
            return lock ? new Promise(function () {}) : undefined;
        }).catch(reject);
    })"""
)

private fun held(locks: JsAny, name: String): Promise<JsBoolean> = js(
    """locks.query().then(function (state) {
        return state.held.some(function (lock) { return lock.name === name; });
    })"""
)
