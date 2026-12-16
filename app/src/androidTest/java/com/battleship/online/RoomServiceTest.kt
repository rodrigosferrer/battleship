package com.battleship.online

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.battleship.engine.GameConfig
import com.battleship.nearby.Role
import com.battleship.online.TournamentPlayTest.MemoryStorage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Salas contra el emulador de Firebase, con las reglas de database.rules.json. */
@RunWith(AndroidJUnit4::class)
class RoomServiceTest {
    private val ana = FirebaseEmulator.app("ana")
    private val beto = FirebaseEmulator.app("beto")
    private val caro = FirebaseEmulator.app("caro")
    private lateinit var anaUid: String
    private lateinit var betoUid: String

    private fun service(app: com.google.firebase.FirebaseApp, codes: (() -> String)? = null) =
        if (codes == null) RoomService(FirebaseEmulator.database(app), FirebaseEmulator.auth(app))
        else RoomService(FirebaseEmulator.database(app), FirebaseEmulator.auth(app), codes)

    @Before
    fun setUp(): Unit = runBlocking {
        FirebaseEmulator.clear()
        anaUid = FirebaseEmulator.signIn(ana, "ana", "Ana")
        betoUid = FirebaseEmulator.signIn(beto, "beto", "Beto")
        FirebaseEmulator.signIn(caro, "caro", "Caro")
        Unit
    }

    @Test
    fun createAndJoin(): Unit = runBlocking {
        val config = GameConfig(repeatTurnOnHit = true, salvo = true)
        val created = service(ana).create(config)
        assertTrue(created.code, Regex("[${RoomCode.ALPHABET}]{6}").matches(created.code))
        assertEquals(Role.HOST, created.role)
        assertEquals(anaUid, created.hostUid)

        val joined = service(beto).join(created.code.lowercase()) as JoinResult.Joined
        assertEquals(Room(created.code, Role.GUEST, anaUid, betoUid, config), joined.room)

        // El que creó la sala vuelve a entrar como anfitrión.
        val again = service(ana).join(created.code) as JoinResult.Joined
        assertEquals(Role.HOST, again.room.role)
        assertEquals(betoUid, again.room.guestUid)
        // Y el invitado también puede volver a entrar.
        assertEquals(Role.GUEST, (service(beto).join(created.code) as JoinResult.Joined).room.role)
    }

    @Test
    fun onlyTheDeviceThatEnteredComesBackToTheRoom(): Unit = runBlocking {
        val here = OnlineMatchStore(MemoryStorage())
        val other = OnlineMatchStore(MemoryStorage())
        val code = service(ana).create(GameConfig.CLASSIC).code
        here.entering(code)
        assertEquals(Role.HOST, (service(ana).join(code.lowercase(), here) as JoinResult.Joined).room.role)
        assertEquals(JoinResult.AlreadyIn, service(ana).join(code, other))

        // Con el amigo adentro, lo mismo; y él vuelve a entrar solo desde donde entró.
        val friend = OnlineMatchStore(MemoryStorage())
        assertEquals(Role.GUEST, (service(beto).join(code, friend) as JoinResult.Joined).room.role)
        assertEquals(betoUid, (service(ana).join(code, here) as JoinResult.Joined).room.guestUid)
        assertEquals(JoinResult.AlreadyIn, service(ana).join(code, other))
        assertEquals(Role.GUEST, (service(beto).join(code, friend) as JoinResult.Joined).room.role)
        assertEquals(JoinResult.AlreadyIn, service(beto).join(code, other))
    }

    @Test
    fun thirdPlayerGetsRoomFull(): Unit = runBlocking {
        val code = service(ana).create(GameConfig.CLASSIC).code
        assertTrue(service(beto).join(code) is JoinResult.Joined)
        assertEquals(JoinResult.Full, service(caro).join(code))
    }

    @Test
    fun unknownCodeDoesNotExist(): Unit = runBlocking {
        assertEquals(JoinResult.NotFound, service(beto).join("QWERTY"))
        assertEquals(JoinResult.NotFound, service(beto).join("12345"))
        assertEquals(JoinResult.NotFound, service(beto).join("ABCDE0"))
    }

    @Test
    fun codeIsUniqueAmongActiveRooms(): Unit = runBlocking {
        val first = service(ana, codes = { "KKKKKK" }).create(GameConfig.CLASSIC)
        assertEquals("KKKKKK", first.code)
        val tries = ArrayDeque(listOf("KKKKKK", "KKKKKK", "MMMMMM"))
        val second = service(beto, codes = { tries.removeFirst() }).create(GameConfig.CLASSIC)
        assertEquals("MMMMMM", second.code)
        // La primera sala sigue siendo de Ana.
        assertEquals(Role.HOST, (service(ana).join("KKKKKK") as JoinResult.Joined).room.role)
    }

    @Test
    fun roomsOlderThanADayDoNotBlockTheCode(): Unit = runBlocking {
        val old = System.currentTimeMillis() - 25L * 60 * 60 * 1000
        FirebaseEmulator.ownerPut("rooms/VVVVVV", """{"host":"alguien","guest":"otro","createdAt":$old,"config":"{}"}""")
        FirebaseEmulator.ownerPut("codes/VVVVVV", """{"host":"alguien","createdAt":$old,"full":true}""")

        assertEquals(JoinResult.NotFound, service(beto).join("VVVVVV"))
        val room = service(ana, codes = { "VVVVVV" }).create(GameConfig.CLASSIC)
        assertEquals("VVVVVV", room.code)
        val joined = service(beto).join("VVVVVV") as JoinResult.Joined
        assertEquals(anaUid, joined.room.hostUid)
        // La sala vieja se reemplazó entera.
        assertTrue(FirebaseEmulator.ownerGet("rooms/VVVVVV/guest").contains(betoUid))
    }

    @Test
    fun leavingDeletesTheRoom(): Unit = runBlocking {
        val code = service(ana).create(GameConfig.CLASSIC).code
        service(beto).join(code)
        service(beto).delete(code)
        assertEquals("null", FirebaseEmulator.ownerGet("rooms/$code"))
        assertEquals("null", FirebaseEmulator.ownerGet("codes/$code"))
        assertEquals(JoinResult.NotFound, service(caro).join(code))
        // Borrar algo que ya no existe no falla.
        service(ana).delete(code)
    }
}
