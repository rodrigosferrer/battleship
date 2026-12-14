package com.battleship.engine

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sonar y bomba en cruz, con la flota estándar de [Fixtures] en los dos lados. */
class SpecialShotsTest {
    private val specials = GameConfig(specialShots = true)

    private fun sonar(label: String) = SpecialShot(Special.SONAR, c(label))
    private fun bomb(label: String) = SpecialShot(Special.BOMB, c(label))

    @Test
    fun sonarCoversFourCellsAtACornerAndNineInTheMiddle() {
        val game = localGame(specials)
        assertEquals(listOf("A1", "B1", "A2", "B2").map(::c), game.specialTargets(Player.ONE, sonar("A1")))
        assertEquals(9, game.specialTargets(Player.ONE, sonar("E5")).size)
        assertEquals(6, game.specialTargets(Player.ONE, sonar("J5")).size)
    }

    @Test
    fun sonarRevealsShipCellsWithoutDamagingAnything() {
        val move = localGame(specials).fire(Player.ONE, sonar("A2")).ok()
        assertEquals(emptyList<ShotRecord>(), move.report.shots)
        val ships = move.report.scan.filter { it.ship }.map { it.target }.toSet()
        assertEquals(setOf("A1", "B1", "A3", "B3").map(::c).toSet(), ships)
        assertEquals(6, move.report.scan.size)
        val state = move.state
        assertEquals(emptyList<ShotRecord>(), state.shotsReceived(Player.TWO))
        assertEquals(emptyList<ShipPlacement>(), state.sunkShips(Player.TWO))
        assertEquals(5, state.shipsAfloat(Player.TWO))
        assertEquals(PlayerStats(shots = 0, hits = 0, turns = 1), state.stats().of(Player.ONE))
        val board = state.targetBoard(Player.ONE)
        assertEquals(CellState.Scanned(true), board[c("A1")])
        assertEquals(CellState.Scanned(false), board[c("A2")])
        assertEquals(CellState.Water, board[c("A4")])
        // Las celdas barridas se pueden disparar después y el tiro reemplaza la marca.
        val shot = state.fire(Player.TWO, c("J10")).ok().state.fire(Player.ONE, c("A1")).ok()
        assertEquals(ShotResult.Hit, shot.report.shots.single().result)
        assertEquals(CellState.Hit, shot.state.targetBoard(Player.ONE)[c("A1")])
    }

    @Test
    fun sonarOnlyScansCellsNotShotYet() {
        val game = localGame(specials).fire(Player.ONE, c("A1")).ok().state.fire(Player.TWO, c("J10")).ok().state
        assertEquals(listOf("B1", "A2", "B2").map(::c), game.specialTargets(Player.ONE, sonar("A1")))
    }

    @Test
    fun bombFiresTheCrossCutAtEdgesAndCorners() {
        val game = localGame(specials)
        assertEquals(listOf("F5", "F4", "F6", "E5", "G5").map(::c), game.specialTargets(Player.ONE, bomb("F5")))
        assertEquals(4, game.specialTargets(Player.ONE, bomb("F1")).size)
        assertEquals(3, game.specialTargets(Player.ONE, bomb("J10")).size)
        val move = game.fire(Player.ONE, bomb("J10")).ok()
        assertEquals(listOf("J10", "J9", "I10").map(::c), move.report.shots.map { it.target })
        assertEquals(PlayerStats(shots = 3, hits = 0, turns = 1), move.state.stats().of(Player.ONE))
    }

    @Test
    fun bombSkipsCellsAlreadyShotAndNeedsAtLeastOne() {
        var game = localGame(specials.copy(salvo = true))
        game = game.fire(Player.ONE, listOf("J10", "J9", "I10", "H1", "H2").map(::c)).ok().state
        game = game.fire(Player.TWO, listOf("J1", "J2", "J3", "J4", "J5").map(::c)).ok().state
        assertEquals(GameError.SpecialWithoutTargets(c("J10")), game.fire(Player.ONE, bomb("J10")).err())
        assertEquals(listOf("I9", "I8", "H9").map(::c), game.specialTargets(Player.ONE, bomb("I9")))
    }

