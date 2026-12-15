package com.battleship.online

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout

/**
 * Realtime Database, sin depender del SDK de ninguna plataforma. Las rutas van desde la raíz
 * (`rooms/ABCDEF/guest`); escribir null borra. Los avisos llegan siempre después de que volvió la
 * llamada que los pidió, nunca adentro.
 */
interface OnlineDatabase {
    /** Escribe en varios lugares a la vez. [done] recibe la respuesta del servidor: null si aceptó. */
    fun update(values: Map<String, Any?>, done: (DatabaseFailure?) -> Unit = {})
    fun set(path: String, value: Any?, done: (DatabaseFailure?) -> Unit = {})

    /** Agrega [value] en [path] con una clave nueva, mayor que las anteriores de este cliente. */
    fun push(path: String, value: Any?)

    /** Avisa el valor actual de [path] y cada cambio, hasta cerrar lo devuelto o que el servidor lo corte. */
    fun watch(path: String, onCancelled: (DatabaseFailure) -> Unit = {}, onChange: (DataNode) -> Unit): AutoCloseable

    /** Avisa cada hijo de [path], los que ya están y los nuevos, en orden de clave. */
    fun watchChildren(path: String, onAdded: (DataNode) -> Unit): AutoCloseable

    /** Le pide al servidor que borre [path] cuando este dispositivo pierda la conexión. */
    fun removeOnDisconnect(path: String)
    fun cancelOnDisconnect(path: String)
    fun goOnline()
    fun goOffline()
}

/** El servidor rechazó la operación. */
class DatabaseFailure(val message: String, val permissionDenied: Boolean)

/** Un valor de la base: texto, número, booleano, un mapa con sus hijos o null si no existe. */
class DataNode(val key: String?, private val value: Any?) {
    val exists: Boolean get() = value != null
    val children: List<DataNode> get() = (value as? Map<*, *>).orEmpty().map { (key, child) -> DataNode(key as String, child) }
    val string: String? get() = value as? String
    val long: Long? get() = (value as? Number)?.toLong()
    val int: Int? get() = (value as? Number)?.toInt()
    val boolean: Boolean? get() = value as? Boolean

    fun child(name: String): DataNode = DataNode(name, (value as? Map<*, *>)?.get(name))
}

/** La hora del servidor, que la pone él al escribir. */
internal val SERVER_TIMESTAMP: Map<String, String> = mapOf(".sv" to "timestamp")

/** Si este dispositivo está conectado al servidor (booleano). */
internal const val CONNECTED_PATH = ".info/connected"

/** Escritura en varios lugares a la vez; devuelve el error del servidor o null. */
internal suspend fun OnlineDatabase.updateNow(values: Map<String, Any?>, timeoutMs: Long): DatabaseFailure? {
    val answer = CompletableDeferred<DatabaseFailure?>()
    update(values) { answer.complete(it) }
    return withTimeout(timeoutMs) { answer.await() }
}

/** Lectura única; null si no hay nada. Un rechazo del servidor es una [OnlineException] con su error. */
internal suspend fun OnlineDatabase.readNow(path: String, timeoutMs: Long): DataNode? {
    val answer = CompletableDeferred<Result<DataNode>>()
    val watch = watch(path, onCancelled = { answer.complete(Result.failure(OnlineException(it.message, it))) }) {
        answer.complete(Result.success(it))
    }
    val result = try {
        withTimeout(timeoutMs) { answer.await() }
    } finally {
        watch.close()
    }
    return result.getOrThrow().takeIf { it.exists }
}
