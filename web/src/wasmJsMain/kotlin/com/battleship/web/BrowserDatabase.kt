@file:OptIn(ExperimentalWasmJsInterop::class)

package com.battleship.web

import com.battleship.online.DataNode
import com.battleship.online.DatabaseFailure
import com.battleship.online.OnlineDatabase
import kotlin.js.Promise
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

/**
 * [OnlineDatabase] sobre el SDK de Firebase para JavaScript. El SDK puede avisar un valor que ya
 * tiene adentro de la misma llamada que lo pide: [later] entrega cada aviso después, en orden.
 */
class BrowserDatabase(private val database: Database) : OnlineDatabase {
    private fun ref(path: String) = DatabaseSdk.ref(database, path)

    override fun update(values: Map<String, Any?>, done: (DatabaseFailure?) -> Unit) =
        answer(DatabaseSdk.update(DatabaseSdk.ref(database), checkNotNull(values.toJs())), done)

    override fun set(path: String, value: Any?, done: (DatabaseFailure?) -> Unit) =
        answer(DatabaseSdk.set(ref(path), value.toJs()), done)

    override fun push(path: String, value: Any?) = answer(DatabaseSdk.set(DatabaseSdk.push(ref(path)), value.toJs()))

    override fun watch(path: String, onCancelled: (DatabaseFailure) -> Unit, onChange: (DataNode) -> Unit): AutoCloseable =
        watching { open ->
            DatabaseSdk.onValue(
                ref(path),
                { value -> value.toNode().let { node -> later { if (open()) onChange(node) } } },
                { error -> later { if (open()) onCancelled(error.toFailure()) } },
            )
        }

    override fun watchChildren(path: String, onAdded: (DataNode) -> Unit): AutoCloseable = watching { open ->
        DatabaseSdk.onChildAdded(ref(path)) { value -> value.toNode().let { node -> later { if (open()) onAdded(node) } } }
    }

    override fun removeOnDisconnect(path: String) = answer(DatabaseSdk.onDisconnect(ref(path)).remove())

    override fun cancelOnDisconnect(path: String) = answer(DatabaseSdk.onDisconnect(ref(path)).cancel())

    override fun goOnline() = DatabaseSdk.goOnline(database)

    override fun goOffline() = DatabaseSdk.goOffline(database)

    /** Un aviso que ya estaba en camino al cerrar no se entrega. */
    private fun watching(start: (open: () -> Boolean) -> () -> Unit): AutoCloseable {
        var open = true
        val stop = start { open }
        return AutoCloseable {
            open = false
            stop()
        }
    }

    private fun answer(promise: Promise<JsAny?>, done: (DatabaseFailure?) -> Unit = {}) {
        settle(promise, { done(null) }, { done(it.toFailure()) })
    }
}

private fun JsAny.toFailure() = DatabaseFailure(errorMessage(this), errorCode(this).equals("PERMISSION_DENIED", ignoreCase = true))

private fun Any?.toJs(): JsAny? = parse(toJson().toString())

private fun Any?.toJson(): JsonElement = when (this) {
    null -> JsonNull
    is String -> JsonPrimitive(this)
    is Number -> JsonPrimitive(this)
    is Boolean -> JsonPrimitive(this)
    is Map<*, *> -> JsonObject(entries.associate { (key, value) -> key as String to value.toJson() })
    else -> error("La base no guarda ${this::class}")
}

private fun DataSnapshot.toNode() = DataNode(key, Json.parseToJsonElement(snapshotJson(this)).plain())

private fun JsonElement.plain(): Any? = when (this) {
    JsonNull -> null
    is JsonObject -> mapValues { it.value.plain() }
    is JsonPrimitive -> if (isString) content else booleanOrNull ?: longOrNull ?: content.toDouble()
    is JsonArray -> error("snapshotJson no da listas")
}

private fun later(block: () -> Unit): Unit = js("queueMicrotask(block)")

private fun parse(json: String): JsAny? = js("JSON.parse(json)")

/** Hijo por hijo: `val()` convierte en lista un mapa con claves 0, 1, 2… y pierde las claves. */
private fun snapshotJson(snapshot: DataSnapshot): String = js(
    """{
        function plain(node) {
            if (!node.hasChildren()) return node.val();
            var value = {};
            node.forEach(function (child) { value[child.key] = plain(child); });
            return value;
        }
        return JSON.stringify(plain(snapshot));
    }"""
)

private fun settle(promise: Promise<JsAny?>, onDone: () -> Unit, onError: (JsAny) -> Unit): Unit =
    js("{ promise.then(function () { onDone(); }, onError); }")

internal fun errorCode(error: JsAny): String = js("String(error.code)")

internal fun errorMessage(error: JsAny): String = js("String(error.message)")
