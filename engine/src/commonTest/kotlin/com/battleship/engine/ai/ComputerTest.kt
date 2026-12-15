package com.battleship.engine.ai

import com.battleship.engine.BoardSize
import com.battleship.engine.Coordinate
import com.battleship.engine.EngineResult
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.GameState
import com.battleship.engine.PlacementRules
import com.battleship.engine.Player
import com.battleship.engine.ShipType
import com.battleship.engine.ok
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.measureTime

class ComputerTest {
    private fun <T> EngineResult<T>.value(): T = ok()

    /**
     * Juega una partida entre dos computadoras con flotas al azar y llama a [onTurn] antes de cada
     * salva, con el estado previo y los tiros elegidos. Devuelve el estado final.
     */
    private fun play(
        config: GameConfig,
        one: ComputerPlayer,
        two: ComputerPlayer,
        fleetSeed: Long,
        onTurn: (GameState, Player, List<Coordinate>) -> Unit = { _, _, _ -> },
    ): GameState {
        val random = Random(fleetSeed)
        var state = GameState.start(
            config,
            FleetLayout.random(config, random).toFleet().value(),
            FleetLayout.random(config, random).toFleet().value(),
            if (random.nextBoolean()) Player.ONE else Player.TWO,
        ).value()
        while (!state.isOver) {
            val shooter = state.currentPlayer!!
            val shots = (if (shooter == Player.ONE) one else two).chooseShots(state, shooter).value()
            onTurn(state, shooter, shots)
            state = state.fire(shooter, shots).value().state
        }
        return state
    }

    @Test
    fun `el barrido sin giro empieza como el método de la persona`() {
        val grid = Grid.of(BoardSize.CLASSIC)
        val first = sweepOrder(0, grid).take(8).map { grid.cellAt(it).label }
        assertEquals(listOf("D3", "G4", "F7", "C6", "F1", "I2", "H5", "E4"), first)
        assertEquals(100, sweepOrder(0, grid).toSet().size)
    }

    @Test
    fun `200 partidas por nivel y variante terminan con tiros válidos y exactos`() {
        for (config in GameConfig.ALL) for (level in Difficulty.entries) {
            repeat(200) { game ->
                val seed = game * 7919L + level.ordinal * 31L + config.hashCode()
                val final = play(config, ComputerPlayer(level, seed), ComputerPlayer(level, seed + 1), seed) { before, shooter, shots ->
                    val where = "$config / $level / partida $game"
                    assertEquals(before.shotsAllowed, shots.size, "cantidad de tiros en $where")
                    val check = before.validateSalvo(shooter, shots)
                    assertTrue(check is EngineResult.Ok, "salva rechazada en $where: ${check.errorOrNull()}")
                    val previous = before.shotsReceived(shooter.opponent).map { it.target }.toSet()
                    assertEquals(shots.size, shots.toSet().size, "celdas repetidas en $where")
                    assertTrue(shots.none { it in previous }, "repite una celda de un turno anterior en $where")
                    if (!config.shipsCanTouch && level >= Difficulty.HARD) {
                        val halo = before.sunkShips(shooter.opponent).flatMap { PlacementRules.contactZone(it, config.boardSize) }.toSet()
                        assertTrue(shots.none { it in halo }, "tiro junto a un hundido en $where: $shots")
                    }
                }
                assertTrue(final.isOver)
                assertEquals(ShipType.entries.size, final.sunkShips(final.winner!!.opponent).size)
            }
        }
    }

    @Test
    fun `en los tableros chico y grande todos los niveles juegan partidas completas y válidas`() {
        for (size in listOf(BoardSize.SMALL, BoardSize.LARGE)) for (config in GameConfig.ALL.map { it.copy(boardSize = size) }) {
            for (level in Difficulty.entries) repeat(20) { game ->
                val seed = game * 7919L + level.ordinal * 31L + config.hashCode()
                val final = play(config, ComputerPlayer(level, seed), ComputerPlayer(level, seed + 1), seed) { before, shooter, shots ->
                    val where = "$config / $level / partida $game"
                    assertEquals(before.shotsAllowed, shots.size, "cantidad de tiros en $where")
                    assertTrue(before.validateSalvo(shooter, shots) is EngineResult.Ok, "salva rechazada en $where")
                }
                assertTrue(final.isOver)
                assertEquals(size.fleet.size, final.sunkShips(final.winner!!.opponent).size)
            }
        }
    }

