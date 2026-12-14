package com.battleship.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BoardViewTest {
    @Test
    fun ownBoardShowsShipsHitsMissesAndSunkShips() {
        var game = localGame()
        game = game.fire(Player.ONE, c("J1")).ok().state
        game = game.fire(Player.TWO, c("A1")).ok().state
        game = game.fire(Player.ONE, c("J2")).ok().state
        game = game.fire(Player.TWO, c("J10")).ok().state
        game = game.fire(Player.ONE, c("J3")).ok().state
        game = game.fire(Player.TWO, c("A9")).ok().state
        game = game.fire(Player.ONE, c("J4")).ok().state
        game = game.fire(Player.TWO, c("B9")).ok().state
        val own = game.ownBoard(Player.ONE).ok()
        assertEquals(CellState.Hit, own[c("A1")])
        assertEquals(CellState.Ship(ShipType.CARRIER, Orientation.HORIZONTAL, ShipSegment.MIDDLE), own[c("B1")])
        assertEquals(CellState.Ship(ShipType.CARRIER, Orientation.HORIZONTAL, ShipSegment.STERN), own[c("E1")])
        assertEquals(CellState.Miss, own[c("J10")])
        assertEquals(CellState.Sunk(ShipType.DESTROYER, Orientation.HORIZONTAL, ShipSegment.BOW), own[c("A9")])
        assertEquals(CellState.Sunk(ShipType.DESTROYER, Orientation.HORIZONTAL, ShipSegment.STERN), own[c("B9")])
        assertEquals(CellState.Water, own[c("J9")])

        val target = game.targetBoard(Player.TWO)
        assertEquals(CellState.Hit, target[c("A1")])
        assertEquals(CellState.Water, target[c("B1")])
        assertEquals(CellState.Miss, target[c("J10")])
        assertEquals(CellState.Sunk(ShipType.DESTROYER, Orientation.HORIZONTAL, ShipSegment.BOW), target[c("A9")])
        assertEquals(10, target.rows.size)
        assertTrue(target.rows.all { it.size == 10 })
    }

    @Test
    fun ownBoardNeedsTheFleet() {
        val game = GameState.start(GameConfig.CLASSIC, standardFleet(), null).ok()
        assertEquals(GameError.FleetUnknown(Player.TWO), game.ownBoard(Player.TWO).err())
    }

    @Test
    fun rivalViewNeverContainsShipsThatAreNotSunk() {
        for (config in GameConfig.ALL) for (seed in 0 until 10) {
            val (states, _) = randomGame(config, seed)
            for (state in states) for (viewer in Player.entries) {
                val rival = viewer.opponent
                val fleet = state.fleet(rival)!!
                val sunkCells = state.sunkShips(rival).flatMap { it.cells }.toSet()
                val view = state.targetBoard(viewer)
                for (cell in Coordinate.all) {
                    when (val seen = view[cell]) {
                        is CellState.Ship -> fail("barco rival visible en $cell")
                        is CellState.Sunk -> assertTrue(cell in sunkCells)
                        CellState.Hit -> assertTrue(fleet.shipAt(cell) != null && cell !in sunkCells)
                        CellState.Miss -> assertEquals(null, fleet.shipAt(cell))
                        CellState.Water -> assertTrue(state.shotsReceived(rival).none { it.target == cell })
                        is CellState.Scanned -> assertEquals(seen.ship, fleet.shipAt(cell) != null)
                    }
                }
            }
        }
    }
}
