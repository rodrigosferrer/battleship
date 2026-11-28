package com.battleship.ui.game

import com.battleship.engine.Coordinate
import com.battleship.engine.Orientation
import com.battleship.engine.Player
import com.battleship.engine.SalvoReport
import com.battleship.engine.ShipPlacement
import com.battleship.engine.ShipType
import com.battleship.engine.ShotRecord
import com.battleship.engine.ShotResult
import org.junit.Assert.assertEquals
import org.junit.Test

class SalvoGroupsTest {
    private fun at(label: String) = Coordinate.parse(label)!!

    private fun ship(type: ShipType, origin: String) = ShipPlacement(type, at(origin), Orientation.HORIZONTAL)

    private fun salvo(vararg shots: Pair<String, ShotResult>) =
        SalvoReport(Player.ONE, shots.map { (cell, result) -> ShotRecord(at(cell), result) })

    @Test
    fun `a mixed salvo groups sunk, then hits, then misses, each in firing order`() {
        val destroyer = ship(ShipType.DESTROYER, "D4")
        val groups = salvo(
            "A1" to ShotResult.Miss,
            "B7" to ShotResult.Hit,
            "E4" to ShotResult.Sunk(destroyer),
            "H9" to ShotResult.Miss,
            "J2" to ShotResult.Miss,
        ).groups()

        assertEquals(listOf(at("E4") to ShipType.DESTROYER), groups.sunk)
        assertEquals(listOf(at("B7")), groups.hits)
        assertEquals(listOf(at("A1"), at("H9"), at("J2")), groups.misses)
    }

    @Test
    fun `every sunk ship keeps its own cell`() {
        val groups = salvo(
            "C1" to ShotResult.Sunk(ship(ShipType.SUBMARINE, "A1")),
            "F5" to ShotResult.Hit,
            "E9" to ShotResult.Sunk(ship(ShipType.DESTROYER, "D9")),
        ).groups()

        assertEquals(listOf(at("C1") to ShipType.SUBMARINE, at("E9") to ShipType.DESTROYER), groups.sunk)
        assertEquals(listOf(at("F5")), groups.hits)
        assertEquals(emptyList<Coordinate>(), groups.misses)
    }

    @Test
    fun `no shot is lost or repeated`() {
        val report = salvo(
            "A1" to ShotResult.Hit,
            "A2" to ShotResult.Miss,
            "A3" to ShotResult.Hit,
            "A4" to ShotResult.Miss,
            "A5" to ShotResult.Miss,
        )
        val groups = report.groups()

        assertEquals(
            report.shots.map { it.target }.toSet(),
            (groups.sunk.map { it.first } + groups.hits + groups.misses).toSet(),
        )
        assertEquals(5, groups.sunk.size + groups.hits.size + groups.misses.size)
    }
}
