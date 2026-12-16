package com.battleship.ui.game

import com.battleship.engine.Coordinate
import com.battleship.engine.Fleet
import com.battleship.engine.GameConfig
import com.battleship.engine.GameState
import com.battleship.engine.Orientation
import com.battleship.engine.Player
import com.battleship.engine.ShipPlacement
import com.battleship.engine.ShipType
import com.battleship.theme.BoardPosition
import com.battleship.theme.CellContent
import com.battleship.theme.ShipKind
import com.battleship.theme.ShipOrientation
import com.battleship.theme.ShipPart
import kotlin.test.assertEquals
import kotlin.test.Test

/** El tablero propio dibuja el casco debajo de los impactos; el rival no conoce la flota. */
class OwnBoardCellsTest {
    private val config = GameConfig.CLASSIC

    private val fleet: Fleet = Fleet.create(config, listOf(
        ShipPlacement(ShipType.CARRIER, Coordinate(0, 0), Orientation.HORIZONTAL), // A1–E1
        ShipPlacement(ShipType.BATTLESHIP, Coordinate(0, 9), Orientation.VERTICAL), // J1–J4
        ShipPlacement(ShipType.CRUISER, Coordinate(5, 2), Orientation.HORIZONTAL), // C6–E6
        ShipPlacement(ShipType.SUBMARINE, Coordinate(4, 0), Orientation.VERTICAL), // A5–A7
        ShipPlacement(ShipType.DESTROYER, Coordinate(9, 7), Orientation.HORIZONTAL), // H10–I10
    )).getOrNull()!!

    /** Tiros del jugador 2 sobre la flota del jugador 1; el jugador 1 tira al agua entre medio. */
    private val received = listOf(
        Coordinate(0, 0), Coordinate(0, 2), Coordinate(0, 4), // portaaviones: proa, medio y popa
        Coordinate(0, 9), Coordinate(1, 9), Coordinate(3, 9), // acorazado: proa, medio y popa
        Coordinate(9, 7), Coordinate(9, 8), // destructor hundido
        Coordinate(2, 5), // agua
    )

    private val state: GameState = run {
        var s = GameState.start(config, fleet, fleet).getOrNull()!!
        received.forEachIndexed { i, shot ->
            s = s.fire(Player.ONE, Coordinate(9 - i % 2, i / 2)).getOrNull()!!.state
            s = s.fire(Player.TWO, shot).getOrNull()!!.state
        }
        s
    }

    private val own = state.ownBoard(Player.ONE).getOrNull()!!

    private fun ownCell(row: Int, column: Int) = own.cellAt(BoardPosition(row, column), state.fleet(Player.ONE)).content

    private fun hitOn(kind: ShipKind, orientation: ShipOrientation, index: Int) =
        CellContent.Hit(CellContent.Ship(kind, orientation, index))

    /** Las casillas de [ship], desde la proa, en el tablero de quien no conoce la flota. */
    private fun GameState.rivalCells(ship: ShipPlacement) =
        targetBoard(Player.TWO).let { board -> ship.cells.map { board.cellAt(BoardPosition(it.row, it.column), null).content } }

    /** El jugador 2 le tira a [ships] hasta hundirlos; el jugador 1 tira al agua entre medio. */
    private fun sinking(fleet: Fleet, vararg ships: ShipPlacement): GameState {
        var s = GameState.start(config, fleet, fleet).getOrNull()!!
        val water = config.boardSize.coordinates.filter { fleet.shipAt(it) == null }
        ships.flatMap { it.cells }.forEachIndexed { i, shot ->
            s = s.fire(Player.ONE, water[i]).getOrNull()!!.state
            s = s.fire(Player.TWO, shot).getOrNull()!!.state
        }
        return s
    }

    @Test
    fun `un impacto en un barco horizontal conserva el barco y el lugar`() {
        assertEquals(hitOn(ShipKind.Carrier, ShipOrientation.Horizontal, 0), ownCell(0, 0))
        assertEquals(hitOn(ShipKind.Carrier, ShipOrientation.Horizontal, 2), ownCell(0, 2))
        assertEquals(hitOn(ShipKind.Carrier, ShipOrientation.Horizontal, 4), ownCell(0, 4))
    }

    @Test
    fun `un impacto en un barco vertical conserva el barco y el lugar`() {
        assertEquals(hitOn(ShipKind.Battleship, ShipOrientation.Vertical, 0), ownCell(0, 9))
        assertEquals(hitOn(ShipKind.Battleship, ShipOrientation.Vertical, 1), ownCell(1, 9))
        assertEquals(hitOn(ShipKind.Battleship, ShipOrientation.Vertical, 3), ownCell(3, 9))
    }

