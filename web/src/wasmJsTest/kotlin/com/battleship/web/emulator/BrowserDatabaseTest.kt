package com.battleship.web.emulator

import com.battleship.engine.GameConfig
import com.battleship.nearby.Link
import com.battleship.nearby.NearbySession
import com.battleship.nearby.Stage
import com.battleship.online.DataNode
import com.battleship.online.DatabaseFailure
import com.battleship.online.JoinResult
import com.battleship.online.OnlineMatchStore
import com.battleship.online.RoomTransport
import com.battleship.online.onlineSession
import com.battleship.web.BrowserStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay

class BrowserDatabaseTest {
    @Test
    fun valuesComeBackAsTheyWereWritten() = emulatorTest {
        val ana = Browser.open("ana")
        val room = ana.rooms.create(GameConfig())
        val uid = ana.backend.uid()
        val messages = "rooms/${room.code}/messages/$uid"

        // Claves 0, 1, 2…: el SDK las daría como lista.
        val texts = listOf("«ñ»", "con \"comillas\"\n", "3")
        assertNull(ana.backend.database.write(texts.withIndex().associate { (i, text) -> "$messages/$i" to mapOf("text" to text) }))
        val read = ana.backend.database.read(messages)
        assertEquals(listOf("0", "1", "2"), read.children.map { it.key })
        assertEquals(texts, read.children.map { it.child("text").string })

        val index = ana.backend.database.read("codes/${room.code}")
        assertEquals(false, index.child("full").boolean)
        assertNotNull(index.child("createdAt").long, "la hora que puso el servidor")
        assertFalse(ana.backend.database.read("$messages/9").exists)
        ana.rooms.delete(room.code)
    }

    @Test
    fun answersArriveAfterTheCallAndStopWhenClosed() = emulatorTest {
        val ana = Browser.open("ana")
        val room = ana.rooms.create(GameConfig())
        val path = "codes/${room.code}"
        val seen = mutableListOf<DataNode>()
        val first = CompletableDeferred<Unit>()
        ana.backend.database.watch(path) { seen += it; first.complete(Unit) }
        first.await()

        // Con el valor ya en memoria, el SDK contesta adentro de la llamada.
        var returned = false
        val inside = CompletableDeferred<Boolean>()
        ana.backend.database.watch(path) { inside.complete(returned) }
        returned = true
        assertTrue(inside.await(), "el aviso llegó antes de que la llamada volviera")

        val closed = mutableListOf<DataNode>()
        ana.backend.database.watch(path) { closed += it }.close()
        delay(200)
        assertEquals(emptyList(), closed)
        ana.rooms.delete(room.code)
    }

    @Test
    fun theRulesRejectASpyAsPermissionDenied() = emulatorTest {
        val ana = Browser.open("ana")
        val eva = Browser.open("eva")
        val room = ana.rooms.create(GameConfig())
        val failure = CompletableDeferred<DatabaseFailure>()
        eva.backend.database.watch("rooms/${room.code}", onCancelled = { failure.complete(it) }) {}
        assertTrue(failure.await().permissionDenied)
        assertEquals(true, eva.backend.database.write(mapOf("rooms/${room.code}/host" to eva.backend.uid()))?.permissionDenied)
        ana.rooms.delete(room.code)
    }

    @Test
    fun joiningTellsApartUnknownFullAndOwnRooms() = emulatorTest {
        val ana = Browser.open("ana")
        val anaPhone = Browser.open("ana-phone", sub = ana.sub)
        val beto = Browser.open("beto")
        val eva = Browser.open("eva")
        // Un dispositivo que no entró a ninguna sala.
        val store = OnlineMatchStore(BrowserStorage("test_${ana.sub}"))
        assertEquals(JoinResult.NotFound, ana.rooms.join("ZZZZZZ", store))
        assertEquals(JoinResult.NotFound, ana.rooms.join("ABC", store))

        val match = startMatch(ana, beto, GameConfig())
        val code = match.hostRoom.code
        playTurns(match.both, 1)
        assertEquals(JoinResult.Full, eva.rooms.join(code, store))
        assertEquals(JoinResult.AlreadyIn, anaPhone.rooms.join(code, store))
        // Tampoco entra con la app del primero en segundo plano.
        ana.backend.database.goOffline()
        match.guest.awaitLink(Link.RECONNECTING)
        assertEquals(JoinResult.AlreadyIn, anaPhone.rooms.join(code, store))
        ana.backend.database.goOnline()
        match.both.forEach { it.awaitLink(Link.CONNECTED) }

        // La partida en curso sigue igual.
        playTurns(match.both, 2)
        assertSameShots(match.both)
        match.both.forEach { it.leave() }
    }

    /** La página se recarga mientras espera: no hay partida guardada y la persona escribe el código de su sala. */
    @Test
    fun theHostComesBackAfterAReloadBeforeOrAfterTheRivalEnters() = emulatorTest {
        for (rivalEntered in listOf(false, true)) {
            val before = Browser.open("ana")
            val storage = BrowserStorage("test_${before.sub}")
            val created = before.rooms.create(GameConfig())
            OnlineMatchStore(storage).entering(created.code)
            onlineSession(RoomTransport(before.backend, created), created, this, "Ana")
            awaitThere("rooms/${created.code}/players/${created.hostUid}")
            before.backend.database.goOffline()

            val beto = Browser.open("beto")
            suspend fun rival(): NearbySession {
                val room = assertIs<JoinResult.Joined>(beto.rooms.join(created.code, OnlineMatchStore(BrowserStorage("test_${beto.sub}")))).room
                return onlineSession(RoomTransport(beto.backend, room), room, this, "Beto").first
            }
            val early = if (rivalEntered) rival().also { delay(500) } else null

            val ana = Browser.open("ana", sub = before.sub)
            val room = assertIs<JoinResult.Joined>(ana.rooms.join(created.code.lowercase(), OnlineMatchStore(storage))).room
            val host = onlineSession(RoomTransport(ana.backend, room), room, this, "Ana").first
            val guest = early ?: rival()
            guest.await { it == Stage.Rules }
            guest.startPlacing()
            val match = Match(created, room, host, guest).also { it.placeFleets() }
            playTurns(match.both, 2)
            assertSameShots(match.both)
            match.both.forEach { it.leave() }
        }
    }
}
