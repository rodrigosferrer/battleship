package com.battleship.nearby

import com.battleship.engine.CellState
import com.battleship.engine.Coordinate
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.Player
import com.battleship.engine.ShipPlacement
import com.battleship.engine.Special
import com.battleship.engine.SpecialShot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@OptIn(ExperimentalCoroutinesApi::class)
class NearbySessionTest {

    /** Dos dispositivos conectados por la red falsa, cada uno con su sesión. */
    private class Duo(
        val test: TestScope,
        guestVersion: Int = PROTOCOL_VERSION,
        seed: Int = 0,
    ) {
        val network = FakeNetwork()
        val hostDevice = network.device("host")
        val guestDevice = network.device("guest")
        val host = NearbySession(hostDevice, test.backgroundScope, "Ana", Random(seed))
        val guest = NearbySession(guestDevice, test.backgroundScope, "Beto", Random(seed + 1), protocolVersion = guestVersion)
        val random = Random(seed + 2)

        fun settle() = test.runCurrent()

        fun stageOf(session: NearbySession) = session.state.value.stage

        /** Crea, se une, verifica el código y acepta en ambos dispositivos. */
        fun connect(config: GameConfig) {
            host.host(config)
            guest.browse()
            settle()
            val found = (stageOf(guest) as Stage.Browsing).games.single()
            assertEquals("Ana", found.hostName)
            guest.join(found)
            settle()
            val hostCode = (stageOf(host) as Stage.Verifying).code
            val guestCode = (stageOf(guest) as Stage.Verifying).code
            assertEquals(hostCode, guestCode)
            host.acceptConnection()
            settle()
            guest.acceptConnection()
            settle()
        }

        /** Las dos flotas al azar y «Listo» en ambos. */
        fun placeBoth() {
            if (stageOf(guest) == Stage.Rules) guest.startPlacing()
            for (session in listOf(host, guest)) {
                val config = session.state.value.config!!
                session.ready(FleetLayout.random(config, random).toFleet().getOrNull()!!)
                settle()
            }
        }

        fun battle(session: NearbySession) = stageOf(session) as Stage.Battle

        /** El dispositivo que tiene el turno y puede disparar ahora. */
        fun shooter(): NearbySession? = listOf(host, guest).firstOrNull { session ->
            val battle = stageOf(session) as? Stage.Battle ?: return@firstOrNull false
            battle.pending == null && battle.state.currentPlayer == session.state.value.me
        }

        fun randomShots(session: NearbySession): List<Coordinate> {
            val state = battle(session).state
            val open = Coordinate.all.filter { state.targetBoard(session.state.value.me!!)[it].let { it == CellState.Water || it is CellState.Scanned } }
            return open.shuffled(random).take(state.shotsAllowed)
        }

        fun fireOnce() {
            val shooter = shooter()!!
            shooter.fire(randomShots(shooter))
            settle()
        }

        fun playToEnd() {
            var guard = 0
            while (stageOf(host) is Stage.Battle || stageOf(guest) is Stage.Battle) {
                fireOnce()
                check(++guard < 500) { "la partida no termina" }
            }
        }
    }

