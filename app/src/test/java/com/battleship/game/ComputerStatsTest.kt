package com.battleship.game

import com.battleship.engine.Coordinate
import com.battleship.engine.Fleet
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.Player
import com.battleship.engine.ai.Difficulty
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ComputerStatsTest {
    private fun fleet(config: GameConfig, seed: Int): Fleet =
        FleetLayout.random(config, Random(seed)).toFleet().getOrNull()!!

    private fun computerBattle(
        config: GameConfig = GameConfig.CLASSIC,
        level: Difficulty = Difficulty.NORMAL,
    ): LocalMatch = LocalMatch.startVsComputer(config, listOf("Ana", "Computadora"), level, Player.ONE, seed = 7)
        .placed(fleet(config, 1)).getOrNull()!!

    private fun playToEnd(level: Difficulty, config: GameConfig, personWins: Boolean): LocalMatch {
        var match = computerBattle(config, level)
        while (! (match.phase as MatchPhase.Battle).state.isOver) {
            val state = (match.phase as MatchPhase.Battle).state
            val shooter = state.currentPlayer!!
            match = if (shooter == Player.ONE) {
                val target = if (personWins) shipCell(state, Player.TWO) else waterCell(state, Player.TWO)
                match.fire(listOf(target)).getOrNull()!!
            } else {
                val target = if (personWins) waterCell(state, Player.ONE) else shipCell(state, Player.ONE)
                val next = state.fire(Player.TWO, listOf(target)).getOrNull()!!
                match.copy(phase = MatchPhase.Battle(next.state, Player.ONE, next.report))
            }
        }
        return match.finish()
    }

    private fun shipCell(state: com.battleship.engine.GameState, defender: Player): Coordinate {
        val fleet = state.fleet(defender)!!
        val shot = state.shotsReceived(defender).map { it.target }.toSet()
        return fleet.ships.flatMap { it.cells }.first { it !in shot }
    }

    private fun waterCell(state: com.battleship.engine.GameState, defender: Player): Coordinate {
        val fleet = state.fleet(defender)!!
        val shot = state.shotsReceived(defender).map { it.target }.toSet()
        return Coordinate.all.first { fleet.shipAt(it) == null && it !in shot }
    }

    @Test
    fun `wins losses and abandons accumulate per level regardless of variants`() {
        var stats = ComputerStats()
        stats = stats.recordFinished("m1", Difficulty.EASY, won = true, shots = 30, hits = 17)
        stats = stats.recordFinished("m2", Difficulty.EASY, won = false, shots = 20, hits = 8)
        stats = stats.recordAbandoned("m3", Difficulty.EASY)
        stats = stats.recordFinished("m4", Difficulty.EXTREME, won = true, shots = 25, hits = 17)

        val easy = stats.of(Difficulty.EASY)
        assertEquals(1, easy.wins)
        assertEquals(2, easy.losses)
        assertEquals(50, easy.shots)
        assertEquals(25, easy.hits)
        assertEquals(50.0, easy.accuracy!!, 0.001)
        assertEquals(30, easy.bestWinShots)

        val extreme = stats.of(Difficulty.EXTREME)
        assertEquals(1, extreme.wins)
        assertEquals(0, extreme.losses)
        assertEquals(25, extreme.bestWinShots)

        assertEquals(listOf(Difficulty.EASY, Difficulty.EXTREME), stats.playedLevels)
        assertFalse(stats.of(Difficulty.NORMAL).hasGames)
        assertFalse(stats.of(Difficulty.HARD).hasGames)

        // Las variantes distintas suman al mismo nivel.
        val merged = ComputerStats()
            .recordFinished("sv1", Difficulty.EASY, won = true, shots = 30, hits = 17)
            .recordFinished("cl1", Difficulty.EASY, won = true, shots = 28, hits = 17)
        assertEquals(2, merged.of(Difficulty.EASY).wins)
    }

    @Test
    fun `average accuracy excludes abandoned matches and best win tracks minimum shots`() {
        var stats = ComputerStats()
        stats = stats.recordAbandoned("a1", Difficulty.HARD)
        assertNull("sin partidas terminadas no hay precisión media", stats.of(Difficulty.HARD).accuracy)
        assertNull(stats.of(Difficulty.HARD).bestWinShots)

        stats = stats.recordFinished("w1", Difficulty.HARD, won = true, shots = 40, hits = 17)
        stats = stats.recordFinished("w2", Difficulty.HARD, won = true, shots = 22, hits = 17)
        stats = stats.recordFinished("l1", Difficulty.HARD, won = false, shots = 38, hits = 16)
        stats = stats.recordAbandoned("a2", Difficulty.HARD)

        val hard = stats.of(Difficulty.HARD)
        assertEquals(2, hard.wins)
        assertEquals(3, hard.losses) // l1 + a1 + a2
        // Solo suman w1, w2 y l1: (17+17+16) / (40+22+38) = 50 / 100 = 50.0 %.
        assertEquals(100, hard.shots)
        assertEquals(50, hard.hits)
        assertEquals(50.0, hard.accuracy!!, 0.001)
        assertEquals(22, hard.bestWinShots)
    }

    @Test
    fun `streaks grow on wins and reset on losses or abandons while keeping best streak`() {
        var stats = ComputerStats()
        stats = stats.recordFinished("w1", Difficulty.NORMAL, won = true, shots = 30, hits = 17)
        stats = stats.recordFinished("w2", Difficulty.NORMAL, won = true, shots = 28, hits = 17)
        stats = stats.recordFinished("w3", Difficulty.NORMAL, won = true, shots = 26, hits = 17)
        assertEquals(3, stats.of(Difficulty.NORMAL).currentStreak)
        assertEquals(3, stats.of(Difficulty.NORMAL).bestStreak)

        // Perder corta la racha actual pero conserva la mejor.
        stats = stats.recordFinished("l1", Difficulty.NORMAL, won = false, shots = 25, hits = 10)
        assertEquals(0, stats.of(Difficulty.NORMAL).currentStreak)
        assertEquals(3, stats.of(Difficulty.NORMAL).bestStreak)

        // Nueva racha de 2 no supera la mejor (3); abandonar la corta.
        stats = stats.recordFinished("w4", Difficulty.NORMAL, won = true, shots = 24, hits = 17)
        stats = stats.recordFinished("w5", Difficulty.NORMAL, won = true, shots = 29, hits = 17)
        assertEquals(2, stats.of(Difficulty.NORMAL).currentStreak)
        assertEquals(3, stats.of(Difficulty.NORMAL).bestStreak)

        stats = stats.recordAbandoned("a1", Difficulty.NORMAL)
        assertEquals(0, stats.of(Difficulty.NORMAL).currentStreak)
        assertEquals(3, stats.of(Difficulty.NORMAL).bestStreak)
    }

    @Test
    fun `recording the same match twice counts only once`() {
        val finished = playToEnd(Difficulty.EXTREME, GameConfig.CLASSIC, personWins = true)
        var stats = ComputerStats().recordMatch(finished)
        val afterSecond = stats.recordMatch(finished)
        assertSame(stats, afterSecond)
        assertEquals(1, afterSecond.of(Difficulty.EXTREME).wins)

        // Tampoco se cuenta como abandono si ya se registró como terminada.
        assertSame(stats, stats.recordAbandoned(finished.id, Difficulty.EXTREME))

        // Un abandono registrado dos veces también cuenta una sola vez.
        val battle = computerBattle(level = Difficulty.NORMAL)
        stats = ComputerStats().recordAbandonedMatch(battle)
        assertSame(stats, stats.recordAbandonedMatch(battle))
        assertEquals(1, stats.of(Difficulty.NORMAL).losses)
    }

    @Test
    fun `two-person matches and placement abandons are ignored`() {
        val placingVsComputer = LocalMatch.startVsComputer(
            GameConfig.CLASSIC, listOf("Ana", "Computadora"), Difficulty.HARD
        )
        assertFalse(placingVsComputer.countsAsLossOnAbandon)
        val afterPlacingAbandon = ComputerStats().recordAbandonedMatch(placingVsComputer)
        assertTrue(afterPlacingAbandon.isEmpty)

        // Partida local de dos jugadores: no cuenta ni al terminar ni al abandonar.
        var local = LocalMatch.start(GameConfig.CLASSIC, listOf("Ana", "Beto")).reveal()
            .placed(fleet(GameConfig.CLASSIC, 1)).getOrNull()!!.reveal()
            .placed(fleet(GameConfig.CLASSIC, 2)).getOrNull()!!.reveal()
        assertFalse(local.countsAsLossOnAbandon)
        assertTrue(ComputerStats().recordAbandonedMatch(local).isEmpty)

        while (!(local.phase as MatchPhase.Battle).state.isOver) {
            val s = (local.phase as MatchPhase.Battle).state
            val p = s.currentPlayer!!
            val target = if (p == Player.ONE) shipCell(s, Player.TWO) else waterCell(s, Player.ONE)
            local = local.fire(listOf(target)).getOrNull()!!
            if (local.needsHandoff) local = local.hide().reveal()
        }
        assertTrue(ComputerStats().recordMatch(local.finish()).isEmpty)
    }

    @Test
    fun `clear resets everything to zero and persisted stats round-trip on reopen`() {
        var backing: String? = null
        val firstSession = ComputerStatsLog(
            read = { backing },
            write = { backing = it },
            remove = { backing = null },
        )
        firstSession.recordFinished("m1", Difficulty.EASY, won = true, shots = 32, hits = 17)
        firstSession.recordFinished("m2", Difficulty.EASY, won = false, shots = 28, hits = 11)
        firstSession.recordAbandoned("m3", Difficulty.HARD)

        // Al reabrir desde el almacenamiento se lee exactamente igual (incluidos los IDs ya contados).
        val reopened = ComputerStatsLog(
            read = { backing },
            write = { backing = it },
            remove = { backing = null },
        )
        assertEquals(firstSession.current, reopened.current)
        assertEquals(1, reopened.current.of(Difficulty.EASY).wins)
        assertEquals(1, reopened.current.of(Difficulty.EASY).losses)
        assertEquals(32, reopened.current.of(Difficulty.EASY).bestWinShots)
        assertEquals(1, reopened.current.of(Difficulty.HARD).losses)

        // Registrar de nuevo m1 tras reabrir sigue sin sumar.
        reopened.recordFinished("m1", Difficulty.EASY, won = true, shots = 32, hits = 17)
        assertEquals(1, reopened.current.of(Difficulty.EASY).wins)

        // Borrar deja todo en cero también al reabrir.
        reopened.clear()
        assertTrue(reopened.current.isEmpty)
        val afterClear = ComputerStatsLog(
            read = { backing },
            write = { backing = it },
            remove = { backing = null },
        )
        assertTrue(afterClear.current.isEmpty)
        assertEquals(LevelStats(), afterClear.current.of(Difficulty.EASY))
        assertEquals(LevelStats(), afterClear.current.of(Difficulty.HARD))
    }

    @Test
    fun `corrupt persisted data falls back to empty stats`() {
        assertEquals(ComputerStats(), ComputerStatsCodec.decode(null))
        assertEquals(ComputerStats(), ComputerStatsCodec.decode(""))
        assertEquals(ComputerStats(), ComputerStatsCodec.decode("{no es json"))
    }
}
