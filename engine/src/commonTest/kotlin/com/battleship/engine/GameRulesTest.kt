package com.battleship.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GameRulesTest {
    @Test
    fun gameNeedsAtLeastOneValidFleet() {
        assertEquals(GameError.NoFleetKnown, GameState.start(GameConfig.CLASSIC, null, null).err())
        assertEquals(Player.TWO, GameState.start(GameConfig.CLASSIC, standardFleet(), null, Player.TWO).ok().currentPlayer)
    }

    @Test
    fun onlyThePlayerOnTurnCanShootAndStateIsUnchanged() {
        val game = localGame()
        val result = game.fire(Player.TWO, c("A1"))
        assertEquals(GameError.NotYourTurn(Player.TWO, Player.ONE), result.err())
        assertEquals(localGame(), game)
        assertEquals(Player.ONE, game.currentPlayer)
    }

    @Test
    fun shootingTheSameCellTwiceIsAnErrorAndStateIsUnchanged() {
        val config = GameConfig(repeatTurnOnHit = true)
        val afterHit = localGame(config).fire(Player.ONE, c("A1")).ok().state
        val before = afterHit.copy()
        assertEquals(GameError.CellAlreadyShot(c("A1")), afterHit.fire(Player.ONE, c("A1")).err())
        assertEquals(before, afterHit)
        assertEquals(1, afterHit.history.size)
    }

    @Test
    fun shotsOutsideTheBoardAreRejected() {
        val game = localGame()
        assertEquals(GameError.ShotOutOfBounds(Coordinate(10, 0)), game.fire(Player.ONE, Coordinate(10, 0)).err())
        assertEquals(GameError.ShotOutOfBounds(Coordinate(0, -1)), game.fire(Player.ONE, Coordinate(0, -1)).err())
    }

    @Test
    fun classicRulesPassTheTurnAfterEveryShot() {
        var game = localGame()
        game = game.fire(Player.ONE, c("A1")).ok().state // impacto
        assertEquals(Player.TWO, game.currentPlayer)
        game = game.fire(Player.TWO, c("J1")).ok().state // agua
        assertEquals(Player.ONE, game.currentPlayer)
        game = game.fire(Player.ONE, c("A9")).ok().state
        game = game.fire(Player.TWO, c("J2")).ok().state
        game = game.fire(Player.ONE, c("B9")).ok().state // hundido
        assertEquals(Player.TWO, game.currentPlayer)
    }

    @Test
    fun repeatTurnKeepsTheTurnOnHitOrSunkAndPassesOnWater() {
        var game = localGame(GameConfig(repeatTurnOnHit = true))
        val hit = game.fire(Player.ONE, c("A9")).ok()
        assertEquals(ShotResult.Hit, hit.report.shots.single().result)
        assertEquals(Player.ONE, hit.state.currentPlayer)
        val sunk = hit.state.fire(Player.ONE, c("B9")).ok()
        assertTrue(sunk.report.shots.single().result is ShotResult.Sunk)
        assertEquals(Player.ONE, sunk.state.currentPlayer)
        game = sunk.state.fire(Player.ONE, c("J1")).ok().state
        assertEquals(Player.TWO, game.currentPlayer)
    }

    @Test
    fun lastHitOnAShipReportsItSunkWithTheShipIdentified() {
        var game = localGame()
        val results = mutableListOf<ShotResult>()
        for ((i, cell) in listOf("A5", "B5", "C5").withIndex()) {
            val move = game.fire(Player.ONE, c(cell)).ok()
            results += move.report.shots.single().result
            game = move.state.fire(Player.TWO, STANDARD_WATER[i]).ok().state
        }
        assertEquals(ShotResult.Hit, results[0])
        assertEquals(ShotResult.Hit, results[1])
        assertEquals(ShotResult.Sunk(ship(ShipType.CRUISER, "A5")), results[2])
        assertEquals(listOf(ShipType.CRUISER), game.sunkShips(Player.TWO).map { it.type })
        assertEquals(4, game.shipsAfloat(Player.TWO))
    }

    @Test
    fun sinkingTheWholeFleetEndsTheGameWithClassicStats() {
        // J1 sigue a P1 disparando las 17 celdas de barcos; P2 solo dispara al agua.
        var game = localGame()
        for ((i, target) in STANDARD_SHIP_CELLS.withIndex()) {
            assertFalse(game.isOver)
            game = game.fire(Player.ONE, target).ok().state
            if (i < STANDARD_SHIP_CELLS.lastIndex) game = game.fire(Player.TWO, STANDARD_WATER[i]).ok().state
        }
        assertTrue(game.isOver)
        assertEquals(Player.ONE, game.winner)
        assertNull(game.currentPlayer)
        assertEquals(0, game.shotsAllowed)
        val stats = game.stats()
        assertEquals(Player.ONE, stats.winner)
        assertEquals(33, stats.totalTurns)
        assertEquals(PlayerStats(shots = 17, hits = 17, turns = 17), stats.of(Player.ONE))
        assertEquals(PlayerStats(shots = 16, hits = 0, turns = 16), stats.of(Player.TWO))
        assertEquals(100.0, stats.of(Player.ONE).accuracy, 0.0)
        assertEquals(0.0, stats.of(Player.TWO).accuracy, 0.0)
    }

    @Test
    fun statsWithRepeatTurnCountRunsOfControlAsTurns() {
        var game = localGame(GameConfig(repeatTurnOnHit = true))
        game = game.fire(Player.ONE, c("J1")).ok().state // agua: pasa
        game = game.fire(Player.TWO, c("A1")).ok().state // impacto: sigue
        game = game.fire(Player.TWO, c("J1")).ok().state // agua: pasa
        for (target in STANDARD_SHIP_CELLS) game = game.fire(Player.ONE, target).ok().state
        assertEquals(Player.ONE, game.winner)
        val stats = game.stats()
        assertEquals(3, stats.totalTurns)
        assertEquals(PlayerStats(shots = 18, hits = 17, turns = 2), stats.of(Player.ONE))
        assertEquals(PlayerStats(shots = 2, hits = 1, turns = 1), stats.of(Player.TWO))
        assertEquals(17 * 100.0 / 18, stats.of(Player.ONE).accuracy, 1e-9)
        assertEquals(50.0, stats.of(Player.TWO).accuracy, 0.0)
    }

    @Test
    fun anyShotAfterTheGameEndsIsRejected() {
        var game = localGame(GameConfig(repeatTurnOnHit = true))
        for (target in STANDARD_SHIP_CELLS) game = game.fire(Player.ONE, target).ok().state
        assertEquals(GameError.GameAlreadyOver, game.fire(Player.ONE, c("J1")).err())
        assertEquals(GameError.GameAlreadyOver, game.fire(Player.TWO, c("J1")).err())
    }

    @Test
    fun classicGameRejectsMoreThanOneShotPerTurn() {
        val game = localGame()
        assertEquals(1, game.shotsAllowed)
        assertEquals(GameError.WrongShotCount(1, 2), game.fire(Player.ONE, listOf(c("A1"), c("A2"))).err())
        assertEquals(GameError.WrongShotCount(1, 0), game.fire(Player.ONE, emptyList()).err())
    }

    @Test
    fun salvoShootsOneShotPerShipAfloatAndReportsTogether() {
        val config = GameConfig(salvo = true)
        var game = localGame(config)
        assertEquals(5, game.shotsAllowed)
        game = game.fire(Player.ONE, STANDARD_WATER.take(5)).ok().state
        // P2 hunde el destructor y el crucero de P1 en una sola salva.
        val sinking = listOf("A9", "B9", "A5", "B5", "C5").map(::c)
        val move = game.fire(Player.TWO, sinking).ok()
        assertEquals(
            listOf(
                ShotResult.Hit,
                ShotResult.Sunk(ship(ShipType.DESTROYER, "A9")),
                ShotResult.Hit,
                ShotResult.Hit,
                ShotResult.Sunk(ship(ShipType.CRUISER, "A5")),
            ),
            move.report.shots.map { it.result },
        )
        game = move.state
        assertEquals(3, game.shipsAfloat(Player.ONE))
        assertEquals(3, game.shotsAllowed)

        val tooMany = STANDARD_WATER.drop(5).take(4)
        assertEquals(GameError.WrongShotCount(3, 4), game.fire(Player.ONE, tooMany).err())

        val salvo = game.fire(Player.ONE, listOf(c("A1"), c("J10"), c("A3"))).ok()
        assertEquals(3, salvo.report.shots.size)
        assertEquals(listOf(ShotResult.Hit, ShotResult.Miss, ShotResult.Hit), salvo.report.shots.map { it.result })
        assertEquals(Player.TWO, salvo.state.currentPlayer)
    }

    @Test
    fun salvoAcceptsFromOneShotToTheMaximum() {
        val game = localGame(GameConfig(salvo = true))
        for (n in 1..5) {
            val move = game.fire(Player.ONE, STANDARD_WATER.take(n)).ok()
            assertEquals(n, move.report.shots.size)
            // Los tiros sin usar se pierden: los dos siguen con su máximo normal.
            assertEquals(Player.TWO, move.state.currentPlayer)
            assertEquals(5, move.state.shotsAllowed)
            val back = move.state.fire(Player.TWO, STANDARD_WATER.take(1)).ok().state
            assertEquals(Player.ONE, back.currentPlayer)
            assertEquals(5, back.shotsAllowed)
        }
        assertEquals(GameError.WrongShotCount(5, 0), game.fire(Player.ONE, emptyList()).err())
        assertEquals(GameError.WrongShotCount(5, 6), game.fire(Player.ONE, STANDARD_WATER.take(6)).err())
    }

    @Test
    fun partialSalvoWithRepeatTurnKeepsTheTurnOnlyIfAShotHits() {
        val game = localGame(GameConfig(salvo = true, repeatTurnOnHit = true))
        val hit = game.fire(Player.ONE, listOf(c("J1"), c("A1"))).ok().state
        assertEquals(Player.ONE, hit.currentPlayer)
        assertEquals(5, hit.shotsAllowed)
        assertEquals(Player.TWO, hit.fire(Player.ONE, c("J2")).ok().state.currentPlayer)
    }

    @Test
    fun salvoRejectsRepeatedCellsAndAlreadyShotCells() {
        val game = localGame(GameConfig(salvo = true))
        val repeated = listOf("J1", "J2", "J1", "J3", "J4").map(::c)
        assertEquals(GameError.RepeatedShotInSalvo(c("J1")), game.fire(Player.ONE, repeated).err())
        val next = game.fire(Player.ONE, STANDARD_WATER.take(5)).ok().state
            .fire(Player.TWO, STANDARD_WATER.take(5)).ok().state
        val again = listOf(STANDARD_WATER[0]) + STANDARD_WATER.drop(5).take(4)
        assertEquals(GameError.CellAlreadyShot(STANDARD_WATER[0]), next.fire(Player.ONE, again).err())
    }

    @Test
    fun salvoWithRepeatTurnKeepsTheTurnIfAnyShotHits() {
        val game = localGame(GameConfig(salvo = true, repeatTurnOnHit = true))
        val oneHit = game.fire(Player.ONE, STANDARD_WATER.take(4) + c("A1")).ok().state
        assertEquals(Player.ONE, oneHit.currentPlayer)
        val allWater = oneHit.fire(Player.ONE, STANDARD_WATER.drop(4).take(5)).ok().state
        assertEquals(Player.TWO, allWater.currentPlayer)
    }

    @Test
    fun salvoIsLimitedByTheCellsLeftUnshot() {
        // P1 ya disparó a 98 celdas de P2: quedan A1 (portaaviones) y A9 (destructor).
        val config = GameConfig(salvo = true)
        val fleet = standardFleet(config)
        val left = setOf(c("A1"), c("A9"))
        val shots = Coordinate.all.filter { it !in left }
        val hits = mutableSetOf<Coordinate>()
        val records = shots.map { target ->
            val ship = fleet.shipAt(target)
            if (ship == null) ShotRecord(target, ShotResult.Miss)
            else {
                hits += target
                ShotRecord(target, if (ship.cells.all { it in hits }) ShotResult.Sunk(ship) else ShotResult.Hit)
            }
        }
        val history = listOf(
            SalvoReport(Player.ONE, records),
            SalvoReport(Player.TWO, listOf(ShotRecord(c("J1"), ShotResult.Miss))),
        )
        val game = GameState(config, fleet, fleet, Player.ONE, history)
        assertEquals(5, game.shipsAfloat(Player.ONE))
        assertEquals(2, game.shotsAllowed)
        val end = game.fire(Player.ONE, left.toList()).ok().state
        assertEquals(Player.ONE, end.winner)
    }

    @Test
    fun resolvingWithoutTheDefenderFleetIsAnError() {
        val game = GameState.start(GameConfig.CLASSIC, standardFleet(), null).ok()
        assertEquals(GameError.FleetUnknown(Player.TWO), game.fire(Player.ONE, c("A1")).err())
        assertTrue(game.validateSalvo(Player.ONE, listOf(c("A1"))) is EngineResult.Ok)
    }

    @Test
    fun failedMovesReturnTheSameStateInstanceUntouched() {
        val game = localGame()
        val snapshot = EngineJson.encodeState(game)
        game.fire(Player.TWO, c("A1"))
        game.fire(Player.ONE, listOf(c("A1"), c("A2")))
        assertEquals(snapshot, EngineJson.encodeState(game))
        assertSame(Player.ONE, game.currentPlayer)
    }
}
