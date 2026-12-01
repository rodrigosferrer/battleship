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
import com.battleship.theme.ShipOrientation
import com.battleship.theme.ShipPart
import org.junit.Assert.assertEquals
import org.junit.Test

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

    private fun hitOn(orientation: ShipOrientation, part: ShipPart) = CellContent.Hit(CellContent.Ship(orientation, part))

    @Test
    fun `un impacto en un barco horizontal conserva su parte`() {
        assertEquals(hitOn(ShipOrientation.Horizontal, ShipPart.Bow), ownCell(0, 0))
        assertEquals(hitOn(ShipOrientation.Horizontal, ShipPart.Middle), ownCell(0, 2))
        assertEquals(hitOn(ShipOrientation.Horizontal, ShipPart.Stern), ownCell(0, 4))
    }

    @Test
    fun `un impacto en un barco vertical conserva su parte`() {
        assertEquals(hitOn(ShipOrientation.Vertical, ShipPart.Bow), ownCell(0, 9))
        assertEquals(hitOn(ShipOrientation.Vertical, ShipPart.Middle), ownCell(1, 9))
        assertEquals(hitOn(ShipOrientation.Vertical, ShipPart.Stern), ownCell(3, 9))
    }

    @Test
    fun `el resto del tablero propio no cambia`() {
        assertEquals(CellContent.Ship(ShipOrientation.Horizontal, ShipPart.Middle), ownCell(0, 1))
        assertEquals(CellContent.Sunk, ownCell(9, 7))
        assertEquals(CellContent.Sunk, ownCell(9, 8))
        assertEquals(CellContent.Miss, ownCell(2, 5))
        assertEquals(CellContent.Water, ownCell(5, 5))
    }

    @Test
    fun `en el tablero rival un impacto sigue sin parte`() {
        val rival = state.targetBoard(Player.TWO)
        for (shot in received.take(6)) {
            assertEquals(CellContent.Hit(), rival.cellAt(BoardPosition(shot.row, shot.column), null).content)
        }
        assertEquals(CellContent.Sunk, rival.cellAt(BoardPosition(9, 7), null).content)
    }
}
