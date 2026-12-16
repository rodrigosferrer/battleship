package com.battleship.game

import com.battleship.engine.Coordinate
import com.battleship.engine.FleetLayout
import com.battleship.engine.Player
import com.battleship.engine.ai.Difficulty
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Los guardados al recargar la página o al pasar la partida de una pestaña a otra. */
class StoresReloadTest {
    private class Tab(match: Storage, stats: Storage, campaign: Storage) {
        val matches = LocalMatchStore(match)
        val stats = ComputerStatsStore(stats)
        val campaign = CampaignStore(campaign)

        fun reload() {
            matches.reload()
            stats.reload()
            campaign.reload()
        }

        fun record(match: LocalMatch) {
            stats.recordMatch(match)
            campaign.record(match)
        }
    }

    private val storages = List(3) { MemoryStorage() }

    private fun openTab() = Tab(storages[0], storages[1], storages[2])

    private fun battle(index: Int): LocalMatch {
        val match = Campaign.start(index, "Ana", "Computadora")
        return match.placed(FleetLayout.random(match.config, Random(1)).toFleet().getOrNull()!!).getOrNull()!!
    }

    /** La persona acierta siempre; la computadora juega sus turnos. */
    private fun won(start: LocalMatch): LocalMatch {
        var match = start
        while (!(match.phase as MatchPhase.Battle).state.isOver) {
            val state = (match.phase as MatchPhase.Battle).state
            match = if (state.currentPlayer == Player.ONE) {
                val shot = state.shotsReceived(Player.TWO).map { it.target }.toSet()
                val target: Coordinate = state.fleet(Player.TWO)!!.ships.flatMap { it.cells }.first { it !in shot }
                match.fire(listOf(target)).getOrNull()!!
            } else match.computerTurn(state.history.size).getOrNull()!!
        }
        return match
    }

    @Test
    fun `a game finished on screen counts once after a reload`() {
        val tab = openTab()
        val last = won(battle(0))
        tab.matches.set(last)
        tab.matches.update { it.finish() }
        tab.record(tab.matches.match!!)

        val reloaded = openTab()
        assertNull(reloaded.matches.resumable)
        reloaded.record(last.finish())
        assertEquals(1, reloaded.stats.stats.of(Difficulty.EASY).games)
        assertEquals(CampaignProgress(1), reloaded.campaign.progress)
    }

    @Test
    fun `a tab that takes the game later keeps what the first tab saved`() {
        val late = openTab()
        val first = openTab()
        first.record(won(battle(0)).finish())
        val next = battle(1)
        first.matches.set(next)

        assertNull(late.matches.match)
        late.reload()
        assertEquals(next.id, late.matches.resumable?.id)
        assertEquals(next.phase, late.matches.resumable?.phase)
        late.record(won(late.matches.match!!).finish())

        val reopened = openTab()
        assertEquals(2, Difficulty.entries.sumOf { reopened.stats.stats.of(it).games })
        assertEquals(CampaignProgress(2), reopened.campaign.progress)
    }
}