    @Test
    fun bombThatSinksAShipReportsSunk() {
        val move = localGame(specials).fire(Player.ONE, bomb("A9")).ok()
        val results = move.report.shots.map { it.result }
        assertEquals(listOf(ShotResult.Hit, ShotResult.Miss, ShotResult.Miss), results.take(3))
        assertEquals(ShotResult.Sunk(ship(ShipType.DESTROYER, "A9")), results.last())
        assertEquals(listOf(ship(ShipType.DESTROYER, "A9")), move.state.sunkShips(Player.TWO))
        assertEquals(PlayerStats(shots = 4, hits = 2, turns = 1), move.state.stats().of(Player.ONE))
    }

    @Test
    fun eachSpecialOnlyOncePerPlayerPerGame() {
        var game = localGame(specials)
        assertEquals(Special.entries, game.specialsLeft(Player.ONE))
        game = game.fire(Player.ONE, sonar("E5")).ok().state
        assertEquals(listOf(Special.BOMB), game.specialsLeft(Player.ONE))
        assertEquals(Special.entries, game.specialsLeft(Player.TWO))
        game = game.fire(Player.TWO, sonar("E5")).ok().state
        assertEquals(GameError.SpecialUnavailable(Special.SONAR), game.fire(Player.ONE, sonar("H8")).err())
        game = game.fire(Player.ONE, bomb("H8")).ok().state
        game = game.fire(Player.TWO, c("J10")).ok().state
        assertEquals(emptyList<Special>(), game.specialsLeft(Player.ONE))
        assertEquals(GameError.SpecialUnavailable(Special.BOMB), game.fire(Player.ONE, bomb("H2")).err())
    }

    @Test
    fun specialsAreRejectedWhenTheRuleIsOff() {
        val game = localGame()
        assertEquals(emptyList<Special>(), game.specialsLeft(Player.ONE))
        assertEquals(GameError.SpecialUnavailable(Special.SONAR), game.fire(Player.ONE, sonar("E5")).err())
        assertEquals(GameError.SpecialUnavailable(Special.BOMB), game.fire(Player.ONE, bomb("E5")).err())
    }

    @Test
    fun withSalvoASpecialUsesTheWholeTurn() {
        val config = specials.copy(salvo = true)
        val bombed = localGame(config).fire(Player.ONE, bomb("F5")).ok()
        assertEquals(5, bombed.report.shots.size)
        assertEquals(Player.TWO, bombed.state.currentPlayer)
        val scanned = bombed.state.fire(Player.TWO, sonar("E5")).ok()
        assertEquals(1, scanned.state.history.count { it.shooter == Player.TWO })
        assertEquals(Player.ONE, scanned.state.currentPlayer)
    }

    @Test
    fun repeatTurnRepeatsAfterABombHitButNeverAfterASonar() {
        val config = specials.copy(repeatTurnOnHit = true)
        assertEquals(Player.ONE, localGame(config).fire(Player.ONE, bomb("A9")).ok().state.currentPlayer)
        assertEquals(Player.TWO, localGame(config).fire(Player.ONE, bomb("H5")).ok().state.currentPlayer)
        assertEquals(Player.TWO, localGame(config).fire(Player.ONE, sonar("B2")).ok().state.currentPlayer)
    }

    @Test
    fun sonarShipCellsStayOnTheDiscoveredBoardWhenTheGameEnds() {
        var game = localGame(specials.copy(hideUnfoundShips = true))
        game = game.fire(Player.ONE, sonar("J10")).ok().state
        game = game.fire(Player.TWO, sonar("B2")).ok().state
        for (cell in STANDARD_SHIP_CELLS) {
            game = game.fire(Player.ONE, cell).ok().state
            if (!game.isOver) game = game.fire(Player.TWO, STANDARD_WATER[game.history.size / 2]).ok().state
        }
        assertEquals(Player.ONE, game.winner)
        // Lo que descubrió el perdedor: su sonar marcó barco en A1, B1, A3 y B3 sin dispararles.
        val discovered = game.targetBoard(Player.TWO)
        for (cell in listOf("A1", "B1", "A3", "B3")) assertEquals(CellState.Scanned(true), discovered[c(cell)])
        assertEquals(CellState.Scanned(false), discovered[c("C2")])
    }

