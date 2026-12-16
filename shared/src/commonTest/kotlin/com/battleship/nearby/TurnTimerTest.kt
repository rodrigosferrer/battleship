package com.battleship.nearby

import com.battleship.engine.CellState
import com.battleship.engine.Coordinate
import com.battleship.engine.Fleet
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.ShipType
import com.battleship.engine.Special
import com.battleship.engine.SpecialShot
import com.battleship.engine.TurnTimer
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** Tiempo por turno: al acabarse, el dispositivo que tiene el turno dispara por la persona. */
@OptIn(ExperimentalCoroutinesApi::class)
class TurnTimerTest {

    private val timing = Timing()

    private class Duo(val test: TestScope, seed: Int) {
        val network = FakeNetwork()
        val hostDevice = network.device("host")
        val guestDevice = network.device("guest")
        val host = NearbySession(hostDevice, test.backgroundScope, "Ana", Random(seed))
        val guest = NearbySession(guestDevice, test.backgroundScope, "Beto", Random(seed + 1))
        val random = Random(seed + 2)
        val fleets = mutableMapOf<NearbySession, Fleet>()

        fun settle() = test.runCurrent()

        fun start(config: GameConfig) {
            host.host(config)
            guest.browse()
            settle()
            guest.join((guest.state.value.stage as Stage.Browsing).games.single())
            settle()
            host.acceptConnection()
            settle()
            guest.acceptConnection()
            settle()
            guest.startPlacing()
            for (session in listOf(host, guest)) {
                val fleet = FleetLayout.random(config, random).toFleet().getOrNull()!!
                fleets[session] = fleet
                session.ready(fleet)
                settle()
            }
        }

        fun battle(session: NearbySession) = session.state.value.stage as Stage.Battle

        fun shooter(): NearbySession = listOf(host, guest).single { session ->
            val battle = session.state.value.stage as? Stage.Battle ?: return@single false
            battle.pending == null && battle.state.currentPlayer == session.state.value.me
        }

        fun other(session: NearbySession) = if (session == host) guest else host

        fun device(session: NearbySession) = if (session == host) hostDevice else guestDevice

        fun water(session: NearbySession): List<Coordinate> {
            val state = battle(session).state
            return Coordinate.all.filter { state.targetBoard(session.state.value.me!!)[it] == CellState.Water }
        }

        /** Los tiros que salieron de [session], uno por turno aunque se hayan reenviado al reconectar. */
        fun shotsFrom(session: NearbySession): Map<Int, List<Coordinate>> = network.wire
            .filter { (from, _) -> from == device(session) }
            .mapNotNull { (_, text) ->
                when (val body = (WireCodec.decode(text) as Decoded.Ok).envelope.body) {
                    is Wire.Shot -> body.turn to listOf(body.target)
                    is Wire.Salvo -> body.turn to body.targets
                    else -> null
                }
            }
            .toMap()

        fun advance(ms: Long) {
            test.advanceTimeBy(ms)
            settle()
        }

        fun cutAndReconnect(downMs: Long) {
            network.radioOn = false
            network.cut()
            settle()
            for (session in listOf(host, guest)) assertEquals(Link.RECONNECTING, session.state.value.link)
            advance(downMs)
            network.radioOn = true
            settle()
            for (session in listOf(host, guest)) assertEquals(Link.CONNECTED, session.state.value.link)
        }
    }

    @Test
    fun withNoInputThePlayerOnTurnFiresOneRandomShotAt30SecondsAndTheWaitingDeviceNever() = runTest {
        val duo = Duo(this, seed = 1)
        duo.start(GameConfig(turnTimer = TurnTimer.SECONDS_30))
        val shooter = duo.shooter()
        val waiting = duo.other(shooter)
        // El primer turno espera el sorteo antes de contar.
        assertEquals(TurnClock(30_000, running = false, turn = 0), shooter.state.value.clock)
        duo.advance(timing.drawLeadMs + 29_999)
        assertTrue(duo.shotsFrom(shooter).isEmpty())
        assertEquals(TurnClock(30_000, running = true, turn = 0), waiting.state.value.clock)

        duo.advance(1)
        val shots = duo.shotsFrom(shooter)
        assertEquals(1, shots.getValue(0).size)
        assertEquals(1, duo.battle(waiting).state.history.size)
        assertTrue(duo.battle(shooter).timedOut)
        // El dispositivo que esperaba llegó a cero a la vez y no disparó por el otro.
        assertTrue(duo.shotsFrom(waiting).isEmpty())
        assertFalse(duo.battle(waiting).timedOut)
    }

