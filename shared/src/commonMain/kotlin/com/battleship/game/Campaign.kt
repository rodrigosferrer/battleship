package com.battleship.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.battleship.engine.BoardSize
import com.battleship.engine.GameConfig
import com.battleship.engine.Player
import com.battleship.engine.ai.Difficulty

/** Una batalla de la campaña: el nivel de la computadora y las reglas, fijas. */
data class CampaignBattle(val level: Difficulty, val config: GameConfig)

/** Estado de una batalla en la lista de la campaña. */
enum class CampaignBattleState { WON, CURRENT, LOCKED }

/**
 * La campaña contra la computadora: diez batallas fijas que suben de dificultad (el orden y el
 * porqué están en el README). Cada una se juega como una partida contra la computadora normal.
 */
object Campaign {
    val battles: List<CampaignBattle> = listOf(
        CampaignBattle(Difficulty.EASY, GameConfig(boardSize = BoardSize.SMALL)),
        CampaignBattle(Difficulty.EASY, GameConfig(repeatTurnOnHit = true)),
        CampaignBattle(Difficulty.NORMAL, GameConfig(shipsCanTouch = true, boardSize = BoardSize.SMALL)),
        CampaignBattle(Difficulty.NORMAL, GameConfig(hideUnfoundShips = true)),
        CampaignBattle(Difficulty.NORMAL, GameConfig(specialShots = true)),
        CampaignBattle(Difficulty.HARD, GameConfig(salvo = true)),
        CampaignBattle(Difficulty.HARD, GameConfig(repeatTurnOnHit = true, boardSize = BoardSize.LARGE)),
        CampaignBattle(Difficulty.HARD, GameConfig(shipsCanTouch = true, specialShots = true)),
        CampaignBattle(Difficulty.EXTREME, GameConfig(salvo = true, specialShots = true)),
        CampaignBattle(Difficulty.EXTREME, GameConfig(shipsCanTouch = true, specialShots = true, boardSize = BoardSize.LARGE)),
    )

    /** Partida contra la computadora para la batalla [index] (desde 0), con [person] como jugador. */
    fun start(index: Int, person: String, computerName: String): LocalMatch {
        val battle = battles[index]
        return LocalMatch.startVsComputer(battle.config, listOf(person, computerName), battle.level)
            .copy(campaignBattle = index)
    }
}

/**
 * Progreso de la campaña: [won] batallas ganadas, siempre las primeras. La batalla [won] es la
 * actual (abierta); las siguientes están bloqueadas.
 */
data class CampaignProgress(val won: Int = 0) {
    val complete: Boolean get() = won >= Campaign.battles.size

    fun state(index: Int): CampaignBattleState = when {
        index < won -> CampaignBattleState.WON
        index == won -> CampaignBattleState.CURRENT
        else -> CampaignBattleState.LOCKED
    }

    /**
     * Cuenta [match] si es una batalla de campaña que la persona ganó. Ganar la actual abre la
     * siguiente; volver a ganar una ya ganada (o la misma partida otra vez) no cambia nada.
     */
    fun record(match: LocalMatch): CampaignProgress {
        val index = match.campaignBattle ?: return this
        val state = (match.phase as? MatchPhase.Battle)?.state ?: (match.phase as? MatchPhase.Finished)?.state ?: return this
        if (state.winner != Player.ONE || index != won) return this
        return copy(won = won + 1)
    }

    /** Vuelve a empezar: solo la batalla 1 abierta. Las estadísticas contra la computadora no se tocan. */
    fun reset(): CampaignProgress = CampaignProgress()
}

/** Progreso de la campaña guardado en el dispositivo (en Android, preferencias propias «campaign»). */
class CampaignStore(private val storage: Storage) {
    var progress by mutableStateOf(load())
        private set

    fun record(match: LocalMatch) {
        val next = progress.record(match)
        if (next == progress) return
        progress = next
        storage.write(mapOf(KEY_WON to next.won.toString()))
    }

    fun reset() {
        progress = progress.reset()
        storage.write(mapOf(KEY_WON to null))
    }

    /** Vuelve a leer lo guardado: en la web pudo cambiarlo otra pestaña. */
    fun reload() {
        progress = load()
    }

    private fun load() = CampaignProgress((storage.read(KEY_WON)?.toIntOrNull() ?: 0).coerceIn(0, Campaign.battles.size))

    companion object {
        const val KEY_WON = "won"
    }
}
