package com.battleship.engine

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ForbiddenZoneTest {
    private val noTouchConfigs = GameConfig.ALL.filter { !it.shipsCanTouch }

    @Test
    fun cruiserOnC3E3ForbidsTheTwelveWaterCellsAround() {
        val layout = FleetLayout.empty(GameConfig.CLASSIC).place(ship(ShipType.CRUISER, "C3")).ok()
        val expected = listOf("B2", "C2", "D2", "E2", "F2", "B3", "F3", "B4", "C4", "D4", "E4", "F4")
            .map(::c).toSet()
        assertEquals(expected, layout.forbiddenZone())
    }

    @Test
    fun zoneIsClippedToTheBoardInCorners() {
        val layout = FleetLayout.empty(GameConfig.CLASSIC).place(ship(ShipType.DESTROYER, "A1")).ok()
        assertEquals(listOf("A2", "B2", "C2", "C1").map(::c).toSet(), layout.forbiddenZone())
    }

    @Test
    fun noZoneWhenShipsCanTouch() {
        for (config in GameConfig.ALL.filter { it.shipsCanTouch }) {
            repeat(5) { seed ->
                assertTrue(FleetLayout.random(config, Random(seed)).forbiddenZone().isEmpty())
            }
        }
    }

    @Test
    fun exceptedShipProjectsNoZone() {
        val layout = FleetLayout.empty(GameConfig.CLASSIC).place(ship(ShipType.CRUISER, "C3")).ok()
        assertTrue(layout.forbiddenZone(except = ShipType.CRUISER).isEmpty())
    }

    /**
     * Para varios armados, cada posible posición de cada barco que falta: las celdas que el motor
     * rechaza son exactamente las superpuestas más las de la zona prohibida.
     */
    @Test
    fun zoneMatchesExactlyWhatTheEngineRejectsForContact() {
        val layouts = noTouchConfigs.flatMap { config ->
            (0 until 6).map { FleetLayout.random(config, Random(it)) } +
                FleetLayout.empty(config).place(ship(ShipType.CRUISER, "C3")).ok()
        }
        for (full in layouts) {
            for (missing in ShipType.entries) {
                val layout = full.remove(missing)
                val zone = layout.forbiddenZone()
                val occupied = layout.ships.flatMap { it.cells }.toSet()
                assertTrue("la zona no incluye celdas ocupadas", zone.none { it in occupied })
                for (origin in Coordinate.all) for (orientation in Orientation.entries) {
                    val candidate = ShipPlacement(missing, origin, orientation)
                    if (candidate.cells.any { !it.isOn(BoardSize.CLASSIC) }) continue
                    val check = layout.check(candidate)
                    val cells = candidate.cells.toSet()
                    assertEquals("$candidate en $layout", cells.filter { it in occupied || it in zone }.toSet(), check.invalidCells)
                    assertEquals(check.invalidCells.isEmpty(), check.isValid)
                }
                // Toda celda libre está en la zona si y solo si el motor la rechaza por contacto.
                for (cell in Coordinate.all - occupied) {
                    val check = layout.check(probe(missing, cell, occupied))
                    val rejected = check.errors.any { it is GameError.ShipsTouching } && cell in check.invalidCells
                    assertEquals("celda ${cell.label}", cell in zone, rejected)
                }
            }
        }
    }

    /** Una posición del barco [type] dentro del tablero que pasa por [cell]. */
    private fun probe(type: ShipType, cell: Coordinate, occupied: Set<Coordinate>): ShipPlacement {
        val options = (0 until type.length).flatMap { offset ->
            listOf(
                ShipPlacement(type, Coordinate(cell.row, cell.column - offset), Orientation.HORIZONTAL),
                ShipPlacement(type, Coordinate(cell.row - offset, cell.column), Orientation.VERTICAL),
            )
        }.filter { p -> p.cells.all { it.isOn(BoardSize.CLASSIC) } }
        return options.firstOrNull { p -> p.cells.none { it in occupied } } ?: options.first()
    }
}