    @Test
    fun theTimeoutNeverFiresASpecialAndCanShootCellsTheSonarSwept() = runTest {
        val duo = Duo(this, seed = 3)
        duo.start(GameConfig(specialShots = true, turnTimer = TurnTimer.SECONDS_30))
        val first = duo.shooter()
        val second = duo.other(first)
        // El primero barre con el sonar todo lo que puede: el segundo, sin tocar nada, se queda sin tiempo.
        first.fireSpecial(SpecialShot(Special.SONAR, Coordinate(4, 4)))
        duo.settle()
        assertEquals(duo.battle(first).state.history, duo.battle(second).state.history)
        duo.advance(timing.turnLeadMs + 30_000)
        assertEquals(2, duo.battle(first).state.history.size)
        // Y el primero también, con las celdas barridas marcadas: sale como tiro común sobre ellas.
        val swept = duo.battle(first).state.history.first().scan.map { it.target }
        first.aim(listOf(swept.first()))
        duo.advance(timing.turnLeadMs + 30_000)
        val history = duo.battle(first).state.history
        assertEquals(3, history.size)
        assertTrue(history.drop(1).all { it.special == null && it.shots.size == 1 })
        assertEquals(swept.first(), history.last().shots.single().target)
        for (session in listOf(first, second)) {
            val me = session.state.value.me!!
            val left = duo.battle(session).state.specialsLeft(me)
            assertEquals(if (session == first) listOf(Special.BOMB) else Special.entries, left)
        }
        assertTrue(duo.network.wire.none { (_, text) ->
            val body = (WireCodec.decode(text) as Decoded.Ok).envelope.body
            body is Wire.Salvo && body.special != null && body.special.kind == Special.BOMB
        })
    }

    @Test
    fun withSalvoTheTimeoutFiresAsManyShotsAsAllowed() = runTest {
        val duo = Duo(this, seed = 2)
        duo.start(GameConfig(salvo = true, turnTimer = TurnTimer.SECONDS_30))
        val shooter = duo.shooter()
        duo.advance(timing.drawLeadMs + 30_000)
        val salvo = duo.shotsFrom(shooter).getValue(0)
        assertEquals(5, salvo.size)
        assertEquals(5, salvo.toSet().size)
        assertEquals(salvo, duo.battle(shooter).lastReport!!.shots.map { it.target })
    }

    @Test
    fun with2CellsMarkedOf5TheTimeoutFiresThemAndCompletes3RandomCells() = runTest {
        val duo = Duo(this, seed = 8)
        duo.start(GameConfig(salvo = true, turnTimer = TurnTimer.SECONDS_30))
        val shooter = duo.shooter()
        val marked = duo.water(shooter).takeLast(2)
        shooter.aim(marked)
        duo.advance(timing.drawLeadMs + 29_999)
        assertTrue(duo.shotsFrom(shooter).isEmpty())
        duo.advance(1)
        val salvo = duo.shotsFrom(shooter).getValue(0)
        assertEquals(marked, salvo.take(2))
        assertEquals(5, salvo.toSet().size)
        assertEquals(5, salvo.size)
    }

    @Test
    fun queuedCellsGoFirstAndRandomCellsCompleteTheSalvo() = runTest {
        val duo = Duo(this, seed = 3)
        duo.start(GameConfig(salvo = true, turnTimer = TurnTimer.SECONDS_30))
        val x = duo.shooter()
        val y = duo.other(x)
        x.fire(duo.water(x).take(5))
        duo.settle()
        // El rival le hunde el destructor: a x le quedan 4 tiros por salva.
        val destroyer = duo.fleets.getValue(x).ships.single { it.type == ShipType.DESTROYER }.cells
        y.fire(destroyer + (duo.water(y) - destroyer.toSet()).take(3))
        duo.settle()
        assertEquals(4, duo.battle(x).state.shotsAllowed)

        val marked = duo.water(x).takeLast(2)
        x.aim(marked)
        duo.advance(timing.turnLeadMs + 30_000)
        val salvo = duo.shotsFrom(x).getValue(2)
        assertEquals(4, salvo.size)
        assertEquals(marked, salvo.take(2))
        assertEquals(4, salvo.toSet().size)
    }