    @Test
    fun hostRulesReachGuestAndAFullMatchEndsWithFleetsRevealed() = runTest {
        val config = GameConfig(repeatTurnOnHit = true, shipsCanTouch = true, salvo = false)
        val duo = Duo(this)
        duo.connect(config)
        assertEquals(Link.CONNECTED, duo.host.state.value.link)
        assertEquals(Link.CONNECTED, duo.guest.state.value.link)
        assertEquals("Beto", duo.host.state.value.rivalName)
        assertEquals("Ana", duo.guest.state.value.rivalName)

        // El invitado ve las reglas del anfitrión antes de colocar su flota.
        assertEquals(Stage.Rules, duo.stageOf(duo.guest))
        assertEquals(config, duo.guest.state.value.config)
        assertTrue(duo.stageOf(duo.host) is Stage.Placing)

        // La partida empieza cuando ambos confirman «Listo».
        duo.guest.startPlacing()
        duo.host.ready(FleetLayout.random(config, duo.random).toFleet().getOrNull()!!)
        duo.settle()
        assertEquals(Stage.Ready, duo.stageOf(duo.host))
        assertTrue(duo.guest.state.value.rivalReady)
        duo.guest.ready(FleetLayout.random(config, duo.random).toFleet().getOrNull()!!)
        duo.settle()

        // El sorteo de quién empieza llega igual a los dos.
        val first = duo.battle(duo.host).state.firstPlayer
        assertEquals(first, duo.battle(duo.guest).state.firstPlayer)

        // Un jugador solo puede disparar en su turno.
        val waiting = if (first == Player.ONE) duo.guest else duo.host
        val before = duo.battle(waiting)
        waiting.fire(listOf(Coordinate(0, 0)))
        duo.settle()
        assertEquals(before, duo.battle(waiting))
        assertTrue(duo.network.wire.none { (from, text) -> from == waiting.device(duo) && text.contains("\"shot\"") })

        // Primer tiro: el rival lo recibe en su tablero propio y el tirador ve el resultado.
        val shooter = duo.shooter()!!
        val defender = if (shooter == duo.host) duo.guest else duo.host
        shooter.fire(duo.randomShots(shooter))
        duo.settle()
        val report = duo.battle(shooter).lastReport!!
        assertEquals(report, duo.battle(defender).incoming)
        assertEquals(duo.battle(shooter).state.history, duo.battle(defender).state.history)

        duo.playToEnd()
        val hostOver = duo.stageOf(duo.host) as Stage.Over
        val guestOver = duo.stageOf(duo.guest) as Stage.Over
        assertEquals(hostOver.state.history, guestOver.state.history)
        assertNotNull(hostOver.state.winner)
        assertEquals(hostOver.state.winner, guestOver.state.winner)

        // Intercambio de flotas: cada uno ve el tablero completo del otro.
        assertEquals(guestOver.state.ownBoard(Player.TWO).getOrNull(), hostOver.rivalBoard)
        assertEquals(hostOver.state.ownBoard(Player.ONE).getOrNull(), guestOver.rivalBoard)
        assertEquals(1, duo.network.connectionsMade)
    }

    @Test
    fun salvoVariantSendsSalvosAndResults() = runTest {
        val duo = Duo(this, seed = 3)
        duo.connect(GameConfig(salvo = true))
        duo.placeBoth()
        val shooter = duo.shooter()!!
        val shots = duo.randomShots(shooter)
        assertEquals(5, shots.size)
        shooter.fire(shots)
        duo.settle()
        assertEquals(shots, duo.battle(shooter).lastReport!!.shots.map { it.target })
        duo.playToEnd()
        val types = duo.network.wire.map { (_, text) -> (WireCodec.decode(text) as Decoded.Ok).envelope.body::class }.toSet()
        assertTrue(Wire.Salvo::class in types)
        assertFalse(Wire.Shot::class in types)
        assertTrue(Wire.Result::class in types)
        assertTrue(Wire.GameOver::class in types)
        assertTrue(duo.stageOf(duo.host) is Stage.Over)
    }

