package com.battleship.online

import com.battleship.engine.GameConfig
import com.battleship.nearby.Role
import kotlin.random.Random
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

    /** La cuenta ya está en esa sala, desde otro dispositivo. */
    data object AlreadyIn : JoinResult

    /** No hay sala activa con ese código (nunca existió, se borró o tiene más de 24 horas). */
    data object NotFound : JoinResult
}

/** El servidor no respondió o rechazó la operación. */
class OnlineException(message: String, val error: DatabaseFailure? = null) : Exception(message)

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
    private val backend: OnlineBackend,
    private val newCode: () -> String = { RoomCode.random(Random.Default) },
    private val timeoutMs: Long = 15_000,
) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun uid(): String = backend.uid() ?: throw OnlineException("Sin sesión")

    /** Crea una sala con [config] y devuelve su código, único entre las salas activas. */
    suspend fun create(config: GameConfig, attempts: Int = 8): Room {
        val uid = uid()
        repeat(attempts) {
            val code = newCode()
            val room = mapOf(
                "host" to uid,
                "createdAt" to SERVER_TIMESTAMP,
                "config" to json.encodeToString(GameConfig.serializer(), config),
            )
            val index = mapOf("host" to uid, "createdAt" to SERVER_TIMESTAMP, "full" to false)
            val error = update(mapOf("rooms/$code" to room, "codes/$code" to index))
            when {
                error == null -> return Room(code, Role.HOST, uid, null, config)
                // Hay una sala activa con ese código: se prueba otro.
                error.permissionDenied -> Unit
                else -> throw OnlineException("No se pudo crear la sala: ${error.message}", error)
            }
        }
        throw OnlineException("No se encontró un código libre")
    }

    /**
     * Se une a la sala [input] (lo que escribió la persona); un jugador de la sala vuelve a entrar. Con
     * [device] solo vuelve si entró desde este dispositivo ([OnlineMatchStore.lastRoom]); si no, la
     * respuesta es [JoinResult.AlreadyIn]: un segundo dispositivo con la misma cuenta cortaría la partida
     * del primero. La sala no alcanza para saberlo: con la app del primero en segundo plano se ve igual
     * que si se hubiera cerrado.
     */
    suspend fun join(input: String, device: OnlineMatchStore? = null): JoinResult {
        val uid = uid()
        val code = RoomCode.normalize(input) ?: return JoinResult.NotFound
        val index = read("codes/$code") ?: return JoinResult.NotFound
        val host = index.child("host").string ?: return JoinResult.NotFound
        val createdAt = index.child("createdAt").long ?: return JoinResult.NotFound
        if (createdAt < serverNow() - MAX_AGE_MS) return JoinResult.NotFound
        if (host == uid || index.child("full").boolean == true) {
            // Puede ser la propia sala (volver a entrar); si no, está llena.
            val mine = readRoom(code, uid) ?: return JoinResult.Full
            return if (device != null && device.lastRoom != code) JoinResult.AlreadyIn else JoinResult.Joined(mine)
        }
        // Antes de escribir: si la respuesta se pierde, este dispositivo igual puede volver a entrar.
        device?.entering(code)
        val error = update(mapOf("rooms/$code/guest" to uid, "codes/$code/full" to true))
        if (error == null) return readRoom(code, uid)?.let { JoinResult.Joined(it) } ?: JoinResult.NotFound
        if (!error.permissionDenied) throw OnlineException("No se pudo entrar: ${error.message}", error)
        // Otro llegó primero, o la sala se borró mientras tanto.
        val again = read("codes/$code")
        return if (again?.child("host")?.exists == true) JoinResult.Full else JoinResult.NotFound
    }

    /** La sala [code], si todavía existe y este usuario es uno de sus jugadores (para retomar). */
    suspend fun fetch(code: String): Room? = readRoom(code, uid())

    /**
     * Si alguno de sus jugadores está conectado a la sala [code]. Da false si la sala no existe o esta
     * cuenta no es de sus jugadores.
     */
    suspend fun occupied(code: String): Boolean = try {
        read("rooms/$code/presence")?.children.orEmpty().any { it.boolean == true }
    } catch (e: OnlineException) {
        if (e.error?.permissionDenied == true) false else throw e
    }

    /** Borra la sala (al salir o terminar). Si ya no existe, no hace nada. */
    suspend fun delete(code: String) {
        val error = update(mapOf("rooms/$code" to null, "codes/$code" to null))
        if (error != null && !error.permissionDenied) {
            throw OnlineException("No se pudo borrar la sala: ${error.message}", error)
        }
    }

    private suspend fun readRoom(code: String, uid: String): Room? {
        val snapshot = try {
            read("rooms/$code")
        } catch (e: OnlineException) {
            if (e.error?.permissionDenied == true) return null else throw e
        } ?: return null
        val host = snapshot.child("host").string ?: return null
        val guest = snapshot.child("guest").string
        val role = when (uid) {
            host -> Role.HOST
            guest -> Role.GUEST
            else -> return null
        }
        val config = snapshot.child("config").string
            ?.let { runCatching { json.decodeFromString(GameConfig.serializer(), it) }.getOrNull() }
            ?: return null
        return Room(code, role, host, guest, config)
    }

    private suspend fun serverNow(): Long {
        val offset = read(".info/serverTimeOffset")?.long ?: 0L
        return backend.clock.now() + offset
    }

    private suspend fun update(values: Map<String, Any?>): DatabaseFailure? = backend.database.updateNow(values, timeoutMs)

    private suspend fun read(path: String): DataNode? = backend.database.readNow(path, timeoutMs)

    companion object {
        /** Una sala que nadie borró deja de existir a las 24 horas (y su código se puede reusar). */
        const val MAX_AGE_MS = 24L * 60 * 60 * 1000
    }
}
