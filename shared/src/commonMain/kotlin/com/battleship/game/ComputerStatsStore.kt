package com.battleship.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Estadísticas acumuladas contra la computadora guardadas aparte (en Android, en las
 * preferencias «computer_stats», separadas de «local_match» y «player_settings»).
 */
class ComputerStatsStore(private val storage: Storage) {
    private val log = ComputerStatsLog(
        read = { storage.read(KEY_STATS) },
        write = { encoded -> storage.write(mapOf(KEY_STATS to encoded)) },
        remove = { storage.write(mapOf(KEY_STATS to null)) },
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

    /** Vuelve a leer lo guardado: en la web pudo cambiarlo otra pestaña. */
    fun reload() {
        stats = log.reload()
    }

    companion object {
        private const val KEY_STATS = "stats"
    }
}
