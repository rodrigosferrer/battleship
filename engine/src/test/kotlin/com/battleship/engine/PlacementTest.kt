package com.battleship.engine

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementTest {
    private val classic = GameConfig.CLASSIC
    private val touching = GameConfig(shipsCanTouch = true)

    /** Destructor vertical en E5–E6; el resto de los casos se ubica a su alrededor. */
    private fun withDestroyer(config: GameConfig) =
        FleetLayout.empty(config).place(ship(ShipType.DESTROYER, "E5", Orientation.VERTICAL)).ok()

    @Test
    fun coordinatesUseLettersForColumnsAndNumbersForRows() {
        assertEquals(Coordinate(0, 0), c("A1"))
        assertEquals(Coordinate(9, 9), c("J10"))
        assertEquals(Coordinate(6, 1), c("b7"))
        assertEquals("C10", Coordinate(9, 2).label)
        assertEquals(null, Coordinate.parse("K1"))
        assertEquals(null, Coordinate.parse("A11"))
        assertEquals(null, Coordinate.parse("A0"))
        assertEquals(100, Coordinate.all.size)
    }

    @Test
    fun coordinatesFollowTheBoardSize() {
        assertEquals(Coordinate(7, 7), Coordinate.parse("H8", BoardSize.SMALL))
        assertEquals("H8", Coordinate(7, 7).label)
        assertEquals(Coordinate(11, 11), Coordinate.parse("L12", BoardSize.LARGE))
        assertEquals("L12", Coordinate(11, 11).label)
        assertEquals(null, Coordinate.parse("I1", BoardSize.SMALL))
        assertEquals(null, Coordinate.parse("A9", BoardSize.SMALL))
        assertEquals(null, Coordinate.parse("M1", BoardSize.LARGE))
        assertEquals(null, Coordinate.parse("A13", BoardSize.LARGE))
        assertEquals(listOf(64, 100, 144), BoardSize.entries.map { it.coordinates.size })
    }

    @Test
    fun smallFleetHasFourShipsAndNoCarrier() {
        val fleet = BoardSize.SMALL.fleet
        assertEquals(4, fleet.size)
        assertFalse(ShipType.CARRIER in fleet)
        assertEquals(ShipType.entries, BoardSize.LARGE.fleet)
        val small = GameConfig(boardSize = BoardSize.SMALL)
        val layout = FleetLayout.random(small, Random(1))
        assertEquals(fleet.toSet(), layout.ships.map { it.type }.toSet())
        val carrier = ship(ShipType.CARRIER, "A1")
        assertTrue(Fleet.create(small, layout.ships + carrier).err() is GameError.ShipNotInFleet)
        assertTrue(Fleet.create(GameConfig(boardSize = BoardSize.LARGE), layout.ships).err() is GameError.IncompleteFleet)
    }

    @Test
    fun shipsMustFitTheChosenBoard() {
        val small = FleetLayout.empty(GameConfig(boardSize = BoardSize.SMALL))
        assertTrue(small.check(ship(ShipType.BATTLESHIP, "F1")).isOutOfBounds)
        assertFalse(small.check(ship(ShipType.BATTLESHIP, "E8")).isOutOfBounds)
        val large = FleetLayout.empty(GameConfig(boardSize = BoardSize.LARGE))
        assertFalse(large.check(ship(ShipType.CARRIER, "H12")).isOutOfBounds)
        assertTrue(large.check(ship(ShipType.CARRIER, "I12")).isOutOfBounds)
    }

    @Test
    fun classicFleetHasFiveShips() {
        assertEquals(listOf(5, 4, 3, 3, 2), ShipType.entries.map { it.length })
    }

    @Test
    fun adjacentShipsAreRejectedWhenTouchingIsOffIncludingDiagonals() {
        // Submarinos horizontales que tocan al destructor E5–E6 en cada una de sus diez celdas
        // vecinas (D4…F7), sin superponerse.
        val candidates = listOf("B4", "E4", "F4", "B5", "F5", "B6", "F6", "B7", "E7", "F7")
            .map { ship(ShipType.SUBMARINE, it) }
        for (candidate in candidates) {
            val label = candidate.origin.label
            val layout = withDestroyer(classic)
            val result = layout.place(candidate)
            assertTrue("$label debería rechazarse", result.err() is GameError.ShipsTouching)
            assertTrue(layout.check(candidate).invalidCells.isNotEmpty())
        }
    }

    @Test
    fun diagonalOnlyContactIsRejectedOnAllFourCorners() {
        // Cruceros de 1 celda de contacto, solo en diagonal con E5–E6.
        val diagonals = listOf(
            ship(ShipType.CRUISER, "F2", Orientation.VERTICAL) to "F4", // arriba a la derecha
            ship(ShipType.CRUISER, "B4") to "D4", // arriba a la izquierda
            ship(ShipType.CRUISER, "F7") to "F7", // abajo a la derecha
            ship(ShipType.CRUISER, "B7") to "D7", // abajo a la izquierda
        )
        for ((candidate, contact) in diagonals) {
            val classicCheck = withDestroyer(classic).check(candidate)
            assertEquals(listOf(GameError.ShipsTouching(ShipType.CRUISER, ShipType.DESTROYER)), classicCheck.errors)
            assertEquals(setOf(c(contact)), classicCheck.invalidCells)
            assertTrue(withDestroyer(touching).place(candidate) is EngineResult.Ok)
        }
    }

    @Test
    fun adjacentShipsAreAcceptedWhenTouchingIsOn() {
        val layout = withDestroyer(touching)
        assertTrue(layout.place(ship(ShipType.CRUISER, "F5", Orientation.VERTICAL)) is EngineResult.Ok)
        assertTrue(layout.place(ship(ShipType.CRUISER, "E7", Orientation.VERTICAL)) is EngineResult.Ok)
        assertTrue(layout.place(ship(ShipType.CRUISER, "F7")) is EngineResult.Ok)
    }

    @Test
    fun outOfBoundsIsRejectedInEveryConfig() {
        for (config in GameConfig.ALL) {
            val layout = FleetLayout.empty(config)
            val offRight = ship(ShipType.CARRIER, "G1") // G–K
            val offBottom = ship(ShipType.BATTLESHIP, "A8", Orientation.VERTICAL) // 8–11
            val negative = ShipPlacement(ShipType.DESTROYER, Coordinate(-1, 0), Orientation.VERTICAL)
            for (candidate in listOf(offRight, offBottom, negative)) {
                assertEquals(GameError.ShipOutOfBounds(candidate.type), layout.place(candidate).err())
                val check = layout.check(candidate)
                assertTrue(check.isOutOfBounds)
                assertEquals(candidate.cells.filter { it.isOn(BoardSize.CLASSIC) }.toSet(), check.invalidCells)
            }
            assertTrue(layout.place(ship(ShipType.CARRIER, "F10")) is EngineResult.Ok)
        }
    }

    @Test
    fun overlapIsRejectedInEveryConfig() {
        for (config in GameConfig.ALL) {
            val layout = withDestroyer(config)
            val crossing = ship(ShipType.CARRIER, "C6")
            assertEquals(GameError.ShipsOverlap(ShipType.CARRIER, ShipType.DESTROYER), layout.place(crossing).err())
            assertTrue(c("E6") in layout.check(crossing).invalidCells)
        }
    }

    @Test
    fun shipsCanBeMovedAndRotatedWithoutCollidingWithThemselves() {
        var layout = FleetLayout.empty(classic).place(ship(ShipType.CARRIER, "A1")).ok()
        layout = layout.rotate(ShipType.CARRIER).ok()
        assertEquals(Orientation.VERTICAL, layout.ship(ShipType.CARRIER)!!.orientation)
        layout = layout.move(ShipType.CARRIER, c("B1")).ok()
        assertEquals(c("B1"), layout.ship(ShipType.CARRIER)!!.origin)
        assertEquals(1, layout.ships.size)
        assertEquals(GameError.ShipNotPlaced(ShipType.CRUISER), layout.rotate(ShipType.CRUISER).err())
    }

    @Test
    fun invalidMoveOrRotationKeepsTheLayout() {
        val layout = FleetLayout.empty(classic).place(ship(ShipType.CARRIER, "A10")).ok()
        assertEquals(GameError.ShipOutOfBounds(ShipType.CARRIER), layout.rotate(ShipType.CARRIER).err())
        assertEquals(c("A10"), layout.ship(ShipType.CARRIER)!!.origin)
        assertEquals(GameError.ShipOutOfBounds(ShipType.CARRIER), layout.move(ShipType.CARRIER, c("H10")).err())
    }

    @Test
    fun fleetRequiresEveryShipExactlyOnce() {
        val partial = FleetLayout.empty(classic).place(ship(ShipType.CARRIER, "A1")).ok()
        assertFalse(partial.isComplete)
        assertEquals(
            GameError.IncompleteFleet(ShipType.entries.toSet() - ShipType.CARRIER),
            partial.toFleet().err(),
        )
        assertEquals(
            GameError.DuplicateShip(ShipType.DESTROYER),
            Fleet.create(classic, STANDARD_SHIPS + ship(ShipType.DESTROYER, "H1")).err(),
        )
        assertTrue(Fleet.create(classic, STANDARD_SHIPS) is EngineResult.Ok)
    }

    @Test
    fun touchingFleetIsInvalidForClassicGame() {
        val packed = listOf(
            ship(ShipType.CARRIER, "A1"), ship(ShipType.BATTLESHIP, "A2"), ship(ShipType.CRUISER, "A3"),
            ship(ShipType.SUBMARINE, "A4"), ship(ShipType.DESTROYER, "A5"),
        )
        val fleet = Fleet.create(touching, packed).ok()
        assertTrue(Fleet.create(classic, packed).err() is GameError.ShipsTouching)
        assertTrue(GameState.start(classic, fleet, null).err() is GameError.ShipsTouching)
        assertTrue(GameState.start(touching, fleet, null) is EngineResult.Ok)
    }

    @Test
    fun thousandRandomLayoutsAreValidForEveryConfig() {
        for (size in BoardSize.entries) for (config in GameConfig.ALL.map { it.copy(boardSize = size) }) {
            val random = Random(config.hashCode())
            repeat(1000) {
                val layout = FleetLayout.random(config, random)
                assertTrue(layout.isComplete)
                assertTrue("$config: ${layout.ships}", layout.toFleet() is EngineResult.Ok)
                assertTrue(layout.ships.flatMap { it.cells }.all { it.isOn(config.boardSize) })
            }
        }
    }

    @Test
    fun layoutBoardShowsShipsWithBowAndStern() {
        val board = FleetLayout.empty(classic).place(ship(ShipType.CRUISER, "B2", Orientation.VERTICAL)).ok().board()
        assertEquals(CellState.Ship(ShipType.CRUISER, Orientation.VERTICAL, ShipSegment.BOW), board[c("B2")])
        assertEquals(CellState.Ship(ShipType.CRUISER, Orientation.VERTICAL, ShipSegment.MIDDLE), board[c("B3")])
        assertEquals(CellState.Ship(ShipType.CRUISER, Orientation.VERTICAL, ShipSegment.STERN), board[c("B4")])
        assertEquals(CellState.Water, board[c("B5")])
    }
}