    @Test
    fun partialSalvosFromBothPhonesAreAlwaysAnsweredUntilTheEnd() = runTest {
        for ((index, config) in listOf(GameConfig(salvo = true), GameConfig(salvo = true, repeatTurnOnHit = true)).withIndex()) {
            val duo = Duo(this, seed = 40 + index)
            duo.connect(config)
            duo.placeBoth()
            val partialFrom = mutableSetOf<NearbySession>()
            while (duo.stageOf(duo.host) is Stage.Battle) {
                val shooter = duo.shooter()!!
                val state = duo.battle(shooter).state
                val shots = duo.randomShots(shooter).take(duo.random.nextInt(1, state.shotsAllowed + 1))
                if (shots.size < state.shotsAllowed) partialFrom += shooter
                shooter.fire(shots)
                duo.settle()
                // Cada salva recibe su resultado: nadie queda esperando y los dos tienen el mismo historial.
                val histories = listOf(duo.host, duo.guest).map { session ->
                    when (val stage = duo.stageOf(session)) {
                        is Stage.Battle -> stage.also { assertNull(it.pending) }.state.history
                        else -> (stage as Stage.Over).state.history
                    }
                }
                assertEquals(histories[0], histories[1])
                assertEquals(state.history.size + 1, histories[0].size)
                assertEquals(shots, histories[0].last().shots.map { it.target })
            }
            assertEquals(setOf(duo.host, duo.guest), partialFrom)
            val hostOver = duo.stageOf(duo.host) as Stage.Over
            val guestOver = duo.stageOf(duo.guest) as Stage.Over
            assertEquals(hostOver.state.winner, guestOver.state.winner)
            assertEquals(guestOver.state.ownBoard(Player.TWO).getOrNull(), hostOver.rivalBoard)
            assertEquals(hostOver.state.ownBoard(Player.ONE).getOrNull(), guestOver.rivalBoard)
        }
    }

    @Test
    fun noShipPositionLeavesAPhoneBeforeItIsSunkOrTheGameEnds() = runTest {
        for ((index, config) in GameConfig.ALL.withIndex()) {
            val duo = Duo(this, seed = 10 + index)
            duo.connect(config)
            duo.placeBoth()
            duo.playToEnd()
            assertTrue(duo.stageOf(duo.host) is Stage.Over)

            // Celdas disparadas por cada lado, según lo que viajó por el aire hasta cada momento.
            val shotAt = mapOf(duo.hostDevice to mutableSetOf<Coordinate>(), duo.guestDevice to mutableSetOf())
            val gameOverSent = mutableSetOf<FakeTransport>()
            for ((from, text) in duo.network.wire) {
                val rival = if (from == duo.hostDevice) duo.guestDevice else duo.hostDevice
                val body = (WireCodec.decode(text) as Decoded.Ok).envelope.body
                when (body) {
                    is Wire.Shot -> shotAt.getValue(from) += body.target
                    is Wire.Salvo -> shotAt.getValue(from) += body.targets
                    is Wire.GameOver -> gameOverSent += from
                    else -> Unit
                }
                if (from in gameOverSent) continue
                // Toda posición de barco que viaja antes del final, en cualquier mensaje y campo,
                // es de un barco ya hundido: todas sus celdas fueron disparadas por el rival.
                for (ship in shipsIn(text)) {
                    assertTrue(
                        ship.cells.all { it in shotAt.getValue(rival) },
                        "$config: ${from.name} envió el ${ship.type} sin estar hundido",
                    )
                }
                assertFalse(body is Wire.GameOver, "$config: el texto lleva una flota")
            }
            assertEquals(setOf(duo.hostDevice, duo.guestDevice), gameOverSent)
        }
    }

