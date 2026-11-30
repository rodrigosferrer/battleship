package com.battleship.online

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.battleship.engine.GameConfig
import com.battleship.nearby.EndpointInfo
import com.battleship.nearby.TransportEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** El transporte de mensajes sobre una sala, contra el emulador de Firebase. */
@RunWith(AndroidJUnit4::class)
class RoomTransportTest {
    private val ana = FirebaseEmulator.app("ana")
    private val beto = FirebaseEmulator.app("beto")
    private lateinit var host: RoomTransport
    private lateinit var guest: RoomTransport
    private lateinit var hostProbe: Probe
    private lateinit var guestProbe: Probe

    @Before
    fun setUp(): Unit = runBlocking {
        FirebaseEmulator.clear()
        FirebaseEmulator.signIn(ana, "ana", "Ana")
        FirebaseEmulator.signIn(beto, "beto", "Beto")
        val created = RoomService(FirebaseEmulator.database(ana), FirebaseEmulator.auth(ana)).create(GameConfig.CLASSIC)
        val joined = RoomService(FirebaseEmulator.database(beto), FirebaseEmulator.auth(beto)).join(created.code) as JoinResult.Joined
        host = RoomTransport(FirebaseEmulator.database(ana), created)
        guest = RoomTransport(FirebaseEmulator.database(beto), joined.room)
        hostProbe = Probe(host)
        guestProbe = Probe(guest)
    }

    @After
    fun tearDown() {
        host.stopAll()
        guest.stopAll()
        FirebaseEmulator.database(ana).goOnline()
        FirebaseEmulator.database(beto).goOnline()
    }

    /** El mismo saludo que Nearby: anunciar, encontrar, pedir, ver el código y aceptar los dos. */
    private suspend fun connect(): Pair<String, String> {
        host.startAdvertising(EndpointInfo("Ana", "ficha-a"))
        guest.startDiscovery()
        val found = guestProbe.await<TransportEvent.EndpointFound>()
        assertEquals(EndpointInfo("Ana", "ficha-a"), found.info)
        guest.requestConnection(found.endpointId, EndpointInfo("Beto", "ficha-b"))
        val guestSide = guestProbe.await<TransportEvent.ConnectionInitiated>()
        val hostSide = hostProbe.await<TransportEvent.ConnectionInitiated>()
        assertEquals(host.room.code, guestSide.code)
        assertEquals(guestSide.code, hostSide.code)
        assertEquals(EndpointInfo("Beto", "ficha-b"), hostSide.info)
        host.acceptConnection(hostSide.endpointId)
        guest.acceptConnection(guestSide.endpointId)
        hostProbe.await<TransportEvent.Connected>()
        guestProbe.await<TransportEvent.Connected>()
        return hostSide.endpointId to guestSide.endpointId
    }

    @Test
    fun messagesArriveInOrderBothWays(): Unit = runBlocking {
        val (toGuest, toHost) = connect()
        val count = 40
        repeat(count) {
            host.send(toGuest, "h$it")
            guest.send(toHost, "g$it")
        }
        val atGuest = List(count) { guestProbe.await<TransportEvent.Received>().text }
        val atHost = List(count) { hostProbe.await<TransportEvent.Received>().text }
        assertEquals(List(count) { "h$it" }, atGuest)
        assertEquals(List(count) { "g$it" }, atHost)
        // Los mensajes entregados se borran.
        val code = host.room.code
        FirebaseEmulator.awaitGone("rooms/$code/messages")
    }

    @Test
    fun presenceDropsWhenTheOtherDeviceDisconnects(): Unit = runBlocking {
        connect()
        withTimeout(10_000) { host.peerOnline.first { it } }
        // Se corta la red del invitado: el servidor ejecuta su onDisconnect y borra su presencia.
        FirebaseEmulator.database(beto).goOffline()
        hostProbe.await<TransportEvent.Disconnected>()
        withTimeout(10_000) { host.peerOnline.first { !it } }
        val code = host.room.code
        FirebaseEmulator.awaitGone("rooms/$code/presence/${guest.room.myUid}")
        // Vuelve la red: vuelve la presencia y el anfitrión ve otra vez al invitado.
        FirebaseEmulator.database(beto).goOnline()
        withTimeout(15_000) { host.peerOnline.first { it } }
        hostProbe.await<TransportEvent.ConnectionInitiated>()
    }

    @Test
    fun afterASilenceCutNobodyGreetsUntilTheOtherGreetsAgain(): Unit = runBlocking {
        val (toGuest, toHost) = connect()
        // La sesión del anfitrión cortó por silencio, pero los dos siguen presentes en la sala:
        // no se vuelve a saludar sola (el otro no contestaría y la espera se reiniciaría).
        host.disconnect(toGuest)
        delay(3_000)
        val meanwhile = generateSequence { hostProbe.events.tryReceive().getOrNull() }.toList()
        assertTrue("$meanwhile", meanwhile.none { it is TransportEvent.ConnectionInitiated })
        // El invitado también cortó y vuelve a buscar: su `hello` nuevo es la señal de vida.
        guest.disconnect(toHost)
        guest.startDiscovery()
        hostProbe.await<TransportEvent.ConnectionInitiated>()
        // Y el anfitrión que vuelve a anunciar es la señal para el invitado.
        host.startAdvertising(EndpointInfo("Ana", "ficha-a"))
        guestProbe.await<TransportEvent.EndpointFound>()
    }

    @Test
    fun whenTheOtherGreetsAgainWhileConnectedTheLinkIsRedone(): Unit = runBlocking {
        val (_, toHost) = connect()
        // El invitado cortó por silencio y vuelve a buscar; el anfitrión todavía se creía conectado.
        guest.disconnect(toHost)
        guest.startDiscovery()
        hostProbe.await<TransportEvent.Disconnected>()
        hostProbe.await<TransportEvent.ConnectionInitiated>()
    }

    @Test
    fun stoppingDeletesTheRoomAndTheOtherSideSeesIt(): Unit = runBlocking {
        connect()
        val code = host.room.code
        host.stopAll()
        guestProbe.await<TransportEvent.Disconnected>()
        withTimeout(10_000) { guest.roomClosed.first { it } }
        FirebaseEmulator.awaitGone("rooms/$code")
        FirebaseEmulator.awaitGone("codes/$code")
        assertFalse(guest.peerOnline.value)
        // Estaban conectados: el otro salió sin esperar ningún plazo.
        assertTrue("${guest.downWhenClosedMs}", guest.downWhenClosedMs < 1_000)
    }

    @Test
    fun theRoomRemembersHowLongTheLinkWasDownWhenItClosed(): Unit = runBlocking {
        val (_, toHost) = connect()
        // El invitado ya había cortado (por silencio) cuando el anfitrión borra la sala.
        guest.disconnect(toHost)
        delay(1_500)
        host.stopAll()
        withTimeout(10_000) { guest.roomClosed.first { it } }
        assertTrue("${guest.downWhenClosedMs}", guest.downWhenClosedMs >= 1_500)
    }

    @Test
    fun theProbeTellsWhetherThisDeviceReachesTheServer(): Unit = runBlocking {
        connect()
        assertTrue(host.probeServer())
        assertTrue(host.reachable.value)
        // Sin red la escritura queda sin confirmar: es este dispositivo el que no llega.
        FirebaseEmulator.database(ana).goOffline()
        assertFalse(host.probeServer(timeoutMs = 2_000))
        assertFalse(host.reachable.value)
        FirebaseEmulator.database(ana).goOnline()
        withTimeout(15_000) { while (!host.probeServer()) delay(500) }
        assertTrue(host.reachable.value)
    }
}