    @Test
    fun aLinkDropPausesTheClockAndItResumesWithWhatWasLeftButNeverLessThan10Seconds() = runTest {
        val duo = Duo(this, seed = 4)
        duo.start(GameConfig(turnTimer = TurnTimer.SECONDS_30))
        val x = duo.shooter()
        duo.advance(timing.drawLeadMs + 10_000)

        // Quedan 20 s: el corte detiene el reloj en los dos.
        duo.network.radioOn = false
        duo.network.cut()
        duo.settle()
        for (session in listOf(duo.host, duo.guest)) assertEquals(TurnClock(20_000, running = false, turn = 0), session.state.value.clock)
        duo.advance(40_000)
        assertTrue(duo.shotsFrom(x).isEmpty())
        duo.network.radioOn = true
        duo.settle()
        assertEquals(TurnClock(20_000, running = true, turn = 0), x.state.value.clock)
        duo.advance(19_999)
        assertTrue(duo.shotsFrom(x).isEmpty())
        duo.advance(1)
        assertEquals(1, duo.shotsFrom(x).size)

        // Turno del otro: el corte llega con 5 s y sigue con 10 s.
        val y = duo.shooter()
        assertEquals(duo.other(x), y)
        duo.advance(timing.turnLeadMs + 25_000)
        duo.cutAndReconnect(20_000)
        assertEquals(TurnClock(10_000, running = true, turn = 1), y.state.value.clock)
        duo.advance(9_999)
        assertTrue(duo.shotsFrom(y).isEmpty())
        duo.advance(1)
        assertEquals(1, duo.shotsFrom(y).getValue(1).size)
    }

    @Test
    fun withRepeatTurnOnHitAHitGivesAFreshClock() = runTest {
        val duo = Duo(this, seed = 5)
        duo.start(GameConfig(repeatTurnOnHit = true, turnTimer = TurnTimer.SECONDS_30))
        val x = duo.shooter()
        val y = duo.other(x)
        duo.advance(timing.drawLeadMs + 20_000)
        x.fire(listOf(duo.fleets.getValue(y).ships.first().cells.first()))
        duo.settle()
        assertEquals(x, duo.shooter())
        assertEquals(TurnClock(30_000, running = false, turn = 1), x.state.value.clock)

        duo.advance(timing.turnLeadMs + 29_999)
        assertEquals(setOf(0), duo.shotsFrom(x).keys)
        duo.advance(1)
        assertEquals(setOf(0, 1), duo.shotsFrom(x).keys)
        assertTrue(duo.battle(x).timedOut)
    }

    @Test
    fun withOnlyTwoFreeCellsLeftTheTimeoutFiresExactlyThoseTwo() = runTest {
        val duo = Duo(this, seed = 7)
        duo.start(GameConfig(salvo = true, turnTimer = TurnTimer.SECONDS_30))
        val x = duo.shooter()
        val y = duo.other(x)
        val xShips = duo.fleets.getValue(x).ships
        val yCells = duo.fleets.getValue(y).ships.flatMap { it.cells }
        // x dispara todo menos una celda del último barco de y y una de agua.
        val keptShip = yCells.last()
        val water = Coordinate.all - yCells.toSet()
        val keptWater = water.last()
        // La primera salva va al agua para que y conserve sus 5 tiros.
        var plan = yCells.dropLast(1) + water.drop(5).dropLast(1)
        var yTargets = Coordinate.all - xShips.flatMap { it.cells }.toSet()

        x.fire(water.take(5))
        duo.settle()
        // y hunde los dos barcos chicos de x (5 celdas): a x le quedan 3 tiros por salva.
        y.fire(xShips.sortedBy { it.cells.size }.take(2).flatMap { it.cells })
        duo.settle()
        while (plan.isNotEmpty()) {
            assertEquals(3, duo.battle(x).state.shotsAllowed)
            x.fire(plan.take(3))
            plan = plan.drop(3)
            duo.settle()
            val n = duo.battle(y).state.shotsAllowed
            y.fire(yTargets.take(n))
            yTargets = yTargets.drop(n)
            duo.settle()
        }
        assertEquals(setOf(keptShip, keptWater), duo.water(x).toSet())
        assertEquals(2, duo.battle(x).state.shotsAllowed)

        val turn = duo.battle(x).state.history.size
        duo.advance(timing.turnLeadMs + 30_000)
        assertEquals(setOf(keptShip, keptWater), duo.shotsFrom(x).getValue(turn).toSet())
        assertEquals(2, duo.shotsFrom(x).getValue(turn).size)
    }

    @Test
    fun withTheTimerOffNothingIsFiredAndThereIsNoClock() = runTest {
        val duo = Duo(this, seed = 6)
        duo.start(GameConfig.CLASSIC)
        val x = duo.shooter()
        duo.advance(300_000)
        assertTrue(duo.shotsFrom(x).isEmpty())
        assertEquals(null, x.state.value.clock)
        assertEquals(null, (x.snapshot()!!.stage as SavedStage.Battle).turnLeftMs)
    }
}