    @Test
    fun sonarAndBombLeaveTheSameBoardsOnBothPhonesAndNoFleetTravelsBeforeTheEnd() = runTest {
        val configs = listOf(
            GameConfig(specialShots = true),
            GameConfig(specialShots = true, salvo = true, repeatTurnOnHit = true, hideUnfoundShips = true),
        )
        for ((index, config) in configs.withIndex()) {
            val duo = Duo(this, seed = 70 + index)
            duo.connect(config)
            duo.placeBoth()
            var guard = 0
            while (duo.stageOf(duo.host) is Stage.Battle || duo.stageOf(duo.guest) is Stage.Battle) {
                val shooter = duo.shooter()!!
                val me = shooter.state.value.me!!
                val state = duo.battle(shooter).state
                // Cada uno usa primero el sonar y después la bomba, en una celda sin disparar.
                val kind = state.specialsLeft(me).firstOrNull()
                if (kind != null) {
                    val open = Coordinate.all.filter { state.specialTargets(me, SpecialShot(kind, it)).isNotEmpty() }
                    shooter.fireSpecial(SpecialShot(kind, open.random(duo.random)))
                } else {
                    shooter.fire(duo.randomShots(shooter))
                }
                duo.settle()
                val host = duo.stageOf(duo.host) as? Stage.Battle
                val guest = duo.stageOf(duo.guest) as? Stage.Battle
                if (host != null && guest != null && host.pending == null && guest.pending == null) {
                    assertEquals(host.state.history, guest.state.history)
                    for (player in Player.entries) {
                        assertEquals(host.state.targetBoard(player), guest.state.targetBoard(player))
                    }
                }
                check(++guard < 500) { "la partida no termina" }
            }
            val host = duo.stageOf(duo.host) as Stage.Over
            val guest = duo.stageOf(duo.guest) as Stage.Over
            assertEquals(host.state.history, guest.state.history)
            for (player in Player.entries) {
                assertEquals(Special.entries.toSet(), host.state.history.filter { it.shooter == player }.mapNotNull { it.special?.kind }.toSet())
            }
            // Ningún mensaje antes del final lleva un barco que no esté hundido.
            val shotAt = mapOf(duo.hostDevice to mutableSetOf<Coordinate>(), duo.guestDevice to mutableSetOf())
            val gameOverSent = mutableSetOf<FakeTransport>()
            for ((from, text) in duo.network.wire) {
                val rival = if (from == duo.hostDevice) duo.guestDevice else duo.hostDevice
                when (val body = (WireCodec.decode(text) as Decoded.Ok).envelope.body) {
                    is Wire.Shot -> shotAt.getValue(from) += body.target
                    is Wire.Salvo -> shotAt.getValue(from) += body.targets
                    is Wire.GameOver -> gameOverSent += from
                    else -> Unit
                }
                if (from in gameOverSent) continue
                for (ship in shipsIn(text)) {
                    assertTrue(ship.cells.all { it in shotAt.getValue(rival) }, "$config: ${from.name} envió el ${ship.type} sin estar hundido")
                }
            }
        }
    }

    @Test
    fun rematchStartsANewGameWithTheSameRulesWithoutReconnecting() = runTest {
        val config = GameConfig(salvo = true)
        val duo = Duo(this, seed = 4)
        duo.connect(config)
        duo.placeBoth()
        duo.playToEnd()

        duo.host.requestRematch()
        duo.settle()
        val waiting = duo.stageOf(duo.host) as Stage.Over
        assertTrue(waiting.rematchRequested)
        assertTrue((duo.stageOf(duo.guest) as Stage.Over).rivalWantsRematch)

        duo.guest.requestRematch()
        duo.settle()
        for (session in listOf(duo.host, duo.guest)) {
            assertTrue(duo.stageOf(session) is Stage.Placing)
            assertEquals(1, session.state.value.game)
            assertEquals(config, session.state.value.config)
            assertFalse(session.state.value.rivalReady)
        }
        duo.placeBoth()
        assertTrue(duo.battle(duo.host).state.history.isEmpty())
        duo.playToEnd()
        assertTrue(duo.stageOf(duo.guest) is Stage.Over)
        assertEquals(1, duo.network.connectionsMade)
    }

    @Test
    fun abandoningTellsTheRivalTheyWonAndClosesTheConnection() = runTest {
        val duo = Duo(this, seed = 5)
        duo.connect(GameConfig.CLASSIC)
        duo.placeBoth()
        duo.fireOnce()
        duo.guest.leave()
        duo.settle()
        assertEquals(Stage.RivalAbandoned, duo.stageOf(duo.host))
        advanceTimeBy(5_000)
        duo.settle()
        assertTrue(duo.hostDevice.stopped)
        assertTrue(duo.guestDevice.stopped)
        assertEquals(0, duo.network.connectedLinks)
        assertNull(duo.hostDevice.advertising)
        // Sin reconexión ni aviso de corte para el ganador.
        assertEquals(Stage.RivalAbandoned, duo.stageOf(duo.host))
        assertEquals(Link.OFFLINE, duo.host.state.value.link)
    }

