package com.battleship.web

import com.battleship.online.DataNode
import com.battleship.online.DatabaseFailure
import com.battleship.online.GameClock
import com.battleship.online.OnlineBackend
import com.battleship.online.OnlineDatabase
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * La base de datos en línea en memoria, con lo que hace falta para mostrar las pantallas: un árbol
 * común y un [OnlineBackend] por jugador. La de las pruebas de `:shared`, más completa, no se ve desde acá.
 */
internal class FakeServer(private val scope: CoroutineScope) {
    private val values = mutableMapOf<String, Any>()
    private val watches = mutableListOf<Watch>()
    private var players = 0
    private var pushes = 0

    private class Watch(val path: String, var last: Any?, val player: Connection, val onChange: (DataNode) -> Unit)

    fun backend(uid: String): OnlineBackend = Connection("device${++players}/connected").let { OnlineBackend(it, { uid }, it) }

    private fun read(path: String): Any? = values[path] ?: values.keys.filter { it.startsWith("$path/") }
        .map { it.removePrefix("$path/").substringBefore('/') }.distinct().sorted()
        .associateWith { read("$path/$it") }.ifEmpty { null }

    private fun write(path: String, value: Any?) {
        values.keys.removeAll { it == path || it.startsWith("$path/") }
        when {
            value == mapOf(".sv" to "timestamp") -> values[path] = Clock.System.now().toEpochMilliseconds()
            value is Map<*, *> -> for ((key, child) in value) write("$path/$key", child)
            value != null -> values[path] = value
        }
    }

    private fun changed() {
        for (watch in watches) {
            val value = read(watch.path)
            if (value == watch.last || !(watch.player.online || watch.path == watch.player.connected)) continue
            watch.last = value
            scope.launch { if (watch in watches) watch.onChange(DataNode(watch.path.substringAfterLast('/'), value)) }
        }
    }

    private inner class Connection(val connected: String) : OnlineDatabase, GameClock {
        private val onDisconnect = mutableSetOf<String>()
        private val waiting = mutableListOf<() -> Unit>()
        var online = true

        init { write(connected, true) }

        override fun now() = Clock.System.now().toEpochMilliseconds()
        override fun elapsed() = now()

        override fun update(values: Map<String, Any?>, done: (DatabaseFailure?) -> Unit) {
            val send = {
                for ((path, value) in values) write(path, value)
                changed()
                scope.launch { done(null) }
                Unit
            }
            if (online) send() else waiting += send
        }

        override fun set(path: String, value: Any?, done: (DatabaseFailure?) -> Unit) = update(mapOf(path to value), done)
        override fun push(path: String, value: Any?) = set("$path/${(++pushes).toString().padStart(8, '0')}", value)

        override fun watch(path: String, onCancelled: (DatabaseFailure) -> Unit, onChange: (DataNode) -> Unit): AutoCloseable {
            val watch = Watch(if (path == ".info/connected") connected else path, Unit, this, onChange)
            watches += watch
            changed()
            return AutoCloseable { watches -= watch }
        }

        override fun watchChildren(path: String, onAdded: (DataNode) -> Unit): AutoCloseable {
            val seen = mutableSetOf<String?>()
            return watch(path) { node -> for (child in node.children) if (seen.add(child.key)) onAdded(child) }
        }

        override fun removeOnDisconnect(path: String) { onDisconnect += path }
        override fun cancelOnDisconnect(path: String) { onDisconnect -= path }

        override fun goOffline() {
            online = false
            for (path in onDisconnect) write(path, null)
            onDisconnect.clear()
            write(connected, false)
            changed()
        }

        override fun goOnline() {
            online = true
            write(connected, true)
            waiting.forEach { it() }
            waiting.clear()
            changed()
        }
    }
}
