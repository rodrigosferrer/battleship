package com.battleship.nearby

import com.battleship.engine.Coordinate
import com.battleship.engine.GameConfig
import com.battleship.engine.Player
import com.battleship.engine.SalvoReport
import com.battleship.engine.ShipPlacement
import com.battleship.engine.SpecialShot
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Versión del protocolo entre dispositivos. Cambiala cuando un mensaje cambie de forma o de
 * significado: dos dispositivos con versiones distintas no juegan y piden actualizar la app.
 *
 * 2: [GameConfig] suma `hideUnfoundShips`. Una app con la versión 1 ignoraría el campo sin avisar
 * y mostraría la flota que la regla oculta.
 * 3: [GameConfig] suma `boardSize`, `specialShots` y `turnTimer`. Una app con la versión 2 los
 * ignoraría sin avisar y jugaría con reglas distintas a las del rival.
 * 4: con «salvas», una [Wire.Salvo] puede traer menos tiros que el máximo del turno. Una app con la
 * versión 3 la rechazaría sin contestar y la partida quedaría esperando.
 */
const val PROTOCOL_VERSION = 4

/**
 * Mensajes del modo dos dispositivos. Ninguno lleva la flota propia salvo [GameOver], que se envía
 * recién cuando la partida terminó. [game] numera las partidas de una misma conexión (las
 * revanchas) y [turn] es el largo del historial al disparar: con ellos se descartan mensajes
 * viejos o repetidos.
 */
@Serializable
sealed interface Wire {
    /** Primer mensaje tras cada conexión. [received] es el último mensaje numerado recibido. */
    @Serializable @SerialName("hello")
    data class Hello(val name: String, val token: String, val received: Long) : Wire

    /** Latido: mantiene viva la conexión y confirma lo recibido. */
    @Serializable @SerialName("heartbeat")
    data object Heartbeat : Wire

    /** Reglas elegidas por el anfitrión. */
    @Serializable @SerialName("config")
    data class Config(val config: GameConfig) : Wire

    /** El emisor confirmó su flota. */
    @Serializable @SerialName("ready")
    data class Ready(val game: Int) : Wire

    /** El anfitrión sorteó quién empieza; la batalla arranca. */
    @Serializable @SerialName("start")
    data class Start(val game: Int, val firstPlayer: Player) : Wire

    /** Disparo único (reglas sin salvas). */
    @Serializable @SerialName("shot")
    data class Shot(val game: Int, val turn: Int, val target: Coordinate) : Wire

    /**
     * Salva (variante «salvas»), de 1 tiro al máximo del turno, o un tiro especial con cualquier regla: [special] con
     * las celdas de la bomba en [targets], o ninguna para el sonar. Quien lo recibe recalcula las
     * celdas desde el centro y responde en [Result] (el sonar, con lo que barrió).
     */
    @Serializable @SerialName("salvo")
    data class Salvo(val game: Int, val turn: Int, val targets: List<Coordinate>, val special: SpecialShot? = null) : Wire

    /** Resultados calculados por quien recibió los tiros, sobre su propia flota. */
    @Serializable @SerialName("result")
    data class Result(val game: Int, val turn: Int, val report: SalvoReport) : Wire

    /** Fin de partida: la flota del emisor, para mostrar los tableros revelados. */
    @Serializable @SerialName("game_over")
    data class GameOver(val game: Int, val fleet: List<ShipPlacement>) : Wire

    @Serializable @SerialName("rematch")
    data class Rematch(val game: Int) : Wire

    /** El emisor abandonó la partida (o se fue después del final). */
    @Serializable @SerialName("abandon")
    data class Abandon(val game: Int) : Wire
}

/**
 * Sobre de cada mensaje. [seq] numera los mensajes que deben llegar exactamente una vez y en
 * orden (0 para [Wire.Hello] y [Wire.Heartbeat]); [ack] confirma lo recibido del otro lado.
 */
@Serializable
data class Envelope(val v: Int, val seq: Long, val ack: Long, val body: Wire)

sealed interface Decoded {
    data class Ok(val envelope: Envelope) : Decoded
    data class VersionMismatch(val theirs: Int) : Decoded
    data object Malformed : Decoded
}

object WireCodec {
    private val json = Json {
        classDiscriminator = "type"
        ignoreUnknownKeys = true
    }

    fun encode(envelope: Envelope): String = json.encodeToString(Envelope.serializer(), envelope)

    /**
     * Lee la versión antes que el resto: un mensaje de otra versión puede tener tipos o campos
     * que esta no conoce y no debe confundirse con un mensaje roto.
     */
    fun decode(text: String, expectedVersion: Int = PROTOCOL_VERSION): Decoded {
        val obj = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (e: IllegalArgumentException) {
            null
        } ?: return Decoded.Malformed
        val version = try {
            obj["v"]?.jsonPrimitive?.intOrNull
        } catch (e: IllegalArgumentException) {
            null
        } ?: return Decoded.Malformed
        if (version != expectedVersion) return Decoded.VersionMismatch(version)
        return try {
            Decoded.Ok(json.decodeFromJsonElement(Envelope.serializer(), obj))
        } catch (e: IllegalArgumentException) {
            Decoded.Malformed
        }
    }
}
