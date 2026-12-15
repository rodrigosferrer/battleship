package com.battleship.game

import com.battleship.engine.GameConfig
import com.battleship.engine.ai.Difficulty
import kotlinx.serialization.json.Json

/** Los cinco modos que recuerdan sus últimas reglas, cada uno por separado. */
enum class RulesMode { ONE_DEVICE, COMPUTER, NEARBY, ONLINE, TOURNAMENT }

/**
 * Las últimas reglas usadas en cada modo, guardadas en el dispositivo (en Android,
 * SharedPreferences `remembered_rules`, aparte de `player_settings`). Se escriben al empezar la partida, crear la
 * sala o crear el torneo, nunca al mover un interruptor, y nunca al unirse a lo de otro.
 * Leer no lanza: lo que falta o no se entiende da las reglas por defecto.
 */
class RulesStore(private val storage: Storage, private val available: AvailableRules = AvailableRules.CURRENT) {
    fun load(mode: RulesMode): GameConfig = available.sanitize(decode(storage.read(key(mode))))

    fun save(mode: RulesMode, config: GameConfig) = storage.write(mapOf(key(mode) to encode(available.sanitize(config))))

    /** Último nivel elegido contra la computadora (Normal la primera vez). */
    fun loadLevel(): Difficulty =
        Difficulty.entries.firstOrNull { it.name == storage.read(KEY_LEVEL) } ?: Difficulty.NORMAL

    fun saveLevel(level: Difficulty) = storage.write(mapOf(KEY_LEVEL to level.name))

    private fun key(mode: RulesMode) = "rules_${mode.name.lowercase()}"

    companion object {
        private const val KEY_LEVEL = "computer_level"
        private val json = Json { ignoreUnknownKeys = true }

        fun encode(config: GameConfig): String = json.encodeToString(GameConfig.serializer(), config)

        fun decode(text: String?): GameConfig {
            if (text == null) return GameConfig.CLASSIC
            return try {
                json.decodeFromString(GameConfig.serializer(), text)
            } catch (e: IllegalArgumentException) { // incluye SerializationException
                GameConfig.CLASSIC
            }
        }
    }
}
