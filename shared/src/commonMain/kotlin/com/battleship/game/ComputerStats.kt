package com.battleship.game

import com.battleship.engine.Player
import com.battleship.engine.ai.Difficulty
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Estadísticas acumuladas para un nivel de la computadora.
 *
 * Los tiros y aciertos cuentan solo partidas terminadas (ganadas o perdidas sin abandonar), así
 * la precisión media refleja lo jugado hasta el final. Las partidas abandonadas en batalla suman
 * como derrota y cortan la racha, sin aportar tiros.
 */
@Serializable
data class LevelStats(
    val wins: Int = 0,
    val losses: Int = 0,
    val shots: Int = 0,
    val hits: Int = 0,
    val bestWinShots: Int? = null,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
) {
    val games: Int get() = wins + losses
    val hasGames: Boolean get() = games > 0

    /** Porcentaje de acierto (0..100) de las partidas terminadas; null si todavía no hay tiros. */
    val accuracy: Double? get() = if (shots == 0) null else hits * 100.0 / shots

    internal fun recordWin(matchShots: Int, matchHits: Int): LevelStats {
        val nextStreak = currentStreak + 1
        return copy(
            wins = wins + 1,
            shots = shots + matchShots,
            hits = hits + matchHits,
            bestWinShots = bestWinShots?.let { minOf(it, matchShots) } ?: matchShots,
            currentStreak = nextStreak,
            bestStreak = maxOf(bestStreak, nextStreak),
        )
    }

    internal fun recordLoss(matchShots: Int, matchHits: Int): LevelStats = copy(
        losses = losses + 1,
        shots = shots + matchShots,
        hits = hits + matchHits,
        currentStreak = 0,
    )

    internal fun recordAbandon(): LevelStats = copy(
        losses = losses + 1,
        currentStreak = 0,
    )
}

/**
 * Registro acumulado de partidas contra la computadora, agrupado por [Difficulty] e independiente
 * de las variantes de reglas. Guarda los identificadores ya contados para que girar, restaurar o
 * volver a mostrar el final de una partida nunca la sume dos veces.
 */
@Serializable
data class ComputerStats(
    val byLevel: Map<Difficulty, LevelStats> = emptyMap(),
    val recordedMatchIds: Set<String> = emptySet(),
) {
    fun of(level: Difficulty): LevelStats = byLevel[level] ?: LevelStats()

    val isEmpty: Boolean get() = Difficulty.entries.none { of(it).hasGames }

    val playedLevels: List<Difficulty> get() = Difficulty.entries.filter { of(it).hasGames }

    fun recordFinished(
        matchId: String,
        level: Difficulty,
        won: Boolean,
        shots: Int,
        hits: Int,
    ): ComputerStats {
        if (matchId in recordedMatchIds) return this
        val current = of(level)
        val updated = if (won) current.recordWin(shots, hits) else current.recordLoss(shots, hits)
        return copy(
            byLevel = byLevel + (level to updated),
            recordedMatchIds = recordedMatchIds + matchId,
        )
    }

    fun recordAbandoned(matchId: String, level: Difficulty): ComputerStats {
        if (matchId in recordedMatchIds) return this
        val updated = of(level).recordAbandon()
        return copy(
            byLevel = byLevel + (level to updated),
            recordedMatchIds = recordedMatchIds + matchId,
        )
    }

    fun recordMatch(match: LocalMatch): ComputerStats {
        val opponent = match.computer ?: return this
        val state = when (val phase = match.phase) {
            is MatchPhase.Finished -> phase.state
            is MatchPhase.Battle -> if (phase.state.isOver) phase.state else return this
            is MatchPhase.Placing -> return this
        }
        val winner = state.winner ?: return this
        val person = state.stats().of(Player.ONE)
        return recordFinished(
            matchId = match.id,
            level = opponent.level,
            won = winner == Player.ONE,
            shots = person.shots,
            hits = person.hits,
        )
    }

    fun recordAbandonedMatch(match: LocalMatch): ComputerStats {
        val opponent = match.computer ?: return this
        if (!match.countsAsLossOnAbandon) return this
        return recordAbandoned(matchId = match.id, level = opponent.level)
    }

    fun cleared(): ComputerStats = ComputerStats()
}

object ComputerStatsCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(stats: ComputerStats): String = json.encodeToString(ComputerStats.serializer(), stats)

    fun decode(raw: String?): ComputerStats {
        if (raw.isNullOrBlank()) return ComputerStats()
        return runCatching { json.decodeFromString(ComputerStats.serializer(), raw) }
            .getOrDefault(ComputerStats())
    }
}

/**
 * Orquesta lectura, actualización y persistencia del registro sin depender de Android, para poder
 * probar la reapertura completa en tests unitarios.
 */
class ComputerStatsLog(
    private val read: () -> String?,
    private val write: (String) -> Unit,
    private val remove: () -> Unit = { write("") },
) {
    var current: ComputerStats = ComputerStatsCodec.decode(read())
        private set

    fun recordMatch(match: LocalMatch): ComputerStats = update { it.recordMatch(match) }

    fun recordFinished(
        matchId: String,
        level: Difficulty,
        won: Boolean,
        shots: Int,
        hits: Int,
    ): ComputerStats = update { it.recordFinished(matchId, level, won, shots, hits) }

    fun recordAbandonedMatch(match: LocalMatch): ComputerStats = update { it.recordAbandonedMatch(match) }

    fun recordAbandoned(matchId: String, level: Difficulty): ComputerStats =
        update { it.recordAbandoned(matchId, level) }

    fun clear(): ComputerStats {
        current = current.cleared()
        remove()
        return current
    }

    fun reload(): ComputerStats {
        current = ComputerStatsCodec.decode(read())
        return current
    }

    private fun update(transform: (ComputerStats) -> ComputerStats): ComputerStats {
        val next = transform(current)
        if (next != current) {
            current = next
            write(ComputerStatsCodec.encode(next))
        }
        return current
    }
}
