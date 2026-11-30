package com.battleship.game

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Estadísticas acumuladas contra la computadora guardadas en preferencias propias
 * («computer_stats», separadas de «local_match» y «player_settings»).
 */
class ComputerStatsStore private constructor(context: Context) {
    private val storage = context.getSharedPreferences("computer_stats", Context.MODE_PRIVATE)
    private val log = ComputerStatsLog(
        read = { storage.getString(KEY_STATS, null) },
        write = { encoded -> storage.edit().putString(KEY_STATS, encoded).apply() },
        remove = { storage.edit().remove(KEY_STATS).apply() },
    )

    var stats by mutableStateOf(log.current)
        private set

    fun recordMatch(match: LocalMatch) {
        stats = log.recordMatch(match)
    }

    fun recordAbandoned(match: LocalMatch) {
        stats = log.recordAbandonedMatch(match)
    }

    fun clear() {
        stats = log.clear()
    }

    companion object {
        private const val KEY_STATS = "stats"

        @Volatile private var instance: ComputerStatsStore? = null

        fun get(context: Context): ComputerStatsStore = instance ?: synchronized(this) {
            instance ?: ComputerStatsStore(context.applicationContext).also { instance = it }
        }
    }
}
