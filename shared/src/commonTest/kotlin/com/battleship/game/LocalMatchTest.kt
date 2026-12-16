package com.battleship.game

import com.battleship.engine.Coordinate
import com.battleship.engine.Fleet
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.Orientation
import com.battleship.engine.Player
import com.battleship.engine.ShipPlacement
import com.battleship.engine.ShipType
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalMatchTest {
    private val names = listOf("Ana", "Beto")

    private fun fleet(config: GameConfig, seed: Int): Fleet =
        FleetLayout.random(config, Random(seed)).toFleet().getOrNull()!!

    /** Partida ya en batalla, con la pantalla para pasar el dispositivo bajada para el primer jugador. */
    private fun battle(config: GameConfig = GameConfig.CLASSIC): LocalMatch {
        var match = LocalMatch.start(config, names)
        assertTrue(match.curtain)
        match = match.reveal().placed(fleet(config, 1)).getOrNull()!!
        assertTrue(match.curtain, "entre colocaciones se oculta todo")
        assertEquals(Player.TWO, match.viewer)
        match = match.reveal().placed(fleet(config, 2)).getOrNull()!!
        assertTrue(match.curtain)
        assertEquals(Player.ONE, match.viewer)
        return match.reveal()
    }

    private fun LocalMatch.battleState() = (phase as MatchPhase.Battle).state

    private fun LocalMatch.water(): Coordinate {
        val state = battleState()
        val shooter = state.currentPlayer!!
        val rival = state.fleet(shooter.opponent)!!
        val shot = state.shotsReceived(shooter.opponent).map { it.target }.toSet()
        return Coordinate.all.first { rival.shipAt(it) == null && it !in shot }
    }

    private fun LocalMatch.shipCell(): Coordinate {
        val state = battleState()
        val shooter = state.currentPlayer!!
        val rival = state.fleet(shooter.opponent)!!
        val shot = state.shotsReceived(shooter.opponent).map { it.target }.toSet()
        return rival.ships.flatMap { it.cells }.first { it !in shot }
    }

    @Test
    fun `after a miss the shooter keeps the screen until the next player taps`() {
        val match = battle().let { it.fire(listOf(it.water())).getOrNull()!! }
        val phase = match.phase as MatchPhase.Battle
        assertEquals(Player.TWO, phase.state.currentPlayer)
        assertEquals(Player.ONE, match.viewer, "se sigue viendo lo del que tiró")
        assertFalse(match.curtain)
        assertTrue(match.needsHandoff)

        val hidden = match.hide()
        assertTrue(hidden.curtain)
        assertEquals(Player.TWO, hidden.viewer)
        assertNull((hidden.phase as MatchPhase.Battle).lastReport)
        assertFalse(hidden.reveal().curtain)
        assertEquals(Player.TWO, hidden.reveal().viewer)
    }

    @Test
    fun `with repeat on hit a hit keeps the same player without handoff`() {
        val config = GameConfig(repeatTurnOnHit = true)
        val match = battle(config).let { it.fire(listOf(it.shipCell())).getOrNull()!! }
        assertEquals(Player.ONE, match.battleState().currentPlayer)
        assertFalse(match.needsHandoff)
        assertFalse(match.curtain)

        val missed = match.fire(listOf(match.water())).getOrNull()!!
        assertTrue(missed.needsHandoff)
    }

    @Test
    fun `salvo allows up to one shot per ship afloat and reports them together`() {
        val config = GameConfig(salvo = true, repeatTurnOnHit = true)
        val match = battle(config)
        val state = match.battleState()
        assertEquals(5, state.shotsAllowed)
        val targets = Coordinate.all.filter { state.fleet(Player.TWO)!!.shipAt(it) == null }.take(5)
        val after = match.fire(targets).getOrNull()!!
        assertEquals(5, (after.phase as MatchPhase.Battle).lastReport!!.shots.size)
        assertTrue(after.needsHandoff)

        val partial = match.fire(targets.take(2)).getOrNull()!!
        assertEquals(2, (partial.phase as MatchPhase.Battle).lastReport!!.shots.size)
        assertTrue(partial.needsHandoff)
        assertEquals(partial.battleState(), LocalMatchCodec.decode(LocalMatchCodec.encode(partial)!!)!!.battleState())
        assertNull(match.fire(emptyList()).getOrNull(), "sin tiros la salva se rechaza")
    }

    @Test
    fun `a full classic game ends with the right winner and rematch keeps rules and names`() {
        var match = battle()
        while (!match.battleState().isOver) {
            val shooter = match.battleState().currentPlayer!!
            // El jugador 1 siempre acierta; el 2 siempre tira al agua.
            val target = if (shooter == Player.ONE) match.shipCell() else match.water()
            match = match.fire(listOf(target)).getOrNull()!!
            if (match.needsHandoff) match = match.hide().reveal()
        }
        assertFalse(match.needsHandoff)
        val finished = match.finish()
        val state = (finished.phase as MatchPhase.Finished).state
        assertEquals(Player.ONE, state.winner)
        assertEquals(17, state.stats().of(Player.ONE).hits)
        assertEquals(0, state.stats().of(Player.TWO).hits)
        assertNull(LocalMatchCodec.encode(finished), "las partidas terminadas no se guardan")

        val rematch = finished.rematch()
        assertEquals(names, rematch.names)
        assertEquals(finished.config, rematch.config)
        assertEquals(Player.TWO, rematch.firstPlayer)
        assertTrue(rematch.curtain)
        assertEquals(Player.ONE, rematch.viewer)
    }

    @Test
    fun `hiding a finished game goes to the end screen`() {
        var match = battle()
        while (!match.battleState().isOver) {
            val shooter = match.battleState().currentPlayer!!
            val target = if (shooter == Player.ONE) match.shipCell() else match.water()
            match = match.fire(listOf(target)).getOrNull()!!
            if (match.needsHandoff) match = match.hide().reveal()
        }
        assertTrue(match.hide().phase is MatchPhase.Finished)
    }

    @Test
    fun `saved battle resumes behind the handoff screen for the player on turn`() {
        val config = GameConfig(shipsCanTouch = true, salvo = true)
        val match = battle(config).let { m ->
            val state = m.battleState()
            val shots = Coordinate.all.filter { state.fleet(Player.TWO)!!.shipAt(it) == null }.take(state.shotsAllowed)
            m.fire(shots).getOrNull()!!
        }
        val restored = LocalMatchCodec.decode(LocalMatchCodec.encode(match)!!)!!
        assertTrue(restored.curtain)
        assertEquals(Player.TWO, restored.viewer)
        assertEquals(names, restored.names)
        assertEquals(config, restored.config)
        assertEquals(match.battleState().history, restored.battleState().history)
        assertNull((restored.phase as MatchPhase.Battle).lastReport)
    }

    @Test
    fun `saved placement resumes with the layout in progress`() {
        val config = GameConfig.CLASSIC
        val layout = FleetLayout.empty(config).place(
            ShipPlacement(ShipType.CARRIER, Coordinate(0, 0), Orientation.HORIZONTAL)
        ).getOrNull()!!
        val first = LocalMatch.start(config, names).placed(fleet(config, 3)).getOrNull()!!
        val match = first.copy(phase = (first.phase as MatchPhase.Placing).copy(layout = layout), curtain = false)
        val restored = LocalMatchCodec.decode(LocalMatchCodec.encode(match)!!)!!
        val phase = restored.phase as MatchPhase.Placing
        assertTrue(restored.curtain)
        assertEquals(Player.TWO, phase.player)
        assertEquals(layout, phase.layout)
        assertNotNull(phase.fleetOne)
    }

    @Test
    fun `the hide ships rule is saved and restored in placement and battle`() {
        val config = GameConfig(hideUnfoundShips = true)
        val placing = LocalMatch.start(config, names).reveal()
        assertEquals("true", LocalMatchCodec.encode(placing)!!["hide_unfound"])
        assertEquals(config, LocalMatchCodec.decode(LocalMatchCodec.encode(placing)!!)!!.config)

        val match = battle(config).let { it.fire(listOf(it.water())).getOrNull()!! }
        val restored = LocalMatchCodec.decode(LocalMatchCodec.encode(match)!!)!!
        assertTrue(restored.config.hideUnfoundShips)
        assertEquals(match.battleState(), (restored.phase as MatchPhase.Battle).state)

        val off = LocalMatchCodec.encode(battle())!!
        assertEquals("false", off["hide_unfound"])
        assertFalse(LocalMatchCodec.decode(off)!!.config.hideUnfoundShips)
    }

    @Test
    fun `a save from before the hide ships rule restores with the rule off`() {
        for (config in listOf(GameConfig.CLASSIC, GameConfig(repeatTurnOnHit = true, shipsCanTouch = true, salvo = true))) {
            val match = battle(config)
            val legacy = LocalMatchCodec.encode(match)!! - "hide_unfound"
            assertFalse(legacy.getValue("state").contains("hideUnfoundShips"), "el estado guardado tampoco nombra la regla")
            val restored = LocalMatchCodec.decode(legacy)!!
            assertEquals(config, restored.config)
            assertFalse(restored.config.hideUnfoundShips)
            assertEquals(match.battleState(), (restored.phase as MatchPhase.Battle).state)
        }
    }

    @Test
    fun `corrupt saves are ignored`() {
        val good = LocalMatchCodec.encode(battle())!!
        assertNull(LocalMatchCodec.decode(emptyMap()))
        assertNull(LocalMatchCodec.decode(good + ("state" to "{no es json")))
        assertNull(LocalMatchCodec.decode(good + ("version" to "0")))
    }
}
