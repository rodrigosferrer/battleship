package com.battleship.ui.game

import com.battleship.engine.Coordinate
import com.battleship.engine.Fleet
import com.battleship.engine.GameConfig
import com.battleship.engine.GameState
import com.battleship.engine.Orientation
import com.battleship.engine.Player
import com.battleship.engine.ShipPlacement
import com.battleship.engine.ShipType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Marcas de los próximos disparos mientras juega el rival (partida remota). */
class QueuedShotsTest {
    private fun at(label: String) = Coordinate.parse(label)!!

    private fun fleet(config: GameConfig): Fleet = Fleet.create(config, listOf(
        ShipPlacement(ShipType.CARRIER, Coordinate(0, 0), Orientation.HORIZONTAL), // A1–E1
        ShipPlacement(ShipType.BATTLESHIP, Coordinate(0, 9), Orientation.VERTICAL), // J1–J4
        ShipPlacement(ShipType.CRUISER, Coordinate(5, 2), Orientation.HORIZONTAL), // C6–E6
        ShipPlacement(ShipType.SUBMARINE, Coordinate(4, 0), Orientation.VERTICAL), // A5–A7
        ShipPlacement(ShipType.DESTROYER, Coordinate(9, 7), Orientation.HORIZONTAL), // H10–I10
    )).getOrNull()!!

    private val destroyer = listOf(Coordinate(9, 7), Coordinate(9, 8))

    // ---------------------------------------------------------------- Tope durante la espera

    @Test
    fun `sin salvas el tope es un tiro`() {
        assertEquals(1, queuedCap(salvo = false, myAfloat = 5, unshot = 100))
        assertEquals(1, queuedCap(salvo = false, myAfloat = 1, unshot = 100))
    }

    @Test
    fun `con salvas el tope es un tiro por barco propio a flote`() {
        assertEquals(5, queuedCap(salvo = true, myAfloat = 5, unshot = 100))
        assertEquals(3, queuedCap(salvo = true, myAfloat = 3, unshot = 100))
    }

    @Test
    fun `el tope nunca pasa de las celdas rivales sin disparar`() {
        assertEquals(2, queuedCap(salvo = true, myAfloat = 4, unshot = 2))
        assertEquals(1, queuedCap(salvo = false, myAfloat = 4, unshot = 1))
        assertEquals(0, queuedCap(salvo = true, myAfloat = 4, unshot = 0))
    }

    @Test
    fun `durante el turno del rival el tope es mio y no el del jugador de turno`() {
        val config = GameConfig(salvo = true)
        var s = GameState.start(config, fleet(config), fleet(config)).getOrNull()!!
        // Uno tira al agua; Dos le hunde el destructor a Uno con 2 de sus 5 tiros.
        s = s.fire(Player.ONE, listOf(at("A10"), at("B10"), at("C10"), at("D10"), at("E10"))).getOrNull()!!.state
        s = s.fire(Player.TWO, destroyer + listOf(Coordinate(8, 0), Coordinate(8, 1), Coordinate(8, 2))).getOrNull()!!.state
        // Uno vuelve a tirar al agua: ahora juega Dos, con sus 5 barcos.
        s = s.fire(Player.ONE, listOf(at("A9"), at("B9"), at("C9"), at("D9"))).getOrNull()!!.state

        assertEquals(Player.TWO, s.currentPlayer)
        assertEquals(5, s.shotsAllowed)
        assertEquals(4, s.myShots(Player.ONE))
    }

    @Test
    fun `con la partida terminada no hay tope`() {
        val config = GameConfig.CLASSIC
        var s = GameState.start(config, fleet(config), fleet(config)).getOrNull()!!
        val ships = fleet(config).ships.flatMap { it.cells }
        val misses = Coordinate.all.filter { it !in ships }.iterator()
        for (cell in ships) {
            s = s.fire(Player.ONE, cell).getOrNull()!!.state
            if (s.currentPlayer == Player.TWO) s = s.fire(Player.TWO, misses.next()).getOrNull()!!.state
        }
        assertNull(s.currentPlayer)
        assertEquals(0, s.myShots(Player.TWO))
    }

    // ---------------------------------------------------------------- Marcar y desmarcar

