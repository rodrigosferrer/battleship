package com.battleship

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.battleship.game.Storage
import com.battleship.theme.ThemeId

data class PlayerSettings(
    val theme: ThemeId,
    val sound: Boolean,
    val vibration: Boolean,
    val playerName: String,
)

class Settings(private val storage: Storage) {
    var current by mutableStateOf(
        PlayerSettings(
            theme = ThemeId.restore(storage.read("theme")),
            sound = storage.read(KEY_SOUND)?.toBooleanStrictOrNull() ?: true,
            vibration = storage.read(KEY_VIBRATION)?.toBooleanStrictOrNull() ?: true,
            playerName = storage.read("player_name").orEmpty(),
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
            )
        )
    }

    companion object {
        const val KEY_SOUND = "sound"
        const val KEY_VIBRATION = "vibration"
    }
}
