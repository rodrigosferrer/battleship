package com.battleship.online

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.battleship.engine.GameConfig
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseException
import com.google.firebase.database.ServerValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * database.rules.json directamente: un tercero y alguien sin sesión no pueden leer ni escribir
 * la sala, y un jugador no puede escribir como el otro. Cada rechazo tiene al lado un control
 * positivo para que la prueba no pase por un error de otro tipo.
 */
@RunWith(AndroidJUnit4::class)
class RulesTest {
    private val ana = FirebaseEmulator.app("ana")
    private val beto = FirebaseEmulator.app("beto")
    private val caro = FirebaseEmulator.app("caro")
    private val nadie = FirebaseEmulator.app("nadie")
    private lateinit var anaUid: String
    private lateinit var betoUid: String
    private lateinit var caroUid: String
    private lateinit var code: String

    private fun db(app: com.google.firebase.FirebaseApp) = FirebaseEmulator.database(app)
    private fun room(app: com.google.firebase.FirebaseApp) = db(app).getReference("rooms/$code")

    private fun assertDenied(error: DatabaseError?) {
        assertEquals(error?.message, DatabaseError.PERMISSION_DENIED, error?.code)
    }

    private fun assertDenied(result: Result<*>) {
        val e = result.exceptionOrNull()
        assertTrue("se esperaba permiso denegado: $result", e is DatabaseException && e.message.orEmpty().contains("ermission"))
    }

    @Before
    fun setUp(): Unit = runBlocking {
        FirebaseEmulator.clear()
        anaUid = FirebaseEmulator.signIn(ana, "ana", "Ana")
        betoUid = FirebaseEmulator.signIn(beto, "beto", "Beto")
        caroUid = FirebaseEmulator.signIn(caro, "caro", "Caro")
        FirebaseEmulator.auth(nadie).signOut()
        code = RoomService(db(ana), FirebaseEmulator.auth(ana)).create(GameConfig.CLASSIC).code
        RoomService(db(beto), FirebaseEmulator.auth(beto)).join(code) as JoinResult.Joined
        Unit
    }

    @Test
    fun thirdUserCannotReadOrWriteTheRoom(): Unit = runBlocking {
        assertTrue(room(beto).tryRead().isSuccess)
        assertDenied(room(caro).tryRead())
        assertDenied(room(caro).child("messages").tryRead())

        assertNull(room(beto).child("messages/$betoUid").push().trySet(mapOf("text" to "hola")))
        assertDenied(room(caro).child("messages/$caroUid").push().trySet(mapOf("text" to "hola")))
        assertDenied(room(caro).child("players/$caroUid").trySet(mapOf("name" to "Caro", "token" to "x")))
        assertDenied(room(caro).child("presence/$caroUid").trySet(true))
    }

    @Test
    fun nobodyJoinsAFullRoom(): Unit = runBlocking {
        // Lo que haría RoomService.join, a mano: pisar al invitado o marcar la sala de nuevo.
        assertDenied(db(caro).tryUpdate(mapOf("rooms/$code/guest" to caroUid, "codes/$code/full" to true)))
        assertDenied(room(caro).child("guest").trySet(caroUid))
        assertEquals("\"$betoUid\"", FirebaseEmulator.ownerGet("rooms/$code/guest"))
    }

    @Test
    fun thirdUserCannotDeleteOrReplaceTheRoom(): Unit = runBlocking {
        assertDenied(db(caro).tryUpdate(mapOf("rooms/$code" to null, "codes/$code" to null)))
        val takeover = mapOf(
            "rooms/$code" to mapOf("host" to caroUid, "createdAt" to ServerValue.TIMESTAMP, "config" to "{}"),
            "codes/$code" to mapOf("host" to caroUid, "createdAt" to ServerValue.TIMESTAMP, "full" to false),
        )
        assertDenied(db(caro).tryUpdate(takeover))
        assertTrue(FirebaseEmulator.ownerGet("rooms/$code/host").contains(anaUid))
    }

    @Test
    fun playersCannotWriteAsTheOtherPlayer(): Unit = runBlocking {
        assertNull(room(ana).child("messages/$anaUid").push().trySet(mapOf("text" to "turno")))
        assertDenied(room(beto).child("messages/$anaUid").push().trySet(mapOf("text" to "falso")))
        assertDenied(room(beto).child("presence/$anaUid").trySet(true))
        assertDenied(room(beto).child("players/$anaUid").trySet(mapOf("name" to "Ana", "token" to "x")))
        // Pero cualquiera de los dos borra los mensajes que recibió.
        val key = room(ana).child("messages/$anaUid").push()
        assertNull(key.trySet(mapOf("text" to "leído")))
        assertNull(room(beto).child("messages/$anaUid/${key.key}").trySet(null))
    }

    @Test
    fun playersWriteTheirOwnHelloButNothingElse(): Unit = runBlocking {
        val mine = room(beto).child("players/$betoUid")
        assertNull(mine.trySet(mapOf("name" to "Beto", "token" to "x", "hello" to "abc123")))
        assertDenied(mine.trySet(mapOf("name" to "Beto", "token" to "x", "hello" to "h".repeat(65))))
        assertDenied(mine.trySet(mapOf("name" to "Beto", "token" to "x", "otro" to "y")))
        assertDenied(room(ana).child("players/$betoUid/hello").trySet("falso"))
    }

    @Test
    fun signedOutUserIsRejected(): Unit = runBlocking {
        assertNull(FirebaseEmulator.auth(nadie).currentUser)
        assertDenied(db(nadie).getReference("codes/$code").tryRead())
        assertDenied(db(nadie).getReference("rooms/$code").tryRead())
        val room = mapOf(
            "rooms/QQQQQQ" to mapOf("host" to "x", "createdAt" to ServerValue.TIMESTAMP, "config" to "{}"),
            "codes/QQQQQQ" to mapOf("host" to "x", "createdAt" to ServerValue.TIMESTAMP, "full" to false),
        )
        assertDenied(db(nadie).tryUpdate(room))
        assertTrue(db(caro).getReference("codes/$code").tryRead().isSuccess)
    }
}
