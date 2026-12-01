package com.battleship.online

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.battleship.engine.GameConfig
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Torneos contra el emulador de Firebase, con las reglas de database.rules.json. */
@RunWith(AndroidJUnit4::class)
class TournamentServiceTest {
    private val ana = FirebaseEmulator.app("ana")
    private val beto = FirebaseEmulator.app("beto")
    private val caro = FirebaseEmulator.app("caro")
    private val dani = FirebaseEmulator.app("dani")
    private lateinit var anaUid: String
    private lateinit var betoUid: String
    private lateinit var caroUid: String
    private lateinit var daniUid: String

    private fun service(app: FirebaseApp, codes: (() -> String)? = null) =
        if (codes == null) TournamentService(FirebaseEmulator.database(app), FirebaseEmulator.auth(app))
        else TournamentService(FirebaseEmulator.database(app), FirebaseEmulator.auth(app), codes)

    private fun db(app: FirebaseApp) = FirebaseEmulator.database(app)

    @Before
    fun setUp(): Unit = runBlocking {
        FirebaseEmulator.clear()
        anaUid = FirebaseEmulator.signIn(ana, "ana", "Ana")
        betoUid = FirebaseEmulator.signIn(beto, "beto", "Beto")
        caroUid = FirebaseEmulator.signIn(caro, "caro", "Caro")
        daniUid = FirebaseEmulator.signIn(dani, "dani", "Dani")
        Unit
    }

    @Test
    fun createAndThreePlayersJoin(): Unit = runBlocking {
        val config = GameConfig(repeatTurnOnHit = true, salvo = true)
        val code = service(ana).create("  Copa de verano  ", config, "Ana")
        assertTrue(code, Regex("[${RoomCode.ALPHABET}]{6}").matches(code))

        // El código se escribe como venga: minúsculas, espacios, guiones.
        assertEquals(TournamentJoin.Joined(code), service(beto).join(code.lowercase(), "Beto"))
        assertEquals(TournamentJoin.Joined(code), service(caro).join(" ${code.take(3)} ${code.drop(3)} ", "Caro"))
        assertEquals(TournamentJoin.Joined(code), service(dani).join(code, "Dani"))
        // Volver a anotarse no ocupa otro lugar.
        assertEquals(TournamentJoin.Joined(code), service(beto).join(code, "Otro nombre"))

        val seen = service(dani).fetch(code)!!
        assertEquals("Copa de verano", seen.name)
        assertEquals(anaUid, seen.ownerUid)
        assertEquals(TournamentState.SIGNUP, seen.state)
        assertEquals(config, seen.config)
        assertEquals(
            listOf(
                TournamentPlayer(anaUid, "Ana", 0),
                TournamentPlayer(betoUid, "Beto", 1),
                TournamentPlayer(caroUid, "Caro", 2),
                TournamentPlayer(daniUid, "Dani", 3),
            ),
            seen.players,
        )
        assertTrue(seen.matches.isEmpty())

        // Cada uno lo tiene en «mis torneos»: el que lo creó y los que se anotaron.
        assertEquals(listOf(code), service(ana).mine().map { it.code })
        assertEquals(listOf(code), service(caro).mine().map { it.code })
    }

    @Test
    fun unknownCodeDoesNotExist(): Unit = runBlocking {
        assertEquals(TournamentJoin.NotFound, service(beto).join("QWERTY", "Beto"))
        assertEquals(TournamentJoin.NotFound, service(beto).join("12345", "Beto"))
        // El código de una sala no es el de un torneo: son espacios distintos.
        val room = RoomService(db(ana), FirebaseEmulator.auth(ana)).create(GameConfig.CLASSIC).code
        assertEquals(TournamentJoin.NotFound, service(beto).join(room, "Beto"))
        assertTrue(service(beto).mine().isEmpty())
    }

    @Test
    fun codeIsUniqueAmongTournamentsAndApartFromRooms(): Unit = runBlocking {
        assertEquals("KKKKKK", service(ana, codes = { "KKKKKK" }).create("Uno", GameConfig.CLASSIC, "Ana"))
        val tries = ArrayDeque(listOf("KKKKKK", "KKKKKK", "MMMMMM"))
        assertEquals("MMMMMM", service(beto, codes = { tries.removeFirst() }).create("Dos", GameConfig.CLASSIC, "Beto"))
        assertEquals(anaUid, service(ana).fetch("KKKKKK")!!.ownerUid)
        // Una sala puede tener el mismo código que un torneo, y al revés.
        val room = RoomService(db(caro), FirebaseEmulator.auth(caro), { "KKKKKK" }).create(GameConfig.CLASSIC)
        assertEquals("KKKKKK", room.code)
        assertEquals("NNNNNN", RoomService(db(caro), FirebaseEmulator.auth(caro), { "NNNNNN" }).create(GameConfig.CLASSIC).code)
        assertEquals("NNNNNN", service(dani, codes = { "NNNNNN" }).create("Tres", GameConfig.CLASSIC, "Dani"))
    }

    @Test
    fun nobodyJoinsAStartedTournament(): Unit = runBlocking {
        val code = service(ana).create("Copa", GameConfig.CLASSIC, "Ana")
        service(beto).join(code, "Beto")
        service(caro).join(code, "Caro")
        assertTrue(service(ana).start(code))
        assertEquals(TournamentJoin.Started, service(dani).join(code, "Dani"))
        // Los anotados sí pueden volver a entrar.
        assertEquals(TournamentJoin.Joined(code), service(caro).join(code, "Caro"))
        service(ana).close(code)
        assertEquals(TournamentJoin.Started, service(dani).join(code, "Dani"))
        assertNull(service(dani).fetch(code))
    }

