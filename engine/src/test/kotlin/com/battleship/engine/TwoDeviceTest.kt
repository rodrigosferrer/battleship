package com.battleship.engine

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dos dispositivos que solo conocen su flota e intercambian mensajes JSON. */
class TwoDeviceTest {
    private fun send(message: GameMessage): GameMessage =
        EngineJson.decodeMessage(EngineJson.encodeMessage(message)).ok()

    @Test
    fun devicesStayInSyncWithALocalGameUsingOnlyMessages() {
        for (config in GameConfig.ALL) for (seed in 0 until 5) {
            val random = Random(seed)
            val fleetOne = FleetLayout.random(config, random).toFleet().ok()
            val fleetTwo = FleetLayout.random(config, random).toFleet().ok()
            val setup = send(GameMessage.Setup(config, Player.TWO)) as GameMessage.Setup
            var local = GameState.start(config, fleetOne, fleetTwo, Player.TWO).ok()
            var deviceOne = GameState.start(setup.config, fleetOne, null, setup.firstPlayer).ok()
            var deviceTwo = GameState.start(setup.config, null, fleetTwo, setup.firstPlayer).ok()
            while (!local.isOver) {
                val shooter = local.currentPlayer!!
                val (shooterDevice, defenderDevice) =
                    if (shooter == Player.ONE) deviceOne to deviceTwo else deviceTwo to deviceOne
                val wanted = randomSalvo(local, random)

                val salvo = shooterDevice.validateSalvo(shooter, wanted.shots).ok()
                val fire = send(GameMessage.Fire(salvo)) as GameMessage.Fire
                val answered = defenderDevice.resolve(fire.salvo).ok()
                val report = (send(GameMessage.Report(answered.report)) as GameMessage.Report).report
                val applied = shooterDevice.applyReport(report).ok()

                val expected = local.resolve(wanted).ok()
                assertEquals(expected.report, report)
                local = expected.state
                if (shooter == Player.ONE) { deviceOne = applied; deviceTwo = answered.state }
                else { deviceTwo = applied; deviceOne = answered.state }

                for (device in listOf(deviceOne, deviceTwo)) {
                    assertEquals(local.history, device.history)
                    assertEquals(local.currentPlayer, device.currentPlayer)
                    assertEquals(local.shotsAllowed, device.shotsAllowed)
                    assertEquals(local.winner, device.winner)
                    assertEquals(local.stats(), device.stats())
                    for (viewer in Player.entries) assertEquals(local.targetBoard(viewer), device.targetBoard(viewer))
                }
                assertEquals(local.ownBoard(Player.ONE), deviceOne.ownBoard(Player.ONE))
                assertEquals(local.ownBoard(Player.TWO), deviceTwo.ownBoard(Player.TWO))
            }
            assertTrue(deviceOne.isOver && deviceTwo.isOver)
        }
    }

    @Test
    fun defenderAlsoRejectsInvalidIncomingSalvos() {
        val config = GameConfig(salvo = true)
        val deviceTwo = GameState.start(config, null, standardFleet(config)).ok()
        assertEquals(
            GameError.WrongShotCount(5, 6),
            deviceTwo.resolve(Salvo(Player.ONE, STANDARD_WATER.take(6))).err(),
        )
        assertEquals(
            GameError.NotYourTurn(Player.TWO, Player.ONE),
            deviceTwo.resolve(Salvo(Player.TWO, STANDARD_WATER.take(5))).err(),
        )
    }

    @Test
    fun shooterRejectsIncoherentReports() {
        val deviceOne = GameState.start(GameConfig.CLASSIC, standardFleet(), null).ok()
        fun report(target: String, result: ShotResult) =
            SalvoReport(Player.ONE, listOf(ShotRecord(c(target), result)))

        // Un barco no puede hundirse de un solo tiro si le faltan impactos.
        val early = deviceOne.applyReport(report("A1", ShotResult.Sunk(ship(ShipType.CARRIER, "A1"))))
        assertTrue(early.err() is GameError.InvalidReport)
        // El barco hundido tiene que contener la celda del tiro.
        var state = deviceOne.applyReport(report("C3", ShotResult.Hit)).ok()
        state = GameState(state.config, state.fleetOne, null, state.firstPlayer, state.history +
            SalvoReport(Player.TWO, listOf(ShotRecord(c("J1"), ShotResult.Miss))))
        val elsewhere = state.applyReport(report("D3", ShotResult.Sunk(ship(ShipType.DESTROYER, "A9"))))
        assertTrue(elsewhere.err() is GameError.InvalidReport)
        // Un reporte fuera de turno se rechaza.
        assertTrue(deviceOne.applyReport(SalvoReport(Player.TWO, emptyList())).err() is GameError.NotYourTurn)
        // Con la flota rival conocida, el reporte debe coincidir con ella.
        val local = localGame()
        assertTrue(local.applyReport(report("A1", ShotResult.Miss)).err() is GameError.InvalidReport)
        assertEquals(local.fire(Player.ONE, c("A1")).ok().state, local.applyReport(report("A1", ShotResult.Hit)).ok())
    }

    @Test
    fun shooterDetectsVictoryFromReportsAlone() {
        var deviceOne = GameState.start(GameConfig(repeatTurnOnHit = true), standardFleet(), null).ok()
        val rival = standardFleet()
        val hits = mutableSetOf<Coordinate>()
        for (target in STANDARD_SHIP_CELLS) {
            hits += target
            val ship = rival.shipAt(target)!!
            val result = if (ship.cells.all { it in hits }) ShotResult.Sunk(ship) else ShotResult.Hit
            deviceOne = deviceOne.applyReport(SalvoReport(Player.ONE, listOf(ShotRecord(target, result)))).ok()
        }
        assertEquals(Player.ONE, deviceOne.winner)
        assertNull(deviceOne.currentPlayer)
    }
}
