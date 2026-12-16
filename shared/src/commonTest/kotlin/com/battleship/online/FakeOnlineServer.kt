package com.battleship.online

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Realtime Database en memoria: un árbol compartido y un [OnlineBackend] por jugador, con lo que
 * importa a las salas y los torneos. Los avisos llegan después de la llamada, como con el SDK; lo
 * escrito sin conexión y los avisos esperan a que vuelva, y al perderla se cumple lo pedido con onDisconnect. Las
 * reglas de acceso no están (las prueba scripts/online-tests.sh), salvo lo que rechace [deny].
 */
class FakeOnlineServer(private val scope: CoroutineScope, private val now: () -> Long) {
    private val values = mutableMapOf<String, Any>()
    private val watches = mutableListOf<Watch>()
    private var pushes = 0

    /** Si el servidor rechaza esta escritura, por permisos. */
    var deny: (Map<String, Any?>) -> Boolean = { false }

    /** Cuánto tarda en llegar cada aviso, como en una red de verdad; además llegan de a uno ([GAP_MS]). */
    var latencyMs = 0L

    private class Watch(val path: String, var last: Any?, val owner: Player, val onChange: (DataNode) -> Unit)

    /** Un jugador. La misma cuenta en dos dispositivos son dos, con otro [device]. */
    fun player(uid: String, device: String = uid) = Player(uid, device)

    fun exists(path: String) = read(path) != null

    private fun read(path: String): Any? {
        values[path]?.let { return it }
        val below = values.keys.filter { it.startsWith("$path/") }.map { it.removePrefix("$path/").substringBefore('/') }
        return below.distinct().sorted().associateWith { read("$path/$it") }.ifEmpty { null }
    }

    private fun write(path: String, value: Any?) {
        values.keys.removeAll { it == path || it.startsWith("$path/") }
        when {
            value == SERVER_TIMESTAMP -> values[path] = now()
            value is Map<*, *> -> for ((key, child) in value) write("$path/$key", child)
            value != null -> values[path] = value
        }
    }

    private fun changed() {
        for (watch in watches) {
            val value = read(watch.path)
            if (value == watch.last || !watch.owner.listens(watch.path)) continue
            watch.last = value
            val wait = watch.owner.arrival()
            scope.launch {
                delay(wait)
                if (watch in watches) watch.onChange(DataNode(watch.path.substringAfterLast('/'), value))
            }
        }
    }

    inner class Player(uid: String, device: String) : OnlineDatabase, GameClock {
        val backend = OnlineBackend(this, { uid }, this)
        private val connectedPath = "$device$CONNECTED_PATH"
        private val onDisconnect = mutableSetOf<String>()
        private val waiting = mutableListOf<() -> Unit>()
        private var online = true
        private var lastArrival = 0L

        init {
            write(connectedPath, true)
        }

        fun listens(path: String) = online || path == connectedPath

        fun arrival(): Long {
            if (latencyMs == 0L) return 0
            lastArrival = maxOf(now() + latencyMs, lastArrival + GAP_MS)
            return lastArrival - now()
        }

        override fun now(): Long = this@FakeOnlineServer.now()
        override fun elapsed(): Long = now()

        override fun update(values: Map<String, Any?>, done: (DatabaseFailure?) -> Unit) {
            val send = {
                val denied = deny(values)
                if (!denied) for ((path, value) in values) write(path, value)
                changed()
                scope.launch { done(if (denied) DatabaseFailure("Permission denied", permissionDenied = true) else null) }
                Unit
            }
            if (online) send() else waiting += send
        }

        override fun set(path: String, value: Any?, done: (DatabaseFailure?) -> Unit) = update(mapOf(path to value), done)
        override fun push(path: String, value: Any?) = set("$path/${(++pushes).toString().padStart(8, '0')}", value)

        override fun watch(path: String, onCancelled: (DatabaseFailure) -> Unit, onChange: (DataNode) -> Unit): AutoCloseable {
            val watch = Watch(if (path == CONNECTED_PATH) connectedPath else path, NOTHING_YET, this, onChange)
            watches += watch
            changed()
            return AutoCloseable { watches -= watch }
        }

        override fun watchChildren(path: String, onAdded: (DataNode) -> Unit): AutoCloseable {
            val seen = mutableSetOf<String?>()
            return watch(path) { node -> for (child in node.children) if (seen.add(child.key)) onAdded(child) }
        }

        override fun removeOnDisconnect(path: String) {
            onDisconnect += path
        }

        override fun cancelOnDisconnect(path: String) {
            onDisconnect -= path
        }

        override fun goOffline() {
            online = false
            for (path in onDisconnect) write(path, null)
            onDisconnect.clear()
            write(connectedPath, false)
            changed()
        }

        override fun goOnline() {
            online = true
            write(connectedPath, true)
            for (send in waiting.toList()) send()
            waiting.clear()
            changed()
        }
    }

    private companion object {
        val NOTHING_YET = Any()
        const val GAP_MS = 5L
    }
}