    @Test
    fun `con salvas se agrega hasta el tope y una marca se desmarca`() {
        var marks = listOf<Coordinate>()
        for (cell in listOf("A1", "B2", "C3")) marks = toggleMark(marks, at(cell), salvo = true, cap = 3)!!
        assertEquals(listOf(at("A1"), at("B2"), at("C3")), marks)
        assertNull(toggleMark(marks, at("D4"), salvo = true, cap = 3))
        assertEquals(listOf(at("A1"), at("C3")), toggleMark(marks, at("B2"), salvo = true, cap = 3))
    }

    @Test
    fun `sin salvas otra celda reemplaza la marca`() {
        val marks = toggleMark(emptyList(), at("A1"), salvo = false, cap = 1)!!
        assertEquals(listOf(at("B2")), toggleMark(marks, at("B2"), salvo = false, cap = 1))
        assertEquals(emptyList<Coordinate>(), toggleMark(marks, at("A1"), salvo = false, cap = 1))
    }

    // ---------------------------------------------------------------- Recorte

    @Test
    fun `si quedan menos tiros valen las primeras marcadas y se nombran las descartadas`() {
        val marks = listOf(at("C7"), at("A1"), at("J10"))
        assertEquals(TrimmedMarks(listOf(at("C7"), at("A1")), listOf(at("J10"))), trimMarks(marks, 2))
        assertEquals(TrimmedMarks(listOf(at("C7")), listOf(at("A1"), at("J10"))), trimMarks(marks, 1))
    }

    @Test
    fun `si alcanzan los tiros no se descarta nada`() {
        val marks = listOf(at("C7"), at("A1"))
        assertEquals(TrimmedMarks(marks, emptyList()), trimMarks(marks, 2))
        assertEquals(TrimmedMarks(marks, emptyList()), trimMarks(marks, 5))
    }

    @Test
    fun `el rival hunde un barco y pasa el turno en la misma jugada - se recorta al tope de mi turno`() {
        val config = GameConfig(salvo = true)
        var s = GameState.start(config, fleet(config), fleet(config), firstPlayer = Player.TWO).getOrNull()!!
        val marks = listOf(at("A10"), at("B10"), at("C10"), at("D10"), at("E10"))
        assertEquals(5, s.myShots(Player.ONE))

        s = s.fire(Player.TWO, destroyer + listOf(Coordinate(8, 0), Coordinate(8, 1), Coordinate(8, 2))).getOrNull()!!.state

        assertEquals(Player.ONE, s.currentPlayer)
        assertEquals(4, s.shotsAllowed)
        val trimmed = trimMarks(marks, s.myShots(Player.ONE))
        assertEquals(marks.take(4), trimmed.kept)
        assertEquals(listOf(at("E10")), trimmed.dropped)
    }

    // ---------------------------------------------------------------- Cuándo se borran

    @Test
    fun `los tiros del rival no borran las marcas aunque repita turno al acertar`() {
        val config = GameConfig(repeatTurnOnHit = true)
        var s = GameState.start(config, fleet(config), fleet(config), firstPlayer = Player.TWO).getOrNull()!!
        val key = markKey(s.history, Player.ONE)
        // Dos acierta tres veces seguidas y después tira al agua.
        for (cell in listOf(Coordinate(0, 0), Coordinate(0, 1), Coordinate(0, 2), Coordinate(8, 8))) {
            s = s.fire(Player.TWO, cell).getOrNull()!!.state
            assertEquals(key, markKey(s.history, Player.ONE))
        }
        assertEquals(Player.ONE, s.currentPlayer)
    }

    @Test
    fun `cuando se resuelve mi disparo las marcas se borran`() {
        val config = GameConfig(repeatTurnOnHit = true)
        var s = GameState.start(config, fleet(config), fleet(config)).getOrNull()!!
        val before = markKey(s.history, Player.ONE)
        // Acierto y sigo jugando: igual se resolvió un disparo propio.
        s = s.fire(Player.ONE, Coordinate(0, 0)).getOrNull()!!.state
        assertEquals(Player.ONE, s.currentPlayer)
        val afterHit = markKey(s.history, Player.ONE)
        assertNotEquals(before, afterHit)
        s = s.fire(Player.ONE, Coordinate(8, 8)).getOrNull()!!.state
        assertNotEquals(afterHit, markKey(s.history, Player.ONE))
    }
}