    @Test
    fun `el resto del tablero propio informa el barco de cada casilla`() {
        assertEquals(CellContent.Ship(ShipKind.Carrier, ShipOrientation.Horizontal, 1), ownCell(0, 1))
        assertEquals(CellContent.Sunk(CellContent.Ship(ShipKind.Destroyer, ShipOrientation.Horizontal, 0)), ownCell(9, 7))
        assertEquals(CellContent.Sunk(CellContent.Ship(ShipKind.Destroyer, ShipOrientation.Horizontal, 1)), ownCell(9, 8))
        assertEquals(CellContent.Miss, ownCell(2, 5))
        assertEquals(CellContent.Water, ownCell(5, 5))
    }

    @Test
    fun `el crucero y el submarino informan tipos distintos a flote y hundidos`() {
        assertEquals(List(3) { CellContent.Ship(ShipKind.Cruiser, ShipOrientation.Horizontal, it) }, (2..4).map { ownCell(5, it) })
        assertEquals(List(3) { CellContent.Ship(ShipKind.Submarine, ShipOrientation.Vertical, it) }, (4..6).map { ownCell(it, 0) })

        val cruiser = fleet.ships.first { it.type == ShipType.CRUISER }
        val submarine = fleet.ships.first { it.type == ShipType.SUBMARINE }
        val sunk = sinking(fleet, cruiser, submarine)
        assertEquals(
            List(3) { CellContent.Sunk(CellContent.Ship(ShipKind.Cruiser, ShipOrientation.Horizontal, it)) },
            sunk.rivalCells(cruiser),
        )
        assertEquals(
            List(3) { CellContent.Sunk(CellContent.Ship(ShipKind.Submarine, ShipOrientation.Vertical, it)) },
            sunk.rivalCells(submarine),
        )
    }

    @Test
    fun `un barco de 5 informa cinco lugares en orden en las dos orientaciones`() {
        for (orientation in Orientation.entries) {
            val carrier = ShipPlacement(ShipType.CARRIER, Coordinate(0, 0), orientation)
            val others = listOf(
                ShipPlacement(ShipType.BATTLESHIP, Coordinate(9, 6), Orientation.HORIZONTAL),
                ShipPlacement(ShipType.CRUISER, Coordinate(7, 7), Orientation.HORIZONTAL),
                ShipPlacement(ShipType.SUBMARINE, Coordinate(5, 7), Orientation.HORIZONTAL),
                ShipPlacement(ShipType.DESTROYER, Coordinate(3, 8), Orientation.HORIZONTAL),
            )
            val fleet = Fleet.create(config, listOf(carrier) + others).getOrNull()!!
            val expected = List(5) { CellContent.Ship(ShipKind.Carrier, orientation.theme, it) }
            val start = GameState.start(config, fleet, fleet).getOrNull()!!
            val board = start.ownBoard(Player.ONE).getOrNull()!!
            for (known in listOf(fleet, null)) { // sin la flota, el lugar sale del propio tablero
                assertEquals(expected, carrier.cells.map { board.cellAt(BoardPosition(it.row, it.column), known).content })
            }
            assertEquals(expected.map(CellContent::Sunk), sinking(fleet, carrier).rivalCells(carrier))
            assertEquals(listOf(ShipPart.Bow, ShipPart.Middle, ShipPart.Middle, ShipPart.Middle, ShipPart.Stern), expected.map { it.part })
        }
    }

    @Test
    fun `sin la flota, un barco a flote conserva el lugar aunque tenga impactos`() {
        assertEquals(
            CellContent.Ship(ShipKind.Carrier, ShipOrientation.Horizontal, 3),
            own.cellAt(BoardPosition(0, 3), null).content,
        )
        assertEquals(
            CellContent.Ship(ShipKind.Battleship, ShipOrientation.Vertical, 2),
            own.cellAt(BoardPosition(2, 9), null).content,
        )
    }

    @Test
    fun `en el tablero rival un impacto no informa el barco`() {
        val rival = state.targetBoard(Player.TWO)
        for (shot in received.take(6)) {
            assertEquals(CellContent.Hit(null), rival.cellAt(BoardPosition(shot.row, shot.column), null).content)
        }
    }

    @Test
    fun `un barco rival hundido informa todas sus casillas`() {
        assertEquals(
            List(2) { CellContent.Sunk(CellContent.Ship(ShipKind.Destroyer, ShipOrientation.Horizontal, it)) },
            state.rivalCells(fleet.ships.first { it.type == ShipType.DESTROYER }),
        )
    }
}