    @Test
    fun `elige tiros válidos sin conocer la flota rival`() {
        for (size in BoardSize.entries) for (config in GameConfig.ALL.map { it.copy(boardSize = size) }) for (level in Difficulty.entries) {
            val random = Random(level.ordinal + 10L)
            val fleetOne = FleetLayout.random(config, random).toFleet().value()
            val fleetTwo = FleetLayout.random(config, random).toFleet().value()
            var full = GameState.start(config, fleetOne, fleetTwo).value()
            var mine = GameState.start(config, fleetOne, null).value()
            val computer = ComputerPlayer(level, 99)
            val rival = ComputerPlayer(Difficulty.EASY, 5)
            while (!full.isOver) {
                if (full.currentPlayer == Player.ONE) {
                    val shots = computer.chooseShots(mine, Player.ONE).value()
                    assertEquals(shots, computer.chooseShots(full, Player.ONE).value())
                    assertTrue(mine.validateSalvo(Player.ONE, shots) is EngineResult.Ok)
                    val move = full.fire(Player.ONE, shots).value()
                    full = move.state
                    mine = mine.applyReport(move.report).value()
                } else {
                    val shots = rival.chooseShots(full, Player.TWO).value()
                    full = full.fire(Player.TWO, shots).value().state
                    mine = mine.fire(Player.TWO, shots).value().state
                }
            }
            assertEquals(full.winner, mine.winner)
        }
    }

    @Test
    fun `misma semilla y mismo estado dan los mismos tiros`() {
        for (config in GameConfig.ALL) for (level in Difficulty.entries) {
            play(config, ComputerPlayer(level, 3), ComputerPlayer(Difficulty.EASY, 4), 8) { before, shooter, shots ->
                if (shooter == Player.ONE) {
                    assertEquals(shots, ComputerPlayer(level, 3).chooseShots(before, Player.ONE).value())
                }
            }
        }
    }

    @Test
    fun `Extremo varía sus primeros cinco tiros de una semilla a otra`() {
        for (config in GameConfig.ALL) {
            val openings = (0 until 100).map { seed ->
                val shots = mutableListOf<Coordinate>()
                val state = GameState.start(
                    config,
                    FleetLayout.random(config, Random(1)).toFleet().value(),
                    FleetLayout.random(config, Random(2)).toFleet().value(),
                ).value()
                var s = state
                val computer = ComputerPlayer(Difficulty.EXTREME, seed.toLong())
                val rival = ComputerPlayer(Difficulty.EASY, 1)
                while (shots.size < 5 && !s.isOver) {
                    val shooter = s.currentPlayer!!
                    val chosen = (if (shooter == Player.ONE) computer else rival).chooseShots(s, shooter).value()
                    if (shooter == Player.ONE) shots += chosen
                    s = s.fire(shooter, chosen).value().state
                }
                shots.take(5)
            }
            val distinct = openings.groupingBy { it }.eachCount().values.count { it == 1 }
            assertTrue(distinct >= 90, "$config: solo $distinct de 100 aperturas distintas")
        }
    }

    @Test
    fun `cada turno se decide rápido en los cuatro niveles`() {
        val times = mutableListOf<Long>()
        for (config in GameConfig.ALL) for (level in Difficulty.entries) repeat(5) { game ->
            val one = ComputerPlayer(level, game.toLong())
            play(config, one, ComputerPlayer(level, game + 50L), game + 100L) { before, shooter, _ ->
                if (shooter == Player.ONE) {
                    times += measureTime { one.chooseShots(before, shooter) }.inWholeNanoseconds
                }
            }
        }
        val averageMs = times.average() / 1e6
        val maxMs = times.max() / 1e6
        println("Tiempo por turno: promedio $averageMs ms, máximo $maxMs ms en ${times.size} turnos")
        assertTrue(averageMs < 20, "promedio $averageMs ms")
        assertTrue(maxMs < 200, "máximo $maxMs ms")
    }

    @Test
    fun `no elige si no es su turno o la partida terminó`() {
        val state = GameState.start(GameConfig.CLASSIC, FleetLayout.random(GameConfig.CLASSIC, Random(1)).toFleet().value(), null).value()
        assertNotNull(ComputerPlayer(Difficulty.HARD, 1).chooseShots(state, Player.TWO).errorOrNull())
        assertEquals(1, ComputerPlayer(Difficulty.HARD, 1).chooseShots(state, Player.ONE).value().size)
    }

    @Test
    fun `ocultar barcos al final no cambia cómo juega la computadora`() {
        for (config in GameConfig.ALL) for (level in Difficulty.entries) {
            val hidden = config.copy(hideUnfoundShips = true)
            assertEquals(level.strategy(config), level.strategy(hidden))
            assertEquals(ComputerPlayer(level, 7).placeFleet(config), ComputerPlayer(level, 7).placeFleet(hidden))
            fun shots(c: GameConfig): List<List<Coordinate>> {
                val all = mutableListOf<List<Coordinate>>()
                play(c, ComputerPlayer(level, 3), ComputerPlayer(level, 4), 5L) { _, _, chosen -> all += chosen }
                return all
            }
            assertEquals(shots(config), shots(hidden), "$config $level")
        }
    }

    @Test
    fun `la flota de la computadora es válida y sale de la semilla`() {
        for (config in GameConfig.ALL) {
            val fleet = ComputerPlayer(Difficulty.EXTREME, 7).placeFleet(config)
            assertEquals(fleet, ComputerPlayer(Difficulty.EASY, 7).placeFleet(config))
            assertTrue(GameState.start(config, fleet, null) is EngineResult.Ok)
        }
    }
}
