package com.battleship.ui.game

import com.battleship.engine.BoardSize
import com.battleship.engine.Coordinate
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.GameError
import com.battleship.engine.Orientation
import com.battleship.engine.ShipPlacement
import com.battleship.engine.ShipType
import com.battleship.game.PlacementDraft
import com.battleship.theme.CellContent
import com.battleship.theme.Placement
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementCellsTest {
    private fun at(label: String) = Coordinate.parse(label)!!

    private fun forbidden(draft: PlacementDraft, dragging: ShipType? = null, candidate: ShipPlacement? = null) =
        placementCells(draft, dragging, candidate).filterValues { it.placement == Placement.Forbidden }.keys

    private val cruiserC3 = ShipPlacement(ShipType.CRUISER, Coordinate(2, 2), Orientation.HORIZONTAL)

    @Test
    fun `a cruiser on C3-E3 shades the twelve water cells around it`() {
        val draft = PlacementDraft(FleetLayout.empty(GameConfig.CLASSIC)).drop(cruiserC3)
        val zone = forbidden(draft)
        assertEquals(12, zone.size)
        assertTrue(listOf("B2", "F2", "B4", "F4", "C2", "D4", "B3", "F3").all { at(it) in zone })
        val cells = placementCells(draft, null, null)
        assertTrue(cruiserC3.cells.all { cells[it]?.content is CellContent.Ship })
    }

    @Test
    fun `no shaded cells when ships can touch`() {
        for (config in GameConfig.ALL.filter { it.shipsCanTouch }) {
            repeat(4) { seed ->
                val draft = PlacementDraft(FleetLayout.random(config, Random(seed)))
                assertTrue(forbidden(draft).isEmpty())
                assertTrue(forbidden(draft.drop(cruiserC3)).isEmpty())
            }
        }
    }

    /** Las celdas sombreadas son exactamente las que el motor rechaza por contacto. */
    @Test
    fun `shaded cells are exactly the ones the engine rejects for touching`() {
        for (config in GameConfig.ALL.filter { !it.shipsCanTouch }) {
            repeat(5) { seed ->
                val full = FleetLayout.random(config, Random(seed))
                for (missing in ShipType.entries) {
                    val draft = PlacementDraft(full.remove(missing))
                    val shaded = forbidden(draft)
                    val occupied = draft.layout.ships.flatMap { it.cells }.toSet()
                    for (cell in Coordinate.all - occupied) {
                        val probe = probe(missing, cell, occupied)
                        val check = draft.check(probe)
                        val rejected = check.errors.any { it is GameError.ShipsTouching } && cell in check.invalidCells
                        assertEquals("seed $seed, ${missing.name}, ${cell.label}", rejected, cell in shaded)
                    }
                }
            }
        }
    }

    @Test
    fun `the dragged ship projects no zone and its cells over the zone turn red`() {
        val draft = PlacementDraft(FleetLayout.empty(GameConfig.CLASSIC)).drop(cruiserC3)
        // Mover el crucero: deja de proyectar su zona.
        assertTrue(forbidden(draft, ShipType.CRUISER).isEmpty())

        // Arrastrar un destructor sobre B4–C4: B4 está en la zona y C4 también.
        val destroyer = ShipPlacement(ShipType.DESTROYER, at("B4"), Orientation.HORIZONTAL)
        val cells = placementCells(draft, ShipType.DESTROYER, destroyer)
        assertEquals(Placement.Invalid, cells[at("B4")]!!.placement)
        assertEquals(Placement.Invalid, cells[at("C4")]!!.placement)
        assertEquals(Placement.Forbidden, cells[at("D4")]!!.placement)
        assertFalse(draft.drop(destroyer).canConfirm)
    }

    @Test
    fun `a pending invalid ship projects no zone`() {
        val draft = PlacementDraft(FleetLayout.empty(GameConfig.CLASSIC)).drop(cruiserC3)
            .drop(ShipPlacement(ShipType.DESTROYER, at("C4"), Orientation.HORIZONTAL))
        assertTrue(draft.pending != null)
        val zone = forbidden(draft)
        assertEquals(draft.layout.forbiddenZone() - draft.pending!!.cells.toSet(), zone)
    }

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