    @Test
    fun leavingAfterTheEndClosesTheConnectionAndCancelsTheRematch() = runTest {
        val duo = Duo(this, seed = 6)
        duo.connect(GameConfig.CLASSIC)
        duo.placeBoth()
        duo.playToEnd()
        duo.host.requestRematch()
        duo.settle()
        duo.guest.leave()
        duo.settle()
        val over = duo.stageOf(duo.host) as Stage.Over
        assertTrue(over.rivalLeft)
        advanceTimeBy(5_000)
        duo.settle()
        assertEquals(0, duo.network.connectedLinks)
        assertTrue(duo.hostDevice.stopped && duo.guestDevice.stopped)
        assertTrue((duo.stageOf(duo.host) as Stage.Over).rivalLeft)
    }

    @Test
    fun duplicatedMessagesDoNotChangeTheState() = runTest {
        val duo = Duo(this, seed = 7)
        duo.connect(GameConfig.CLASSIC)
        duo.placeBoth()
        val shooter = duo.shooter()!!
        val defender = if (shooter == duo.host) duo.guest else duo.host
        val shooterDevice = shooter.device(duo)
        val defenderDevice = defender.device(duo)
        shooter.fire(duo.randomShots(shooter))
        duo.settle()
        val shot = duo.network.wire.last { (from, text) -> from == shooterDevice && text.contains("\"shot\"") }.second
        val result = duo.network.wire.last { (from, text) -> from == defenderDevice && text.contains("\"result\"") }.second
        val shooterBefore = duo.stageOf(shooter)
        val defenderBefore = duo.stageOf(defender)
        val wireBefore = duo.network.wire.size

        duo.network.inject(defenderDevice, shot)
        duo.network.inject(shooterDevice, result)
        duo.network.inject(defenderDevice, shot)
        duo.settle()

        assertEquals(shooterBefore, duo.stageOf(shooter))
        assertEquals(defenderBefore, duo.stageOf(defender))
        assertEquals(wireBefore, duo.network.wire.size, "no se respondió el tiro repetido")
        duo.playToEnd()
        assertTrue(duo.stageOf(duo.host) is Stage.Over)
    }

    @Test
    fun messagesArrivingOutOfOrderAreAppliedInOrder() = runTest {
        val duo = Duo(this, seed = 8)
        val config = GameConfig.CLASSIC
        duo.connect(config)
        duo.guest.startPlacing()
        // El anfitrión confirma («listo») y, al llegar el listo del invitado, sortea («empieza»):
        // los dos mensajes llegan al invitado al revés.
        duo.network.hold(duo.hostDevice)
        duo.host.ready(FleetLayout.random(config, duo.random).toFleet().getOrNull()!!)
        duo.settle()
        duo.guest.ready(FleetLayout.random(config, duo.random).toFleet().getOrNull()!!)
        duo.settle()
        assertEquals(2, duo.network.heldCount())
        assertTrue(duo.stageOf(duo.host) is Stage.Battle)
        duo.network.release(reversed = true)
        duo.settle()
        assertEquals(duo.battle(duo.host).state.firstPlayer, duo.battle(duo.guest).state.firstPlayer)
        duo.playToEnd()
        assertTrue(duo.stageOf(duo.guest) is Stage.Over)
    }

    @Test
    fun differentProtocolVersionsAskToUpdateOnBothPhones() = runTest {
        val duo = Duo(this, guestVersion = PROTOCOL_VERSION + 1)
        duo.connect(GameConfig.CLASSIC)
        advanceTimeBy(2_000)
        duo.settle()
        assertEquals(Stage.Ended(EndReason.VERSION_MISMATCH), duo.stageOf(duo.host))
        assertEquals(Stage.Ended(EndReason.VERSION_MISMATCH), duo.stageOf(duo.guest))
        assertEquals(0, duo.network.connectedLinks)
    }

