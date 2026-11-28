package com.battleship.game

import com.battleship.engine.Coordinate
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.Orientation
import com.battleship.engine.ShipPlacement
import com.battleship.engine.ShipType
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementDraftTest {
    private val classic = PlacementDraft(FleetLayout.empty(GameConfig.CLASSIC))

    private fun ship(type: ShipType, row: Int, column: Int, orientation: Orientation = Orientation.HORIZONTAL) =
        ShipPlacement(type, Coordinate(row, column), orientation)

    @Test
    fun `an invalid drop stays on the board in red and blocks Listo`() {
        val complete = classic.random()
        assertTrue(complete.canConfirm)
        val carrier = complete.layout.ship(ShipType.CARRIER)!!
        val overlapping = ShipPlacement(ShipType.DESTROYER, carrier.origin, carrier.orientation)
        val draft = complete.drop(overlapping)
        assertEquals(overlapping, draft.pending)
        assertFalse(draft.canConfirm)
        assertTrue(draft.check(overlapping).invalidCells.isNotEmpty())
        assertFalse("no vuelve al muelle", ShipType.DESTROYER in draft.docked)
    }

    @Test
    fun `out of bounds drop marks the cells inside the board`() {
        val draft = classic.drop(ship(ShipType.CARRIER, 0, 8))
        val check = draft.check(draft.pending!!)
        assertEquals(setOf(Coordinate(0, 8), Coordinate(0, 9)), check.invalidCells)
    }

    @Test
    fun `touching ships are invalid only when the variant forbids it`() {
        val placed = classic.drop(ship(ShipType.CARRIER, 0, 0))
        assertTrue(placed.drop(ship(ShipType.DESTROYER, 1, 5)).pending != null)
        val touching = PlacementDraft(FleetLayout.empty(GameConfig(shipsCanTouch = true)))
            .drop(ship(ShipType.CARRIER, 0, 0)).drop(ship(ShipType.DESTROYER, 1, 5))
        assertNull(touching.pending)
    }

    @Test
    fun `rotating can make a ship invalid and rotating back fixes it`() {
        val draft = classic.drop(ship(ShipType.CARRIER, 0, 6))
        val rotated = draft.rotate(ShipType.CARRIER)
        assertNull(rotated.pending)
        assertEquals(Orientation.VERTICAL, rotated.ship(ShipType.CARRIER)!!.orientation)

        val edge = classic.drop(ship(ShipType.CARRIER, 7, 0))
        val broken = edge.rotate(ShipType.CARRIER)
        assertTrue(broken.pending != null)
        assertNull(broken.rotate(ShipType.CARRIER).pending)
    }

    @Test
    fun `docking an invalid ship returns it and clears the error`() {
        val draft = classic.drop(ship(ShipType.CARRIER, 0, 8)).dock(ShipType.CARRIER)
        assertNull(draft.pending)
        assertTrue(ShipType.CARRIER in draft.docked)
    }

    @Test
    fun `random always yields a complete valid fleet for every variant`() {
        for (config in GameConfig.ALL) repeat(25) { seed ->
            val layout = FleetLayout.random(config, Random(seed))
            val draft = PlacementDraft(layout)
            assertTrue(draft.canConfirm)
            assertTrue(layout.toFleet().getOrNull() != null)
        }
    }

    @Test
    fun `reset empties the board`() {
        val draft = classic.random().reset()
        assertEquals(ShipType.entries, draft.docked)
        assertFalse(draft.canConfirm)
    }
}
