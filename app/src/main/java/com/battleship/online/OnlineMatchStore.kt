package com.battleship.online

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.battleship.engine.GameConfig
import com.battleship.nearby.Role
import com.battleship.nearby.SessionSnapshot
import com.battleship.nearby.SnapshotCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/**
 * La partida en línea guardada en el dispositivo: la sala y la [SessionSnapshot]. [aliveAt] (reloj
 * de pared, ms) es la última vez que la app estaba al frente con la partida abierta: desde ahí el
 * otro empezó a contar su espera de reconexión.
 */
@Serializable
data class SavedOnlineMatch(
    val code: String,
    val role: Role,
    val hostUid: String,
    val guestUid: String?,
    val config: GameConfig,
    val snapshot: SessionSnapshot,
    val aliveAt: Long,
) {
    val room: Room get() = Room(code, role, hostUid, guestUid, config)
    val myUid: String? get() = if (role == Role.HOST) hostUid else guestUid
    val rivalName: String get() = snapshot.rivalName.orEmpty()
}

sealed interface ResumeStatus {
    /** Se puede volver: al otro le quedan [remainingMs] de espera. */
    data class Resumable(val remainingMs: Long) : ResumeStatus

    /** Pasó el plazo: el otro ya dejó de esperar. */
    data object Expired : ResumeStatus
}

/** Si todavía se puede volver a [saved] en [nowMs] con un plazo de [windowMs]. */
fun resumeStatus(saved: SavedOnlineMatch, nowMs: Long, windowMs: Long = ONLINE_RECONNECT_WINDOW_MS): ResumeStatus {
    val remaining = windowMs - (nowMs - saved.aliveAt)
    return if (remaining > 0 && remaining <= windowMs) ResumeStatus.Resumable(remaining) else ResumeStatus.Expired
}

/** Texto de [SavedOnlineMatch]. Leer nunca lanza: lo roto o inválido da null. */
object OnlineMatchCodec {
    fun encode(saved: SavedOnlineMatch): String = SnapshotCodec.json.encodeToString(SavedOnlineMatch.serializer(), saved)

    fun decode(text: String): SavedOnlineMatch? {
        val saved = try {
            SnapshotCodec.json.decodeFromString(SavedOnlineMatch.serializer(), text)
        } catch (e: SerializationException) {
            return null
        } catch (e: IllegalArgumentException) {
            return null
        }
        // La instantánea se vuelve a validar con las reglas del motor.
        val snapshot = SnapshotCodec.decode(SnapshotCodec.encode(saved.snapshot)) ?: return null
        if (snapshot.role != saved.role || saved.myUid == null) return null
        if (snapshot.config != null && snapshot.config != saved.config) return null
        return saved
    }
}

/**
 * Guarda la partida en línea en curso, aparte de la partida local ([com.battleship.game.LocalMatchStore]).
 * Vive a nivel de proceso. Cada instantánea se escribe con `commit()` antes de que salga lo que la
 * sesión envía (ver [com.battleship.nearby.NearbySession.onCheckpoint]): si el proceso muere justo
 * después, lo guardado ya incluye ese mensaje.
 */
class OnlineMatchStore internal constructor(private val storage: Storage) {
    /** Dónde se escribe; en la app, SharedPreferences. */
    interface Storage {
        fun read(key: String): String?
        fun write(values: Map<String, String?>, sync: Boolean)
    }

    var saved by mutableStateOf(load())
        private set

    private var lastText: String? = null

    /**
     * Guarda [snapshot] de la partida en [room]; null la borra (terminó o se abandonó). No adelanta
     * [SavedOnlineMatch.aliveAt] (eso es [touch]): la sesión también cambia en segundo plano, cuando
     * el otro ya está esperando. [nowMs] solo cuenta para la primera instantánea de la partida.
     */
    fun save(room: Room, snapshot: SessionSnapshot?, nowMs: Long) {
        if (snapshot == null) {
            discard()
            return
        }
        val aliveAt = saved?.takeIf { it.code == room.code }?.aliveAt ?: nowMs
        val next = SavedOnlineMatch(room.code, room.role, room.hostUid, room.guestUid, room.config, snapshot, aliveAt)
        val text = OnlineMatchCodec.encode(next)
        saved = next
        if (text == lastText) return
        lastText = text
        storage.write(mapOf(KEY_MATCH to text, KEY_ALIVE to aliveAt.toString()), sync = true)
    }

    /** La app sigue al frente con la partida abierta. */
    fun touch(nowMs: Long) {
        val current = saved ?: return
        saved = current.copy(aliveAt = nowMs)
        storage.write(mapOf(KEY_ALIVE to nowMs.toString()), sync = false)
    }

    fun discard() {
        lastText = null
        if (saved == null && storage.read(KEY_MATCH) == null) return
        saved = null
        storage.write(mapOf(KEY_MATCH to null, KEY_ALIVE to null), sync = true)
    }

    private fun load(): SavedOnlineMatch? {
        val text = storage.read(KEY_MATCH) ?: return null
        val decoded = OnlineMatchCodec.decode(text) ?: run {
            storage.write(mapOf(KEY_MATCH to null, KEY_ALIVE to null), sync = true)
            return null
        }
        val alive = storage.read(KEY_ALIVE)?.toLongOrNull() ?: decoded.aliveAt
        return decoded.copy(aliveAt = maxOf(alive, decoded.aliveAt))
    }

    companion object {
        private const val KEY_MATCH = "match"
        private const val KEY_ALIVE = "alive_at"

        @Volatile private var instance: OnlineMatchStore? = null

        fun get(context: Context): OnlineMatchStore = instance ?: synchronized(this) {
            instance ?: OnlineMatchStore(preferences(context.applicationContext)).also { instance = it }
        }

        internal fun preferences(context: Context, name: String = "online_match"): Storage {
            val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            return object : Storage {
                override fun read(key: String): String? = prefs.getString(key, null)

                override fun write(values: Map<String, String?>, sync: Boolean) {
                    val editor = prefs.edit()
                    for ((key, value) in values) if (value == null) editor.remove(key) else editor.putString(key, value)
                    if (sync) editor.commit() else editor.apply()
                }
            }
        }
    }
}
