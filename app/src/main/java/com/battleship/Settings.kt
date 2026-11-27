package com.battleship

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.battleship.theme.ThemeId

data class PlayerSettings(
    val theme: ThemeId,
    val sound: Boolean,
    val vibration: Boolean,
    val playerName: String,
)

class Settings(context: Context) {
    private val storage = context.getSharedPreferences("player_settings", Context.MODE_PRIVATE)

    var current by mutableStateOf(
        PlayerSettings(
            theme = ThemeId.restore(storage.getString("theme", null)),
            sound = storage.getBoolean("sound", true),
            vibration = storage.getBoolean("vibration", true),
            playerName = storage.getString("player_name", "").orEmpty(),
        )
    )
        private set

    fun update(value: PlayerSettings) {
        current = value
        storage.edit()
            .putString("theme", value.theme.storageKey)
            .putBoolean("sound", value.sound)
            .putBoolean("vibration", value.vibration)
            .putString("player_name", value.playerName)
            .apply()
    }
}
