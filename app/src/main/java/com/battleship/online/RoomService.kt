package com.battleship.online

import com.battleship.engine.GameConfig
import com.battleship.nearby.Role
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlin.coroutines.resume
import kotlin.random.Random
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json

/**
 * Una sala: dos jugadores, [Role.HOST] el que la creó y [Role.GUEST] el primero que se unió.
 * [guestUid] es null mientras el anfitrión espera.
 */
data class Room(val code: String, val role: Role, val hostUid: String, val guestUid: String?, val config: GameConfig) {
    val myUid: String get() = if (role == Role.HOST) hostUid else checkNotNull(guestUid)
}

sealed interface JoinResult {
    data class Joined(val room: Room) : JoinResult

    /** La sala ya tiene dos jugadores. */
    data object Full : JoinResult

    /** No hay sala activa con ese código (nunca existió, se borró o tiene más de 24 horas). */
    data object NotFound : JoinResult
}

/** El servidor no respondió o rechazó la operación. */
class OnlineException(message: String, val error: DatabaseError? = null) : Exception(message)

/**
 * Salas sobre Realtime Database. Cada sala vive en dos lugares que se escriben juntos:
 *
 * - `rooms/{código}`: `host`, `guest`, `createdAt`, `config` (las reglas, en JSON) y debajo
 *   `players`, `presence` y `messages` ([RoomTransport]). Solo la leen y escriben sus jugadores.
 * - `codes/{código}`: `host`, `createdAt` y `full`. Lo lee cualquiera con sesión, para que quien
 *   quiere unirse sepa si la sala existe o está llena sin poder leer la sala.
 *
 * Las reglas (database.rules.json) hacen cumplir lo importante en el servidor: un código solo se
 * crea si no hay sala o la que hay tiene más de 24 horas, el segundo jugador entra una sola vez y
 * nadie más. El cliente solo interpreta las respuestas.
 */
class RoomService(
    private val database: FirebaseDatabase,
    private val auth: FirebaseAuth,
    private val newCode: () -> String = { RoomCode.random(Random.Default) },
    private val timeoutMs: Long = 15_000,
) {
    private val root: DatabaseReference get() = database.reference
    private val json = Json { ignoreUnknownKeys = true }

    private fun uid(): String = auth.currentUser?.uid ?: throw OnlineException("Sin sesión")

    /** Crea una sala con [config] y devuelve su código, único entre las salas activas. */
    suspend fun create(config: GameConfig, attempts: Int = 8): Room {
        val uid = uid()
        repeat(attempts) {
            val code = newCode()
            val room = mapOf(
                "host" to uid,
                "createdAt" to ServerValue.TIMESTAMP,
                "config" to json.encodeToString(GameConfig.serializer(), config),
            )
            val index = mapOf("host" to uid, "createdAt" to ServerValue.TIMESTAMP, "full" to false)
            val error = update(mapOf("rooms/$code" to room, "codes/$code" to index))
            when {
                error == null -> return Room(code, Role.HOST, uid, null, config)
                // Hay una sala activa con ese código: se prueba otro.
                error.code == DatabaseError.PERMISSION_DENIED -> Unit
                else -> throw OnlineException("No se pudo crear la sala: ${error.message}", error)
            }
        }
        throw OnlineException("No se encontró un código libre")
    }

    /** Se une a la sala [input] (lo que escribió la persona). */
    suspend fun join(input: String): JoinResult {
        val uid = uid()
        val code = RoomCode.normalize(input) ?: return JoinResult.NotFound
        val index = read(root.child("codes").child(code)) ?: return JoinResult.NotFound
        val host = index.child("host").getValue(String::class.java) ?: return JoinResult.NotFound
        val createdAt = index.child("createdAt").getValue(Long::class.java) ?: return JoinResult.NotFound
        if (createdAt < serverNow() - MAX_AGE_MS) return JoinResult.NotFound
        if (host == uid || index.child("full").getValue(Boolean::class.java) == true) {
            // Puede ser la propia sala (volver a entrar); si no, está llena.
            return readRoom(code, uid)?.let { JoinResult.Joined(it) } ?: JoinResult.Full
        }
        val error = update(mapOf("rooms/$code/guest" to uid, "codes/$code/full" to true))
        if (error == null) return readRoom(code, uid)?.let { JoinResult.Joined(it) } ?: JoinResult.NotFound
        if (error.code != DatabaseError.PERMISSION_DENIED) throw OnlineException("No se pudo entrar: ${error.message}", error)
        // Otro llegó primero, o la sala se borró mientras tanto.
        val again = read(root.child("codes").child(code))
        return if (again?.child("host")?.exists() == true) JoinResult.Full else JoinResult.NotFound
    }

    /** La sala [code], si todavía existe y este usuario es uno de sus jugadores (para retomar). */
    suspend fun fetch(code: String): Room? = readRoom(code, uid())

    /** Borra la sala (al salir o terminar). Si ya no existe, no hace nada. */
    suspend fun delete(code: String) {
        val error = update(mapOf("rooms/$code" to null, "codes/$code" to null))
        if (error != null && error.code != DatabaseError.PERMISSION_DENIED) {
            throw OnlineException("No se pudo borrar la sala: ${error.message}", error)
        }
    }

    private suspend fun readRoom(code: String, uid: String): Room? {
        val snapshot = try {
            read(root.child("rooms").child(code))
        } catch (e: OnlineException) {
            if (e.error?.code == DatabaseError.PERMISSION_DENIED) return null else throw e
        } ?: return null
        val host = snapshot.child("host").getValue(String::class.java) ?: return null
        val guest = snapshot.child("guest").getValue(String::class.java)
        val role = when (uid) {
            host -> Role.HOST
            guest -> Role.GUEST
            else -> return null
        }
        val config = snapshot.child("config").getValue(String::class.java)
            ?.let { runCatching { json.decodeFromString(GameConfig.serializer(), it) }.getOrNull() }
            ?: return null
        return Room(code, role, host, guest, config)
    }

    private suspend fun serverNow(): Long {
        val offset = read(database.getReference(".info/serverTimeOffset"))?.getValue(Long::class.java) ?: 0L
        return System.currentTimeMillis() + offset
    }

    /** Escritura en varios lugares a la vez; devuelve el error del servidor o null. */
    private suspend fun update(values: Map<String, Any?>): DatabaseError? = withTimeout(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            root.updateChildren(values) { error, _ -> if (cont.isActive) cont.resume(error) }
        }
    }

    /**
     * Lectura única desde el servidor. Se usa un listener y no `get()` para recibir el error de
     * permisos como [DatabaseError].
     */
    private suspend fun read(ref: DatabaseReference): DataSnapshot? {
        val result = withTimeout(timeoutMs) {
            suspendCancellableCoroutine<Result<DataSnapshot>> { cont ->
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        if (cont.isActive) cont.resume(Result.success(snapshot))
                    }

                    override fun onCancelled(error: DatabaseError) {
                        if (cont.isActive) cont.resume(Result.failure(OnlineException(error.message, error)))
                    }
                }
                ref.addListenerForSingleValueEvent(listener)
                cont.invokeOnCancellation { ref.removeEventListener(listener) }
            }
        }
        return result.getOrThrow().takeIf { it.exists() }
    }

    companion object {
        /** Una sala que nadie borró deja de existir a las 24 horas (y su código se puede reusar). */
        const val MAX_AGE_MS = 24L * 60 * 60 * 1000
    }
}