    @Test
    fun aPhoneFromBeforeTheHideShipsRuleAsksToUpdate() = runTest {
        // La versión 1 no conoce GameConfig.hideUnfoundShips y la ignoraría sin avisar.
        assertEquals(4, PROTOCOL_VERSION)
        val duo = Duo(this, guestVersion = 1)
        duo.connect(GameConfig(hideUnfoundShips = true))
        advanceTimeBy(2_000)
        duo.settle()
        assertEquals(Stage.Ended(EndReason.VERSION_MISMATCH), duo.stageOf(duo.host))
        assertEquals(Stage.Ended(EndReason.VERSION_MISMATCH), duo.stageOf(duo.guest))
    }

    @Test
    fun aVersion2PhoneAndAVersion3PhoneAskToUpdateAndDoNotStartAGame() = runTest {
        // La versión 2 no conoce boardSize, specialShots ni turnTimer y los ignoraría sin avisar.
        val duo = Duo(this, guestVersion = 2)
        duo.connect(GameConfig.CLASSIC)
        advanceTimeBy(2_000)
        duo.settle()
        assertEquals(Stage.Ended(EndReason.VERSION_MISMATCH), duo.stageOf(duo.host))
        assertEquals(Stage.Ended(EndReason.VERSION_MISMATCH), duo.stageOf(duo.guest))
        assertEquals(0, duo.network.connectedLinks)
    }

    @Test
    fun aVersion3PhoneAndAVersion4PhoneAskToUpdateAndDoNotStartAGame() = runTest {
        // La versión 3 rechazaría una salva parcial sin contestar.
        val duo = Duo(this, guestVersion = 3)
        duo.connect(GameConfig(salvo = true))
        advanceTimeBy(2_000)
        duo.settle()
        assertEquals(Stage.Ended(EndReason.VERSION_MISMATCH), duo.stageOf(duo.host))
        assertEquals(Stage.Ended(EndReason.VERSION_MISMATCH), duo.stageOf(duo.guest))
        assertEquals(0, duo.network.connectedLinks)
    }

    @Test
    fun connectionNeedsBothPhonesToAcceptTheCode() = runTest {
        val duo = Duo(this)
        duo.host.host(GameConfig.CLASSIC)
        duo.guest.browse()
        duo.settle()
        duo.guest.join((duo.stageOf(duo.guest) as Stage.Browsing).games.single())
        duo.settle()
        duo.guest.acceptConnection()
        duo.settle()
        assertEquals(0, duo.network.connectionsMade)
        assertTrue((duo.stageOf(duo.guest) as Stage.Verifying).accepted)
        duo.host.rejectConnection()
        duo.settle()
        assertEquals(Stage.Hosting, duo.stageOf(duo.host))
        assertTrue((duo.stageOf(duo.guest) as Stage.Browsing).rejected)
        assertEquals(0, duo.network.connectionsMade)
    }

