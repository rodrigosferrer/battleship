package com.battleship.nearby

import com.battleship.engine.EngineJson
import com.battleship.engine.Fleet
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.GameState
import com.battleship.engine.Salvo
import com.battleship.engine.SalvoReport
import com.battleship.engine.ShipPlacement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Un mensaje numerado enviado y todavía sin confirmar. */
@Serializable
data class Outgoing(val seq: Long, val body: Wire)

/**
 * La etapa de la partida tal como se guarda. El estado del motor va como texto de [EngineJson],
 * que al leerlo vuelve a comprobar el historial. El tablero rival revelado del final no se guarda:
 * se recalcula con la flota rival.
 */
@Serializable
sealed interface SavedStage {
    @Serializable @SerialName("awaiting_rules")
    data object AwaitingRules : SavedStage

    @Serializable @SerialName("rules")
    data object Rules : SavedStage

    @Serializable @SerialName("placing")
    data class Placing(val layout: FleetLayout) : SavedStage

    @Serializable @SerialName("ready")
    data object Ready : SavedStage

    @Serializable @SerialName("battle")
    data class Battle(
        val state: String,
        val pending: Salvo? = null,
        val lastReport: SalvoReport? = null,
        val incoming: SalvoReport? = null,
        /** Lo que le quedaba al reloj del turno; null sin tiempo por turno o con un tiro en el aire. */
        val turnLeftMs: Long? = null,
    ) : SavedStage

    @Serializable @SerialName("over")
    data class Over(
        val state: String,
        val lastReport: SalvoReport? = null,
        val incoming: SalvoReport? = null,
        val rematchRequested: Boolean = false,
        val rivalWantsRematch: Boolean = false,
    ) : SavedStage
}

/**
 * Lo necesario para retomar una [NearbySession] en otro proceso: quién es quién, las reglas, la
 * partida, la flota propia y el enlace confiable (lo enviado sin confirmar y lo último recibido),
 * para que al reconectar no se pierdan ni se repitan mensajes.
 */
@Serializable
data class SessionSnapshot(
    val role: Role,
    val myName: String,
    val rivalName: String?,
    /** null solo mientras el invitado espera las reglas. */
    val config: GameConfig?,
    val game: Int,
    val rivalReady: Boolean,
    val token: String,
    val fleet: List<ShipPlacement>? = null,
    val rivalFleet: List<ShipPlacement>? = null,
    val sentSeq: Long,
    val received: Long,
    val outbox: List<Outgoing>,
    val stage: SavedStage,
)

/** Texto de [SessionSnapshot]. Leer nunca lanza: lo roto o lo que no cumple las reglas da null. */
object SnapshotCodec {
    internal val json = Json {
        classDiscriminator = "type"
        ignoreUnknownKeys = true
    }

    fun encode(snapshot: SessionSnapshot): String = json.encodeToString(SessionSnapshot.serializer(), snapshot)

    fun decode(text: String): SessionSnapshot? {
        val snapshot = try {
            json.decodeFromString(SessionSnapshot.serializer(), text)
        } catch (e: SerializationException) {
            return null
        } catch (e: IllegalArgumentException) {
            return null
        }
        return snapshot.takeIf { it.isValid() }
    }

    private fun SessionSnapshot.isValid(): Boolean {
        if (received < 0 || sentSeq < 0 || outbox.any { it.seq !in 1..sentSeq }) return false
        if (config == null) return stage == SavedStage.AwaitingRules && role == Role.GUEST && fleet == null
        if (fleet != null && Fleet.create(config, fleet).getOrNull() == null) return false
        if (rivalFleet != null && Fleet.create(config, rivalFleet).getOrNull() == null) return false
        return when (val s = stage) {
            SavedStage.AwaitingRules, SavedStage.Rules -> role == Role.GUEST
            is SavedStage.Placing -> s.layout.config == config
            SavedStage.Ready -> fleet != null
            is SavedStage.Battle -> fleet != null && restoreState(s.state, config) != null
            is SavedStage.Over -> fleet != null && restoreState(s.state, config) != null
        }
    }

    internal fun restoreState(text: String, config: GameConfig): GameState? =
        EngineJson.decodeState(text).getOrNull()?.takeIf { it.config == config }
}