    @Test
    fun theNinthPlayerIsRejected(): Unit = runBlocking {
        val code = service(ana).create("Copa", GameConfig.CLASSIC, "Ana")
        val apps = (1..8).map { FirebaseEmulator.app("p$it") }
        val uids = apps.mapIndexed { i, app -> FirebaseEmulator.signIn(app, "p${i + 1}", "P${i + 1}") }
        for (i in 0 until 7) assertEquals(TournamentJoin.Joined(code), service(apps[i]).join(code, "P${i + 1}"))
        assertEquals(TournamentJoin.Full, service(apps[7]).join(code, "P8"))
        val full = service(ana).fetch(code)!!
        assertEquals(8, full.players.size)
        assertFalse(uids[7] in full.players.map { it.uid })

        // Sale uno y el noveno ocupa su lugar.
        service(apps[2]).leave(code)
        assertEquals(TournamentJoin.Joined(code), service(apps[7]).join(code, "P8"))
        assertEquals(TournamentPlayer(uids[7], "P8", 3), service(ana).fetch(code)!!.player(uids[7]))
        assertEquals(TournamentJoin.Full, service(apps[2]).join(code, "P3"))
    }

    @Test
    fun leaveAndKickBeforeTheStart(): Unit = runBlocking {
        val code = service(ana).create("Copa", GameConfig.CLASSIC, "Ana")
        service(beto).join(code, "Beto")
        service(caro).join(code, "Caro")
        service(dani).join(code, "Dani")

        // Beto sale solo: deja de verlo y ya no está entre sus torneos.
        service(beto).leave(code)
        assertNull(service(beto).fetch(code))
        assertTrue(service(beto).mine().isEmpty())
        assertEquals(listOf(anaUid, caroUid, daniUid), service(ana).fetch(code)!!.players.map { it.uid })

        // La organizadora saca a Caro, que estaba mirando el torneo: se entera y lo pierde de su lista.
        val watching = service(caro).watch(code)
        assertNotNull(withTimeout(10_000) { watching.first() })
        service(ana).kick(code, caroUid)
        assertNull(withTimeout(10_000) { service(caro).watch(code).first() })
        assertTrue(service(caro).mine().isEmpty())
        assertEquals("null", FirebaseEmulator.ownerGet("userTournaments/$caroUid"))
        assertEquals(listOf(anaUid, daniUid), service(ana).fetch(code)!!.players.map { it.uid })

        // Los dos pueden volver a anotarse mientras dure la inscripción.
        assertEquals(TournamentJoin.Joined(code), service(caro).join(code, "Caro"))
        assertEquals(TournamentPlayer(caroUid, "Caro", 1), service(ana).fetch(code)!!.player(caroUid))
    }

    @Test
    fun startNeedsThreePlayersAndDefinesEveryMatch(): Unit = runBlocking {
        val code = service(ana).create("Copa", GameConfig.CLASSIC, "Ana")
        assertFalse(service(ana).start(code))
        service(beto).join(code, "Beto")
        assertFalse(service(ana).start(code))
        assertEquals(TournamentState.SIGNUP, service(beto).fetch(code)!!.state)

        service(caro).join(code, "Caro")
        assertTrue(service(ana).start(code))
        val started = service(caro).fetch(code)!!
        assertEquals(TournamentState.PLAYING, started.state)
        assertEquals(
            listOf(anaUid to betoUid, anaUid to caroUid, betoUid to caroUid),
            started.matches.map { it.a.uid to it.b.uid },
        )
        assertTrue(started.matches.all { it.status == MatchStatus.PENDING })
        assertEquals(setOf(1), started.standings.map { it.position }.toSet())
    }

    @Test
    fun closeKeepsTheTournamentAsHistoryAndTheOrganizerDeletesIt(): Unit = runBlocking {
        val code = service(ana).create("Copa", GameConfig.CLASSIC, "Ana")
        service(beto).join(code, "Beto")
        service(caro).join(code, "Caro")
        service(ana).start(code)
        service(ana).close(code)
        assertEquals(TournamentState.CLOSED, service(beto).mine().single().state)

        service(ana).delete(code)
        FirebaseEmulator.awaitGone("tournaments/$code")
        assertTrue(service(ana).mine().isEmpty())
        // A los demás se les va de la lista la próxima vez que la miran.
        assertTrue(service(beto).mine().isEmpty())
        assertEquals("null", FirebaseEmulator.ownerGet("userTournaments/$betoUid"))
        assertEquals(TournamentJoin.NotFound, service(dani).join(code, "Dani"))
    }

    @Test
    fun presenceShowsWhoHasTheTournamentOpen(): Unit = runBlocking {
        val code = service(ana).create("Copa", GameConfig.CLASSIC, "Ana")
        service(beto).join(code, "Beto")
        val anaHere = service(ana).present(code)
        val betoHere = service(beto).present(code)
        withTimeout(10_000) { service(ana).watch(code).first { it?.online == setOf(anaUid, betoUid) } }
        betoHere.close()
        withTimeout(10_000) { service(ana).watch(code).first { it?.online == setOf(anaUid) } }
        anaHere.close()
    }
}
