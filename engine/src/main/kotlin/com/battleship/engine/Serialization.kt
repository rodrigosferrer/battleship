package com.battleship.engine

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Mensajes entre dispositivos en el modo dos dispositivos. Ninguno incluye la flota propia. */
@Serializable
sealed interface GameMessage {
    /** Configuración acordada y quién empieza. */
    @Serializable @SerialName("setup")
    data class Setup(val config: GameConfig, val firstPlayer: Player) : GameMessage

    /** Tiros del jugador de turno, para que el rival los resuelva sobre su flota. */
    @Serializable @SerialName("fire")
    data class Fire(val salvo: Salvo) : GameMessage

    /** Resultados de la salva recibida, todos juntos. */
    @Serializable @SerialName("report")
    data class Report(val report: SalvoReport) : GameMessage
}

/** Texto JSON para guardar partidas y enviar mensajes. Decodificar nunca lanza excepciones. */
object EngineJson {
    private val json = Json { classDiscriminator = "type" }

    fun encodeState(state: GameState): String = json.encodeToString(GameState.serializer(), state)

    /** Restaura una partida guardada y verifica que su historial sea válido. */
    fun decodeState(text: String): EngineResult<GameState> =
        decode(GameState.serializer(), text).flatMap { GameState.restore(it) }

    fun encodeLayout(layout: FleetLayout): String = json.encodeToString(FleetLayout.serializer(), layout)

    /** Restaura una colocación en curso; descarta los barcos que no respetan la configuración. */
    fun decodeLayout(text: String): EngineResult<FleetLayout> =
        decode(FleetLayout.serializer(), text).map { decoded ->
            decoded.ships.fold(FleetLayout.empty(decoded.config)) { acc, ship -> acc.place(ship).getOrNull() ?: acc }
        }

    fun encodeFleet(fleet: Fleet): String = json.encodeToString(Fleet.serializer(), fleet)

    fun decodeFleet(text: String, config: GameConfig): EngineResult<Fleet> =
        decode(Fleet.serializer(), text).flatMap { Fleet.validate(config, it.ships) }

    fun encodeMessage(message: GameMessage): String = json.encodeToString(GameMessage.serializer(), message)

    /** Solo valida el formato; las reglas se aplican al pasarlo a [GameState.resolve] o [GameState.applyReport]. */
    fun decodeMessage(text: String): EngineResult<GameMessage> = decode(GameMessage.serializer(), text)

    private fun <T> decode(serializer: KSerializer<T>, text: String): EngineResult<T> = try {
        EngineResult.Ok(json.decodeFromString(serializer, text))
    } catch (e: SerializationException) {
        EngineResult.Err(GameError.MalformedData(e.message ?: "JSON inválido"))
    } catch (e: IllegalArgumentException) {
        EngineResult.Err(GameError.MalformedData(e.message ?: "JSON inválido"))
    }
}