    @Test
    fun aBombWithOtherCellsThanItsCrossIsRejected() {
        val game = localGame(specials)
        val wrong = Salvo(Player.ONE, listOf("F5", "F4").map(::c), bomb("F5"))
        assertEquals(GameError.SpecialTargetsMismatch(game.specialTargets(Player.ONE, bomb("F5")), wrong.shots), game.resolve(wrong).err())
        assertEquals(
            GameError.SpecialTargetsMismatch(emptyList(), listOf(c("F5"))),
            game.resolve(Salvo(Player.ONE, listOf(c("F5")), sonar("F5"))).err(),
        )
    }

    @Test
    fun twoDevicesStayInSyncWithSpecialsAndRestoreFromJson() {
        for (base in GameConfig.ALL) for (seed in 0 until 3) {
            val config = base.copy(specialShots = true)
            val random = Random(seed)
            val fleetOne = FleetLayout.random(config, random).toFleet().ok()
            val fleetTwo = FleetLayout.random(config, random).toFleet().ok()
            var local = GameState.start(config, fleetOne, fleetTwo).ok()
            var deviceOne = GameState.start(config, fleetOne, null).ok()
            var deviceTwo = GameState.start(config, null, fleetTwo).ok()
            while (!local.isOver) {
                val shooter = local.currentPlayer!!
                val (mine, theirs) = if (shooter == Player.ONE) deviceOne to deviceTwo else deviceTwo to deviceOne
                val left = local.specialsLeft(shooter)
                val special = left.takeIf { it.isNotEmpty() && random.nextInt(4) == 0 }?.let { kinds ->
                    val shot = local.shotsReceived(shooter.opponent).map { it.target }.toSet()
                    SpecialShot(kinds.random(random), Coordinate.all.filter { it !in shot }.random(random))
                }
                val salvo = if (special != null) mine.validateSpecial(shooter, special).ok()
                else mine.validateSalvo(shooter, randomSalvo(local, random).shots).ok()
                val fire = EngineJson.decodeMessage(EngineJson.encodeMessage(GameMessage.Fire(salvo))).ok() as GameMessage.Fire
                val answered = theirs.resolve(fire.salvo).ok()
                val sent = EngineJson.decodeMessage(EngineJson.encodeMessage(GameMessage.Report(answered.report))).ok()
                val report = (sent as GameMessage.Report).report
                assertEquals(salvo, report.salvo)
                val applied = mine.applyReport(report).ok()
                val expected = local.resolve(salvo).ok()
                assertEquals(expected.report, report)
                local = expected.state
                if (shooter == Player.ONE) { deviceOne = applied; deviceTwo = answered.state } else { deviceTwo = applied; deviceOne = answered.state }
                for (device in listOf(deviceOne, deviceTwo)) {
                    for (viewer in Player.entries) assertEquals(local.targetBoard(viewer), device.targetBoard(viewer))
                    assertEquals(local.stats(), device.stats())
                    for (p in Player.entries) assertEquals(local.specialsLeft(p), device.specialsLeft(p))
                }
            }
            assertTrue(local.history.any { it.special != null })
            for (state in listOf(local, deviceOne, deviceTwo)) {
                assertEquals(state, EngineJson.decodeState(EngineJson.encodeState(state)).ok())
            }
        }
    }

    @Test
    fun aSonarReportThatScansOtherCellsIsRejected() {
        val config = specials
        val owner = GameState.start(config, standardFleet(config), null).ok()
        val defender = GameState.start(config, null, standardFleet(config)).ok()
        val report = defender.resolve(owner.validateSpecial(Player.ONE, sonar("A2")).ok()).ok().report
        assertEquals(report.salvo, owner.validateSpecial(Player.ONE, sonar("A2")).ok())
        assertTrue(owner.applyReport(report) is EngineResult.Ok)
        val forged = report.copy(scan = report.scan.drop(1))
        assertTrue(owner.applyReport(forged).err() is GameError.InvalidReport)
    }
}
