package com.battleship

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.battleship.game.Storage
import com.battleship.theme.ThemeId

/** Los idiomas de la app. [label] es el nombre del idioma en ese idioma: no se traduce. */
enum class Language(val tag: String, val label: String) {
    EN("en", "English"),
    ES("es", "Español"),
}

data class PlayerSettings(
    val theme: ThemeId,
    val sound: Boolean,
    val vibration: Boolean,
    val playerName: String,
    /** Inglés hasta que la persona elija: el idioma del dispositivo no se mira. */
    val language: Language = Language.EN,
)

class Settings(private val storage: Storage) {
    var current by mutableStateOf(
        PlayerSettings(
            theme = ThemeId.restore(storage.read("theme")),
            sound = storage.read(KEY_SOUND)?.toBooleanStrictOrNull() ?: true,
            vibration = storage.read(KEY_VIBRATION)?.toBooleanStrictOrNull() ?: true,
            playerName = storage.read("player_name").orEmpty(),
            language = storage.read("language").let { tag -> Language.entries.find { it.tag == tag } } ?: Language.EN,
        )
    )
        private set

    fun update(value: PlayerSettings) {
        current = value
        storage.write(
            mapOf(
                "theme" to value.theme.storageKey,
                KEY_SOUND to value.sound.toString(),
                KEY_VIBRATION to value.vibration.toString(),
                "player_name" to value.playerName,
                "language" to value.language.tag,
            )
        )
    }

    companion object {
        const val KEY_SOUND = "sound"
        const val KEY_VIBRATION = "vibration"
    }
}
