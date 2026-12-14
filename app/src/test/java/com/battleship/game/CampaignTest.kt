package com.battleship.game

import com.battleship.engine.BoardSize
import com.battleship.engine.Coordinate
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.GameState
import com.battleship.engine.Player
import com.battleship.engine.TurnTimer
import com.battleship.engine.ai.Difficulty
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CampaignTest {
    private val battles = Campaign.battles

    /** Batalla [index] jugada hasta el final con reglas clásicas; la persona gana si [personWins]. */
    private fun finished(index: Int, personWins: Boolean): LocalMatch {
        val config = GameConfig.CLASSIC
        var match = LocalMatch.startVsComputer(config, listOf("Ana", "Computadora"), Difficulty.EASY, Player.ONE, seed = 7)
            .copy(campaignBattle = index)
            .placed(FleetLayout.random(config, Random(1)).toFleet().getOrNull()!!).getOrNull()!!
        while (!(match.phase as MatchPhase.Battle).state.isOver) {
            val state = (match.phase as MatchPhase.Battle).state
            match = if (state.currentPlayer == Player.ONE) {
                match.fire(listOf(cell(state, Player.TWO, ship = personWins))).getOrNull()!!
            } else {
                val next = state.fire(Player.TWO, listOf(cell(state, Player.ONE, ship = !personWins))).getOrNull()!!
                match.copy(phase = MatchPhase.Battle(next.state, Player.ONE, next.report))
            }
        }
        return match.finish()
    }

    private fun cell(state: GameState, defender: Player, ship: Boolean): Coordinate {
        val fleet = state.fleet(defender)!!
        val shot = state.shotsReceived(defender).map { it.target }.toSet()
        return Coordinate.all.first { (fleet.shipAt(it) != null) == ship && it !in shot }
    }

    @Test
    fun `ten battles that start easy on small and end extreme on large`() {
        assertEquals(10, battles.size)
        assertEquals(CampaignBattle(Difficulty.EASY, GameConfig(boardSize = BoardSize.SMALL)), battles.first())
        assertEquals(Difficulty.EXTREME, battles.last().level)
        assertEquals(BoardSize.LARGE, battles.last().config.boardSize)
    }

    @Test
    fun `the level never goes down`() {
        battles.zipWithNext().forEach { (a, b) -> assertTrue("$a -> $b", b.level >= a.level) }
    }

    @Test
    fun `every board size every variant and special shots appear, specials by battle 5`() {
        val configs = battles.map { it.config }
        assertEquals(BoardSize.entries.toSet(), configs.map { it.boardSize }.toSet())
        assertTrue(configs.any { it.repeatTurnOnHit })
        assertTrue(configs.any { it.shipsCanTouch })
        assertTrue(configs.any { it.salvo })
        assertTrue(configs.any { it.hideUnfoundShips })
        assertTrue(configs.take(5).any { it.specialShots })
        assertTrue("sin tiempo por turno contra la computadora", configs.all { it.turnTimer == TurnTimer.OFF })
    }

    @Test
    fun `only battle 1 is open at the start`() {
        val progress = CampaignProgress()
        assertEquals(CampaignBattleState.CURRENT, progress.state(0))
        (1 until battles.size).forEach { assertEquals(CampaignBattleState.LOCKED, progress.state(it)) }
        assertFalse(progress.complete)
    }

    @Test
    fun `a win unlocks the next battle and a loss does not`() {
        val lost = CampaignProgress().record(finished(0, personWins = false))
        assertEquals(CampaignProgress(), lost)

        val won = CampaignProgress().record(finished(0, personWins = true))
        assertEquals(CampaignBattleState.WON, won.state(0))
        assertEquals(CampaignBattleState.CURRENT, won.state(1))
        assertEquals(CampaignBattleState.LOCKED, won.state(2))
    }

    @Test
    fun `recording the same win twice unlocks only once`() {
        val match = finished(0, personWins = true)
        assertEquals(CampaignProgress(1), CampaignProgress().record(match).record(match))
    }

    @Test
    fun `replaying a won battle keeps progress whether it is won or lost`() {
        val progress = CampaignProgress(3)
        assertEquals(progress, progress.record(finished(1, personWins = true)))
        assertEquals(progress, progress.record(finished(1, personWins = false)))
    }

    @Test
    fun `a locked battle or a normal computer game never changes progress`() {
        assertEquals(CampaignProgress(), CampaignProgress().record(finished(4, personWins = true)))
        assertEquals(CampaignProgress(), CampaignProgress().record(finished(0, personWins = true).copy(campaignBattle = null)))
    }

    @Test
    fun `winning battle 10 completes the campaign and every battle stays playable`() {
        val complete = CampaignProgress(9).record(finished(9, personWins = true))
        assertTrue(complete.complete)
        battles.indices.forEach { assertEquals(CampaignBattleState.WON, complete.state(it)) }
        assertEquals(complete, complete.record(finished(9, personWins = false)))
    }

    @Test
    fun `reset after a few wins leaves only battle 1 open and keeps the statistics`() {
        var progress = CampaignProgress()
        var stats = ComputerStats()
        repeat(3) {
            val match = finished(it, personWins = true)
            progress = progress.record(match)
            stats = stats.recordMatch(match)
        }
        assertEquals(3, progress.won)
        val reset = progress.reset()
        assertEquals(CampaignBattleState.CURRENT, reset.state(0))
        (1 until battles.size).forEach { assertEquals(CampaignBattleState.LOCKED, reset.state(it)) }
        assertFalse(reset.complete)
        assertEquals(3, stats.of(Difficulty.EASY).games)
        assertEquals(3, stats.of(Difficulty.EASY).wins)
    }

    @Test
    fun `a campaign battle starts with its level and rules and survives save and restore`() {
        val match = Campaign.start(7, "Ana", "Computadora (Difícil)")
        assertEquals(battles[7].config, match.config)
        assertEquals(Difficulty.HARD, match.computer!!.level)
        assertEquals(7, match.campaignBattle)
        val restored = LocalMatchCodec.decode(LocalMatchCodec.encode(match)!!)!!
        assertEquals(7, restored.campaignBattle)
        assertEquals(match.id, restored.id)
    }

    @Test
    fun `a saved game without the campaign key is a normal computer game`() {
        val saved = LocalMatchCodec.encode(Campaign.start(2, "Ana", "PC"))!!
        assertTrue("campaign" in saved)
        assertNull(LocalMatchCodec.decode(saved - "campaign")!!.campaignBattle)
    }

    @Test
    fun `a campaign game counts once in its level statistics`() {
        val match = finished(0, personWins = true)
        val stats = ComputerStats().recordMatch(match).recordMatch(match)
        assertEquals(1, stats.of(Difficulty.EASY).games)
    }
}
