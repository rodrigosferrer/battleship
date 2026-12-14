package com.battleship.game

import com.battleship.engine.CellState
import com.battleship.engine.Coordinate
import com.battleship.engine.EngineResult
import com.battleship.engine.Fleet
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.Player
import com.battleship.engine.Special
import com.battleship.engine.SpecialShot
import com.battleship.engine.ai.ComputerPlayer
import com.battleship.engine.ai.Difficulty
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ComputerMatchTest {
    private val names = listOf("Ana", "Computadora (Normal)")

    private val allConfigs: List<GameConfig> = listOf(false, true).flatMap { repeat ->
        listOf(false, true).flatMap { touch ->
            listOf(false, true).map { salvo -> GameConfig(repeatTurnOnHit = repeat, shipsCanTouch = touch, salvo = salvo) }
        }
    }

    private fun fleet(config: GameConfig, seed: Int): Fleet =
        FleetLayout.random(config, Random(seed)).toFleet().getOrNull()!!

    private fun battle(
        config: GameConfig = GameConfig.CLASSIC,
        level: Difficulty = Difficulty.NORMAL,
        first: Player = Player.ONE,
        seed: Long = 7,
    ): LocalMatch {
        val match = LocalMatch.startVsComputer(config, names, level, first, seed)
        assertFalse("contra la computadora no hay pantalla para pasar el dispositivo", match.curtain)
        assertEquals(Player.ONE, match.viewer)
        val started = match.placed(fleet(config, 1)).getOrNull()!!
        assertFalse(started.curtain)
        assertTrue(started.phase is MatchPhase.Battle)
        return started
    }

    private fun LocalMatch.state() = (phase as MatchPhase.Battle).state

    private fun LocalMatch.computerMoves(): LocalMatch = computerTurn(state().history.size).getOrNull()!!

    private fun LocalMatch.water(): Coordinate {
        val state = state()
        val rival = state.fleet(Player.TWO)!!
        val shot = state.shotsReceived(Player.TWO).map { it.target }.toSet()
        return Coordinate.all.first { rival.shipAt(it) == null && it !in shot }
    }

    @Test
    fun `with special shots the computer uses both at every level and a save keeps kits and sonar marks`() {
        val config = GameConfig(specialShots = true)
        for (level in Difficulty.entries) {
            var match = battle(config, level, seed = 21)
            val person = Random(5)
            var saved = false
            while (!match.state().isOver) {
                val state = match.state()
                match = if (state.currentPlayer == Player.TWO) match.computerMoves() else {
                    // La persona usa el sonar al empezar y después dispara al azar.
                    if (Special.SONAR in state.specialsLeft(Player.ONE)) match.fire(SpecialShot(Special.SONAR, Coordinate(4, 4))).getOrNull()!!
                    else {
                        val open = state.targetBoard(Player.ONE).let { board ->
                            Coordinate.all.filter { board[it] == CellState.Water || board[it] is CellState.Scanned }
                        }
                        match.fire(open.shuffled(person).take(state.shotsAllowed)).getOrNull()!!
                    }
                }
                val now = match.state()
                if (!saved && !now.isOver && now.specialsLeft(Player.TWO).size < Special.entries.size) {
                    saved = true
                    val restored = LocalMatchCodec.decode(LocalMatchCodec.encode(match)!!)!!.let { it.phase as MatchPhase.Battle }.state
                    for (player in Player.entries) {
                        assertEquals(now.specialsLeft(player), restored.specialsLeft(player))
                        assertEquals(now.targetBoard(player), restored.targetBoard(player))
                    }
                    assertTrue(restored.targetBoard(Player.ONE).rows.flatten().any { it is CellState.Scanned })
                }
            }
            val used = match.state().history.filter { it.shooter == Player.TWO }.mapNotNull { it.special?.kind }
            assertEquals("$level", Special.entries.toSet(), used.toSet())
            assertEquals("$level", used.size, used.toSet().size)
        }
    }

    @Test
    fun `only the person places and the computer fleet comes from the seed`() {
        val a = battle(seed = 11)
        val b = battle(seed = 11)
        val c = battle(seed = 12)
        assertEquals(a.state().fleet(Player.TWO), b.state().fleet(Player.TWO))
        assertNotEquals(a.state().fleet(Player.TWO), c.state().fleet(Player.TWO))
        assertEquals(fleet(GameConfig.CLASSIC, 1), a.state().fleet(Player.ONE))
    }

    @Test
    fun `after the person misses the computer plays once and the turn comes back`() {
        val match = battle().let { it.fire(listOf(it.water())).getOrNull()!! }
        assertEquals(Player.TWO, match.state().currentPlayer)
        assertFalse(match.needsHandoff)
        assertEquals("la persona sigue mirando", Player.ONE, match.viewer)
        assertSame("hide no levanta ninguna cortina", match, match.hide())

        val after = match.computerMoves()
        assertEquals(2, after.state().history.size)
        assertEquals(Player.TWO, after.state().history.last().shooter)
        assertEquals(after.state().history.last(), (after.phase as MatchPhase.Battle).lastReport)
        assertFalse(after.curtain)
        assertEquals(Player.ONE, after.viewer)
    }

    @Test
    fun `computer turn is ignored when it is not its turn or the history already moved`() {
        val start = battle()
        assertSame("turno de la persona", start, start.computerTurn(0).getOrNull())

        val waiting = start.fire(listOf(start.water())).getOrNull()!!
        assertSame("historial viejo", waiting, waiting.computerTurn(0).getOrNull())
        val once = waiting.computerTurn(1).getOrNull()!!
        val twice = once.computerTurn(1).getOrNull()!!
        assertSame(once, twice)
        assertEquals(2, twice.state().history.size)
    }

    @Test
    fun `the person cannot fire during the computer turn`() {
        val waiting = battle().let { it.fire(listOf(it.water())).getOrNull()!! }
        val result = waiting.fire(listOf(waiting.water()))
        assertTrue(result is EngineResult.Err)
    }

    @Test
    fun `with salvos the computer fires one shot per ship it has afloat`() {
        val config = GameConfig(salvo = true)
        var match = battle(config)
        repeat(6) {
            val state = match.state()
            if (state.isOver) return
            if (state.currentPlayer == Player.ONE) {
                val free = Coordinate.all.filter { c -> state.shotsReceived(Player.TWO).none { it.target == c } }
                match = match.fire(free.take(state.shotsAllowed)).getOrNull()!!
            } else {
                val expected = minOf(state.shipsAfloat(Player.TWO), 100 - state.shotsReceived(Player.ONE).size)
                match = match.computerMoves()
                assertEquals(expected, match.state().history.last().shots.size)
            }
        }
    }

    @Test
    fun `with repeat on hit the computer keeps firing after a hit`() {
        val config = GameConfig(repeatTurnOnHit = true)
        var keptTurn = false
        for (seed in 1L..40L) {
            var match = battle(config, Difficulty.EXTREME, Player.TWO, seed)
            while (!match.state().isOver && match.state().currentPlayer == Player.TWO) {
                match = match.computerMoves()
                val last = match.state().history.last()
                if (last.hits > 0 && !match.state().isOver) {
                    assertEquals(Player.TWO, match.state().currentPlayer)
                    keptTurn = true
                } else if (!match.state().isOver) {
                    assertEquals(Player.ONE, match.state().currentPlayer)
                }
            }
            if (keptTurn) break
        }
        assertTrue("alguna semilla acierta en el primer turno", keptTurn)
    }

    @Test
    fun `saving and restoring during the computer turn produces a single computer turn`() {
        val waiting = battle(level = Difficulty.EXTREME).let { it.fire(listOf(it.water())).getOrNull()!! }
        val size = waiting.state().history.size
        val restored = LocalMatchCodec.decode(LocalMatchCodec.encode(waiting)!!)!!
        assertFalse(restored.curtain)
        assertEquals(Player.ONE, restored.viewer)
        assertEquals(waiting.computer, restored.computer)
        assertNull((restored.phase as MatchPhase.Battle).lastReport)

        // Al volver se dispara una vez; una segunda llamada con el mismo historial no hace nada.
        val played = restored.computerTurn(size).getOrNull()!!.computerTurn(size).getOrNull()!!
        assertEquals(size + 1, played.state().history.size)
        assertEquals("mismos tiros que sin cerrar la app", waiting.computerMoves().state().history, played.state().history)
    }

    @Test
    fun `codec round trips placement and battle against the computer`() {
        val config = GameConfig(repeatTurnOnHit = true, salvo = true)
        val placing = LocalMatch.startVsComputer(config, names, Difficulty.HARD, Player.TWO, 99)
        val decodedPlacing = LocalMatchCodec.decode(LocalMatchCodec.encode(placing)!!)
        assertEquals(placing, decodedPlacing)

        val started = placing.placed(fleet(config, 3)).getOrNull()!!
        val decoded = LocalMatchCodec.decode(LocalMatchCodec.encode(started)!!)!!
        assertEquals(started.id, decoded.id)
        assertEquals(started.state(), decoded.state())
        assertEquals(started.computer, decoded.computer)
        assertEquals(started.names, decoded.names)
        assertFalse(decoded.curtain)
    }

    @Test
    fun `old saves without id still decode and rematch gets a fresh id`() {
        val started = battle(level = Difficulty.HARD)
        val legacyEncoded = LocalMatchCodec.encode(started)!! - "id"
        val decoded = LocalMatchCodec.decode(legacyEncoded)!!
        assertTrue(decoded.id.isNotBlank())
        assertTrue(decoded.countsAsLossOnAbandon)

        val rematch = started.rematch(seed = 8)
        assertNotEquals(started.id, rematch.id)
        assertFalse("en colocación no cuenta como derrota al abandonar", rematch.countsAsLossOnAbandon)
    }

    @Test
    fun `two-person saves still decode without a computer`() {
        val match = LocalMatch.start(GameConfig.CLASSIC, listOf("Ana", "Beto"))
        val decoded = LocalMatchCodec.decode(LocalMatchCodec.encode(match)!!)!!
        assertNull(decoded.computer)
        assertTrue(decoded.curtain)
        assertFalse(LocalMatchCodec.encode(match)!!.containsKey("opponent"))
    }

    @Test
    fun `rematch keeps level and variants, alternates who starts and changes the computer fleet`() {
        val config = GameConfig(shipsCanTouch = true, salvo = true)
        val first = battle(config, Difficulty.EXTREME, Player.ONE, seed = 5)
        val rematch = first.rematch(seed = 6)
        assertEquals(Difficulty.EXTREME, rematch.computer!!.level)
        assertEquals(config, rematch.config)
        assertEquals(names, rematch.names)
        assertEquals(Player.TWO, rematch.firstPlayer)
        assertFalse(rematch.curtain)
        val second = rematch.placed(fleet(config, 1)).getOrNull()!!
        assertEquals(Player.TWO, second.state().currentPlayer)
        assertNotEquals(first.state().fleet(Player.TWO), second.state().fleet(Player.TWO))
        assertEquals(Player.ONE, second.rematch(seed = 7).firstPlayer)
    }

    @Test
    fun `a full seeded game reaches the end in every level and every variant combination`() {
        for (level in Difficulty.entries) for (config in allConfigs) {
            val person = ComputerPlayer(Difficulty.EASY, seed = 3)
            var match = battle(config, level, Player.ONE, seed = 42)
            var guard = 0
            while (match.phase is MatchPhase.Battle && guard++ < 400) {
                val state = match.state()
                match = when {
                    state.isOver -> match.finish()
                    state.currentPlayer == Player.ONE ->
                        match.fire(person.chooseShots(state, Player.ONE).getOrNull()!!).getOrNull()!!
                    else -> match.computerMoves()
                }
                assertFalse("$level $config", match.curtain)
                assertEquals(Player.ONE, match.viewer ?: Player.ONE)
            }
            assertTrue("$level $config llega al final", match.phase is MatchPhase.Finished)
            assertNull("las terminadas no se guardan", LocalMatchCodec.encode(match))
        }
    }
}