    @Test
    fun cutMidGameAndReconnectWithinAMinuteKeepsTheSameState() = runTest {
        val duo = Duo(this, seed = 9)
        duo.connect(GameConfig(salvo = true))
        duo.placeBoth()
        repeat(4) { duo.fireOnce() }

        // Corte con un tiro en el aire: el mensaje se pierde.
        val shooter = duo.shooter()!!
        val defender = if (shooter == duo.host) duo.guest else duo.host
        val historyBefore = duo.battle(shooter).state.history
        duo.network.hold(shooter.device(duo))
        shooter.fire(duo.randomShots(shooter))
        duo.settle()
        duo.network.radioOn = false
        duo.network.cut()
        duo.settle()
        for (session in listOf(duo.host, duo.guest)) assertEquals(Link.RECONNECTING, session.state.value.link)
        assertEquals(historyBefore, duo.battle(defender).state.history)
        assertNotNull(duo.battle(shooter).pending)

        advanceTimeBy(40_000)
        duo.settle()
        for (session in listOf(duo.host, duo.guest)) assertEquals(Link.RECONNECTING, session.state.value.link)
        duo.network.radioOn = true
        duo.settle()
        for (session in listOf(duo.host, duo.guest)) assertEquals(Link.CONNECTED, session.state.value.link)
        // El tiro se reenvió y se resolvió una sola vez.
        assertEquals(historyBefore.size + 1, duo.battle(defender).state.history.size)
        assertEquals(duo.battle(defender).state.history, duo.battle(shooter).state.history)
        assertNull(duo.battle(shooter).pending)

        // Ahora se pierde un resultado en el aire.
        val next = duo.shooter()!!
        val nextDefender = if (next == duo.host) duo.guest else duo.host
        duo.network.hold(nextDefender.device(duo))
        next.fire(duo.randomShots(next))
        duo.settle()
        duo.network.cut()
        duo.settle()
        advanceTimeBy(10_000)
        duo.settle()
        for (session in listOf(duo.host, duo.guest)) assertEquals(Link.CONNECTED, session.state.value.link)
        assertEquals(duo.battle(nextDefender).state.history, duo.battle(next).state.history)
        assertNull(duo.battle(next).pending)

        // Mucho tiempo conectados sin jugar: los latidos mantienen la conexión.
        advanceTimeBy(300_000)
        duo.settle()
        for (session in listOf(duo.host, duo.guest)) assertEquals(Link.CONNECTED, session.state.value.link)

        duo.playToEnd()
        val hostOver = duo.stageOf(duo.host) as Stage.Over
        val guestOver = duo.stageOf(duo.guest) as Stage.Over
        assertEquals(hostOver.state.history, guestOver.state.history)
        assertNotNull(hostOver.rivalBoard)
        assertNotNull(guestOver.rivalBoard)
    }

    @Test
    fun withoutReconnectingForAMinuteBothPhonesOfferTheMenu() = runTest {
        val duo = Duo(this, seed = 11)
        duo.connect(GameConfig.CLASSIC)
        duo.placeBoth()
        duo.fireOnce()
        duo.network.radioOn = false
        duo.network.cut()
        duo.settle()
        advanceTimeBy(59_000)
        duo.settle()
        for (session in listOf(duo.host, duo.guest)) {
            assertEquals(Link.RECONNECTING, session.state.value.link)
            assertTrue(duo.stageOf(session) is Stage.Battle)
        }
        advanceTimeBy(2_000)
        duo.settle()
        for (session in listOf(duo.host, duo.guest)) {
            assertEquals(Stage.Ended(EndReason.CONNECTION_LOST), duo.stageOf(session))
        }
        // Ninguno queda anunciándose ni buscando.
        assertNull(duo.hostDevice.advertising)
        assertFalse(duo.guestDevice.discovering)
        duo.network.radioOn = true
        duo.settle()
        assertEquals(1, duo.network.connectionsMade)
    }

    @Test
    fun leavingTheLobbyStopsAdvertising() = runTest {
        val duo = Duo(this)
        duo.host.host(GameConfig.CLASSIC)
        duo.settle()
        assertNotNull(duo.hostDevice.advertising)
        duo.host.pauseLobby()
        assertNull(duo.hostDevice.advertising)
        duo.host.resumeLobby()
        assertNotNull(duo.hostDevice.advertising)
        duo.host.leave()
        assertNull(duo.hostDevice.advertising)
        assertTrue(duo.hostDevice.stopped)
    }

    private fun NearbySession.device(duo: Duo): FakeTransport = if (this == duo.host) duo.hostDevice else duo.guestDevice

    /** Todo objeto del mensaje crudo que se lee como una posición de barco, esté donde esté. */
    private fun shipsIn(text: String): List<ShipPlacement> {
        val found = mutableListOf<ShipPlacement>()
        fun walk(element: JsonElement) {
            when (element) {
                is JsonObject -> {
                    runCatching { strictJson.decodeFromJsonElement(ShipPlacement.serializer(), element) }
                        .getOrNull()?.let(found::add)
                    element.values.forEach(::walk)
                }
                is JsonArray -> element.forEach(::walk)
                else -> Unit
            }
        }
        walk(strictJson.parseToJsonElement(text))
        return found
    }

    private val strictJson = Json
}
