package com.battleship.online

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.battleship.engine.GameConfig
import com.google.firebase.FirebaseApp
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
 * Las reglas de los torneos en database.rules.json, escribiendo directo en la base: quién lee,
 * quién empieza, cierra, saca y borra, y quién escribe cada informe. Cada rechazo tiene al lado un
 * control positivo para que la prueba no pase por un error de otro tipo. También el formato del
 * resultado: los informes se escriben a mano y se mira qué entra en la tabla.
 *
 * Ana organiza; Beto y Caro están anotados; Dani tiene sesión pero no está anotado; «nadie» no
 * tiene sesión.
 */
@RunWith(AndroidJUnit4::class)
class TournamentRulesTest {
    private val ana = FirebaseEmulator.app("ana")
    private val beto = FirebaseEmulator.app("beto")
    private val caro = FirebaseEmulator.app("caro")
    private val dani = FirebaseEmulator.app("dani")
    private val nadie = FirebaseEmulator.app("nadie")
    private lateinit var anaUid: String
    private lateinit var betoUid: String
    private lateinit var caroUid: String
    private lateinit var daniUid: String
    private lateinit var code: String

    private fun db(app: FirebaseApp) = FirebaseEmulator.database(app)
    private fun service(app: FirebaseApp) = TournamentService(db(app), FirebaseEmulator.auth(app))
    private fun tournament(app: FirebaseApp) = db(app).getReference("tournaments/$code")
    private fun report(app: FirebaseApp, from: String, rival: String) = tournament(app).child("reports/$from/$rival")
    private fun result(winner: String, shots: Int = 40, hits: Int = 17) = mapOf("winner" to winner, "shots" to shots, "hits" to hits)

    private fun assertDenied(error: DatabaseError?) {
        assertEquals(error?.message, DatabaseError.PERMISSION_DENIED, error?.code)
    }

    private fun assertDenied(result: Result<*>) {
        val e = result.exceptionOrNull()
        assertTrue("se esperaba permiso denegado: $result", e is DatabaseException && e.message.orEmpty().contains("ermission"))
    }

    /** Lo que haría TournamentService.join, a mano, en el lugar [slot]. */
    private suspend fun joinByHand(app: FirebaseApp, uid: String, slot: String, target: String = code) = db(app).tryUpdate(
        mapOf(
            "tournaments/$target/slots/$slot" to uid,
            "tournaments/$target/players/$uid" to mapOf("name" to "X", "slot" to slot),
        ),
    )

    /** Lo que haría TournamentService.leave o kick, a mano. */
    private suspend fun removeByHand(app: FirebaseApp, uid: String, slot: String) = db(app).tryUpdate(
        mapOf("tournaments/$code/slots/$slot" to null, "tournaments/$code/players/$uid" to null),
    )

    private suspend fun start() = assertTrue(service(ana).start(code))

    @Before
    fun setUp(): Unit = runBlocking {
        FirebaseEmulator.clear()
        anaUid = FirebaseEmulator.signIn(ana, "ana", "Ana")
        betoUid = FirebaseEmulator.signIn(beto, "beto", "Beto")
        caroUid = FirebaseEmulator.signIn(caro, "caro", "Caro")
        daniUid = FirebaseEmulator.signIn(dani, "dani", "Dani")
        FirebaseEmulator.auth(nadie).signOut()
        code = service(ana).create("Copa", GameConfig.CLASSIC, "Ana")
        service(beto).join(code, "Beto")
        service(caro).join(code, "Caro")
        Unit
    }

    @Test
    fun onlyEnrolledPlayersReadTheTournament(): Unit = runBlocking {
        assertTrue(tournament(beto).tryRead().isSuccess)
        assertDenied(tournament(dani).tryRead())
        assertDenied(tournament(dani).child("players").tryRead())
        assertDenied(tournament(dani).child("name").tryRead())
        assertDenied(db(dani).getReference("tournaments").tryRead())
        // Quien tiene el código solo ve lo que hace falta para anotarse: el estado y los lugares.
        assertEquals("signup", tournament(dani).child("state").tryRead().getOrThrow().value)
        assertEquals(3L, tournament(dani).child("slots").tryRead().getOrThrow().childrenCount)

        start()
        assertTrue(tournament(caro).child("reports").tryRead().isSuccess)
        assertDenied(tournament(dani).tryRead())
        assertDenied(tournament(dani).child("reports").tryRead())
        // Mis torneos son míos.
        assertTrue(db(beto).getReference("userTournaments/$betoUid").tryRead().isSuccess)
        assertDenied(db(dani).getReference("userTournaments/$betoUid").tryRead())
        assertDenied(db(dani).getReference("userTournaments/$betoUid/$code").trySet(null))
    }

    @Test
    fun aPlayerCannotStartCloseKickOrDelete(): Unit = runBlocking {
        assertDenied(tournament(beto).child("state").trySet("playing"))
        assertDenied(removeByHand(beto, caroUid, "2"))
        assertDenied(tournament(beto).child("players/$caroUid").trySet(null))
        assertDenied(tournament(beto).child("slots/2").trySet(null))
        assertDenied(tournament(beto).trySet(null))
        assertDenied(tournament(beto).child("owner").trySet(betoUid))
        assertDenied(tournament(beto).child("name").trySet("De Beto"))
        assertDenied(tournament(beto).child("config").trySet("{}"))
        // Tampoco quien no está anotado.
        assertDenied(tournament(dani).child("state").trySet("playing"))
        assertDenied(removeByHand(dani, caroUid, "2"))
        assertDenied(tournament(dani).trySet(null))

        // La organizadora sí: saca a Caro (que vuelve), empieza y cierra.
        assertNull(removeByHand(ana, caroUid, "2"))
        assertNull(joinByHand(caro, caroUid, "2"))
        assertNull(tournament(ana).child("state").trySet("playing"))
        assertDenied(tournament(beto).child("state").trySet("closed"))
        assertDenied(tournament(beto).child("state").trySet("signup"))
        assertDenied(tournament(beto).trySet(null))
        assertNull(tournament(ana).child("state").trySet("closed"))
        assertDenied(tournament(beto).trySet(null))
        assertNull(tournament(ana).trySet(null))
    }

    @Test
    fun theOrganizerOnlyMovesTheTournamentForward(): Unit = runBlocking {
        // No se saltea la inscripción, no se saca a sí misma, no cambia lo que ya está fijado.
        assertDenied(tournament(ana).child("state").trySet("closed"))
        assertDenied(removeByHand(ana, anaUid, "0"))
        assertDenied(tournament(ana).child("name").trySet("Otro nombre"))
        assertDenied(tournament(ana).child("config").trySet("{}"))
        assertDenied(tournament(ana).child("players/$betoUid/name").trySet("Otro"))
        // No anota a nadie por su cuenta.
        assertDenied(joinByHand(ana, daniUid, "3"))

        start()
        // Con el torneo empezado nadie se anota, ni sale, ni se saca a nadie.
        assertDenied(joinByHand(dani, daniUid, "3"))
        assertDenied(removeByHand(caro, caroUid, "2"))
        assertDenied(removeByHand(ana, caroUid, "2"))
        assertDenied(tournament(ana).child("state").trySet("signup"))
        assertNull(tournament(ana).child("state").trySet("closed"))
        assertDenied(tournament(ana).child("state").trySet("playing"))
    }

    @Test
    fun nobodyTakesAnotherPlaceOrANinthOne(): Unit = runBlocking {
        // Un lugar ocupado, dos lugares a la vez, un lugar que no existe, o a medias.
        assertDenied(joinByHand(dani, daniUid, "1"))
        assertDenied(
            db(dani).tryUpdate(
                mapOf(
                    "tournaments/$code/slots/3" to daniUid,
                    "tournaments/$code/slots/4" to daniUid,
                    "tournaments/$code/players/$daniUid" to mapOf("name" to "Dani", "slot" to "3"),
                ),
            ),
        )
        assertDenied(joinByHand(dani, daniUid, "8"))
        assertDenied(joinByHand(dani, daniUid, "03"))
        assertDenied(tournament(dani).child("slots/3").trySet(daniUid))
        assertDenied(tournament(dani).child("players/$daniUid").trySet(mapOf("name" to "Dani", "slot" to "3")))
        // Ni anota a otro.
        assertDenied(joinByHand(beto, daniUid, "3"))
        // Un anotado no ocupa un segundo lugar.
        assertDenied(joinByHand(beto, betoUid, "3"))
        assertNull(joinByHand(dani, daniUid, "3"))

        // Un torneo no nace con anotados de más ni ya empezado.
        fun fresh(state: String, slots: Map<String, String>) = mapOf(
            "owner" to daniUid, "name" to "Trampa", "createdAt" to ServerValue.TIMESTAMP, "config" to "{}", "state" to state,
            "slots" to slots,
            "players" to slots.entries.associate { (slot, uid) -> uid to mapOf("name" to "X", "slot" to slot) },
        )
        val other = db(dani).getReference("tournaments/ZZZZZZ")
        assertDenied(other.trySet(fresh("signup", mapOf("0" to daniUid, "1" to betoUid))))
        assertDenied(other.trySet(fresh("playing", mapOf("0" to daniUid))))
        assertDenied(other.trySet(fresh("signup", mapOf("0" to betoUid))))
        assertNull(other.trySet(fresh("signup", mapOf("0" to daniUid))))
        // Ni pisa uno que ya existe.
        assertDenied(tournament(dani).trySet(fresh("signup", mapOf("0" to daniUid))))
    }

    @Test
    fun eachPlayerWritesOnlyTheirOwnReportOfTheirOwnMatches(): Unit = runBlocking {
        start()
        assertNull(report(beto, betoUid, caroUid).trySet(result(betoUid)))
        // El informe de otro: ni el rival, ni la organizadora, ni un tercero.
        assertDenied(report(beto, caroUid, betoUid).trySet(result(betoUid)))
        assertDenied(report(ana, caroUid, betoUid).trySet(result(betoUid)))
        assertDenied(report(dani, caroUid, betoUid).trySet(result(betoUid)))
        assertDenied(tournament(beto).child("reports").trySet(mapOf(caroUid to mapOf(betoUid to result(betoUid)))))
        // Una partida ajena: quien no está anotado no informa, y no hay partida contra él ni contra uno mismo.
        assertDenied(report(dani, daniUid, betoUid).trySet(result(daniUid)))
        assertDenied(report(beto, betoUid, daniUid).trySet(result(betoUid)))
        assertDenied(report(beto, betoUid, betoUid).trySet(result(betoUid)))
        // El ganador es uno de los dos de la partida.
        assertDenied(report(ana, anaUid, betoUid).trySet(result(caroUid)))
        // Números que no pueden ser.
        assertDenied(report(ana, anaUid, betoUid).trySet(result(anaUid, shots = 10, hits = 11)))
        assertDenied(report(ana, anaUid, betoUid).trySet(result(anaUid, shots = 145, hits = 17)))
        assertDenied(report(ana, anaUid, betoUid).trySet(result(anaUid, shots = -1, hits = -1)))
        assertDenied(report(ana, anaUid, betoUid).trySet(mapOf("winner" to anaUid, "shots" to 40.5, "hits" to 17)))
        assertDenied(report(ana, anaUid, betoUid).trySet(mapOf("winner" to anaUid, "shots" to 40)))
        assertDenied(report(ana, anaUid, betoUid).trySet(result(anaUid) + ("extra" to true)))
        // Hasta 144 tiros, las celdas del tablero grande (12×12).
        assertNull(report(ana, anaUid, betoUid).trySet(result(anaUid, shots = 120, hits = 17)))
        assertNull(report(ana, anaUid, betoUid).trySet(result(anaUid)))
        // Un informe no se borra.
        assertDenied(report(ana, anaUid, betoUid).trySet(null))
        // Sin sesión, nada.
        assertDenied(report(nadie, betoUid, caroUid).trySet(result(betoUid)))
    }

    @Test
    fun reportsOnlyWhileTheTournamentIsBeingPlayed(): Unit = runBlocking {
        // En inscripción todavía no hay partidas.
        assertDenied(report(beto, betoUid, caroUid).trySet(result(betoUid)))
        start()
        assertNull(report(beto, betoUid, caroUid).trySet(result(betoUid)))
        service(ana).close(code)
        // Cerrado: la tabla es final.
        assertDenied(report(caro, caroUid, betoUid).trySet(result(betoUid)))
        assertDenied(report(beto, betoUid, caroUid).trySet(result(caroUid)))
        assertDenied(report(ana, anaUid, betoUid).trySet(result(anaUid)))
    }

    @Test
    fun signedOutUserCanDoNothing(): Unit = runBlocking {
        assertDenied(tournament(nadie).tryRead())
        assertDenied(tournament(nadie).child("state").tryRead())
        assertDenied(tournament(nadie).child("slots").tryRead())
        assertDenied(db(nadie).getReference("userTournaments/$betoUid").tryRead())
        assertDenied(joinByHand(nadie, "alguien", "3"))
        assertDenied(tournament(nadie).child("state").trySet("playing"))
        assertDenied(tournament(nadie).child("presence/$betoUid").trySet(true))
        assertDenied(tournament(nadie).trySet(null))
        assertDenied(db(nadie).getReference("userTournaments/alguien/$code").trySet(true))
        assertDenied(
            db(nadie).getReference("tournaments/ZZZZZZ").trySet(
                mapOf(
                    "owner" to "alguien", "name" to "X", "createdAt" to ServerValue.TIMESTAMP, "config" to "{}", "state" to "signup",
                    "slots" to mapOf("0" to "alguien"), "players" to mapOf("alguien" to mapOf("name" to "X", "slot" to "0")),
                ),
            ),
        )
        // Control: con sesión, el estado y los lugares sí se leen.
        assertTrue(tournament(dani).child("state").tryRead().isSuccess)
    }

    @Test
    fun presenceIsOnlyForEnrolledPlayersAndOnlyTheirOwn(): Unit = runBlocking {
        assertNull(tournament(beto).child("presence/$betoUid").trySet(true))
        assertDenied(tournament(beto).child("presence/$caroUid").trySet(true))
        assertDenied(tournament(dani).child("presence/$daniUid").trySet(true))
        assertDenied(tournament(beto).child("presence/$betoUid").trySet("sí"))
        assertNull(tournament(beto).child("presence/$betoUid").trySet(null))
    }

    // ------------------------------------------------------------------ El resultado

    @Test
    fun twoMatchingReportsEnterTheTable(): Unit = runBlocking {
        start()
        assertNull(report(ana, anaUid, betoUid).trySet(result(anaUid, shots = 40, hits = 17)))
        assertNull(report(beto, betoUid, anaUid).trySet(result(anaUid, shots = 38, hits = 9)))

        val seen = service(caro).fetch(code)!!
        val match = seen.matches.single { it.includes(anaUid) && it.includes(betoUid) }
        assertEquals(MatchStatus.CONFIRMED, match.status)
        assertEquals(anaUid, match.winner?.uid)
        assertEquals(
            listOf(
                Standing(anaUid, 1, played = 1, won = 1, lost = 0, shots = 40, hits = 17),
                Standing(betoUid, 2, played = 1, won = 0, lost = 1, shots = 38, hits = 9),
                Standing(caroUid, 3, played = 0, won = 0, lost = 0, shots = 0, hits = 0),
            ),
            seen.standings,
        )
        // Confirmado, ninguno de los dos lo cambia.
        assertDenied(report(beto, betoUid, anaUid).trySet(result(betoUid)))
        assertDenied(report(ana, anaUid, betoUid).trySet(result(anaUid, shots = 20, hits = 17)))

        // Al cerrar, la tabla queda final y la primera es la campeona.
        service(ana).close(code)
        val closed = service(beto).fetch(code)!!
        assertEquals(seen.standings, closed.standings)
        assertEquals(listOf(anaUid), closed.champions.map { it.uid })
    }

    @Test
    fun aSingleReportIsUnconfirmedAndDoesNotCount(): Unit = runBlocking {
        start()
        assertNull(report(ana, anaUid, betoUid).trySet(result(anaUid)))
        val seen = service(beto).fetch(code)!!
        val match = seen.matches.single { it.includes(anaUid) && it.includes(betoUid) }
        assertEquals(MatchStatus.UNCONFIRMED, match.status)
        assertNull(match.winner)
        assertTrue(seen.standings.all { it.played == 0 && it.won == 0 && it.position == 1 })
        // Mientras falte el otro, el que informó puede corregirse.
        assertNull(report(ana, anaUid, betoUid).trySet(result(anaUid, shots = 41)))
        // Cerrado así, no hay campeón: no se confirmó ninguna partida.
        service(ana).close(code)
        assertTrue(service(beto).fetch(code)!!.champions.isEmpty())
    }

    @Test
    fun differingReportsDoNotCount(): Unit = runBlocking {
        start()
        assertNull(report(ana, anaUid, betoUid).trySet(result(anaUid)))
        assertNull(report(beto, betoUid, anaUid).trySet(result(betoUid)))
        val seen = service(caro).fetch(code)!!
        val match = seen.matches.single { it.includes(anaUid) && it.includes(betoUid) }
        assertEquals(MatchStatus.DISPUTED, match.status)
        assertNull(match.winner)
        assertTrue(seen.standings.all { it.played == 0 && it.won == 0 })

        // Si uno corrige su informe y coinciden, la partida vale.
        assertNull(report(beto, betoUid, anaUid).trySet(result(anaUid)))
        val fixed = service(caro).fetch(code)!!
        assertEquals(MatchStatus.CONFIRMED, fixed.matches.single { it.includes(anaUid) && it.includes(betoUid) }.status)
        assertEquals(listOf(1, 0, 0), fixed.standings.map { it.won })
    }

    // ------------------------------------------------------------ Jugar las partidas

    private fun game(app: FirebaseApp, x: String, y: String) =
        Tournament.pair(x, y).let { (a, b) -> tournament(app).child("games/$a/$b") }

    private fun marker(app: FirebaseApp, uid: String) = tournament(app).child("playing/$uid")

    /** Lo que hace TournamentService.play al crear la sala: la partida apunta a [room] y [host] figura jugándola. */
    private suspend fun hostByHand(app: FirebaseApp, host: String, rival: String, room: String = "QQQQQQ", claimed: String = host): DatabaseError? {
        val (a, b) = Tournament.pair(host, rival)
        return db(app).tryUpdate(
            mapOf(
                "tournaments/$code/games/$a/$b" to mapOf("room" to room, "host" to claimed),
                "tournaments/$code/playing/$host" to rival,
            ),
        )
    }

    @Test
    fun onlyThePlayersOfAPendingMatchPointItAtARoom(): Unit = runBlocking {
        // En inscripción todavía no hay partidas.
        assertDenied(hostByHand(ana, anaUid, betoUid))
        start()

        // Un tercero no arma la partida de otros dos, ni la organizadora la de Beto y Caro.
        assertDenied(game(caro, anaUid, betoUid).trySet(mapOf("room" to "QQQQQQ", "host" to anaUid)))
        assertDenied(hostByHand(ana, betoUid, caroUid))
        assertDenied(game(dani, anaUid, betoUid).trySet(mapOf("room" to "QQQQQQ", "host" to anaUid)))
        assertDenied(game(nadie, anaUid, betoUid).trySet(mapOf("room" to "QQQQQQ", "host" to anaUid)))
        // No hay partida contra quien no está anotado.
        assertDenied(hostByHand(ana, anaUid, daniUid))
        assertDenied(hostByHand(dani, daniUid, anaUid))
        // Quien la crea es quien figura esperando: no se la adjudica al rival.
        assertDenied(hostByHand(ana, anaUid, betoUid, claimed = betoUid))
        assertDenied(hostByHand(ana, anaUid, betoUid, claimed = caroUid))
        // La partida no apunta a una sala sin que quien la crea figure jugándola.
        assertDenied(game(ana, anaUid, betoUid).trySet(mapOf("room" to "QQQQQQ", "host" to anaUid)))
        // El par va siempre en el mismo orden: no hay dos punteros para la misma partida.
        val (a, b) = Tournament.pair(anaUid, betoUid)
        assertDenied(
            db(ana).tryUpdate(
                mapOf(
                    "tournaments/$code/games/$b/$a" to mapOf("room" to "QQQQQQ", "host" to anaUid),
                    "tournaments/$code/playing/$anaUid" to betoUid,
                ),
            ),
        )
        // Formato: la sala es un código, y nada de más ni de menos.
        assertDenied(hostByHand(ana, anaUid, betoUid, room = "qqqqqq"))
        assertDenied(hostByHand(ana, anaUid, betoUid, room = "QQQQQ"))
        assertDenied(hostByHand(ana, anaUid, betoUid, room = "QQQQQ1"))
        assertDenied(
            db(ana).tryUpdate(
                mapOf("tournaments/$code/games/$a/$b" to mapOf("host" to anaUid), "tournaments/$code/playing/$anaUid" to betoUid),
            ),
        )
        assertDenied(
            db(ana).tryUpdate(
                mapOf(
                    "tournaments/$code/games/$a/$b" to mapOf("room" to "QQQQQQ", "host" to anaUid, "extra" to true),
                    "tournaments/$code/playing/$anaUid" to betoUid,
                ),
            ),
        )
        assertEquals("null", FirebaseEmulator.ownerGet("tournaments/$code/games"))

        // Control: así sí.
        assertNull(hostByHand(ana, anaUid, betoUid))
        // Quien llega segundo no pisa la sala del primero, ni el primero la cambia.
        assertDenied(hostByHand(beto, betoUid, anaUid, room = "RRRRRR"))
        assertDenied(game(ana, anaUid, betoUid).child("room").trySet("RRRRRR"))
        assertDenied(game(beto, anaUid, betoUid).child("host").trySet(betoUid))
        assertEquals("QQQQQQ", game(caro, anaUid, betoUid).child("room").tryRead().getOrThrow().value)

        // Un tercero no la suelta; cualquiera de los dos sí, y entonces la puede crear el otro.
        assertDenied(game(caro, anaUid, betoUid).trySet(null))
        assertDenied(game(dani, anaUid, betoUid).trySet(null))
        assertNull(game(beto, anaUid, betoUid).trySet(null))
        assertNull(hostByHand(beto, betoUid, anaUid, room = "RRRRRR"))
        assertNull(game(ana, anaUid, betoUid).trySet(null))
    }

    @Test
    fun aMatchWithAReportIsNotPlayedAgain(): Unit = runBlocking {
        start()
        // Con el informe de cualquiera de los dos, la partida ya no está pendiente.
        assertNull(report(ana, anaUid, betoUid).trySet(result(anaUid)))
        assertDenied(hostByHand(ana, anaUid, betoUid))
        assertDenied(hostByHand(beto, betoUid, anaUid))
        assertNull(report(caro, caroUid, betoUid).trySet(result(caroUid)))
        assertDenied(hostByHand(beto, betoUid, caroUid))
        // Control: la que no tiene informes sí.
        assertNull(hostByHand(ana, anaUid, caroUid))
    }

    @Test
    fun eachPlayerMarksOnlyThemselvesAndOneMatchAtATime(): Unit = runBlocking {
        // En inscripción nadie figura jugando.
        assertDenied(marker(beto, betoUid).trySet(anaUid))
        start()
        // Sin una partida que apunte a una sala no hay nada que jugar.
        assertDenied(marker(beto, betoUid).trySet(anaUid))
        assertNull(hostByHand(ana, anaUid, betoUid))

        // Nadie marca (ni desmarca) a otro: ni el rival, ni la organizadora, ni quien no está.
        assertDenied(marker(ana, betoUid).trySet(anaUid))
        assertDenied(marker(caro, betoUid).trySet(anaUid))
        assertDenied(marker(dani, daniUid).trySet(anaUid))
        assertDenied(marker(nadie, betoUid).trySet(anaUid))
        assertDenied(marker(beto, anaUid).trySet(null))
        assertDenied(tournament(beto).child("playing").trySet(null))
        // Contra uno mismo, contra quien no tiene partida armada, o algo que no es un jugador.
        assertDenied(marker(beto, betoUid).trySet(betoUid))
        assertDenied(marker(beto, betoUid).trySet(caroUid))
        assertDenied(marker(beto, betoUid).trySet(true))
        assertDenied(marker(beto, betoUid).trySet(mapOf("rival" to anaUid)))
        // Control: Beto entra a la partida que armó Ana (y repetirlo no molesta).
        assertNull(marker(beto, betoUid).trySet(anaUid))
        assertNull(marker(beto, betoUid).trySet(anaUid))

        // Una a la vez: con otra partida armada contra Caro, ni Ana ni Beto pasan a jugarla.
        assertNull(hostByHand(caro, caroUid, anaUid, room = "RRRRRR"))
        assertDenied(marker(ana, anaUid).trySet(caroUid))
        assertDenied(hostByHand(beto, betoUid, caroUid, room = "SSSSSS"))
        assertDenied(hostByHand(ana, anaUid, caroUid, room = "SSSSSS"))
        // Ni soltando y marcando en la misma escritura la partida de otro par sin sala.
        assertDenied(marker(beto, betoUid).trySet(caroUid))

        // Control: Ana deja de figurar en la primera y entonces entra a la de Caro.
        assertNull(marker(ana, anaUid).trySet(null))
        assertNull(marker(ana, anaUid).trySet(caroUid))
        assertEquals(
            mapOf(anaUid to caroUid, betoUid to anaUid, caroUid to anaUid),
            service(caro).fetch(code)!!.playing,
        )
    }

    @Test
    fun aClosedTournamentOnlyLetsGoOfWhatWasBeingPlayed(): Unit = runBlocking {
        start()
        assertNull(hostByHand(ana, anaUid, betoUid))
        assertNull(marker(beto, betoUid).trySet(anaUid))
        service(ana).close(code)

        // Cerrado: no se arma otra partida ni se entra a una.
        assertDenied(hostByHand(caro, caroUid, anaUid, room = "RRRRRR"))
        assertDenied(marker(caro, caroUid).trySet(anaUid))
        // Lo que estaba en juego se suelta.
        assertNull(marker(beto, betoUid).trySet(null))
        assertNull(game(beto, anaUid, betoUid).trySet(null))
        assertNull(marker(ana, anaUid).trySet(null))
        assertDenied(hostByHand(ana, anaUid, betoUid))
    }

    @Test
    fun aTournamentIsNotBornWithMatchesBeingPlayed(): Unit = runBlocking {
        fun fresh(extra: Map<String, Any>) = mapOf(
            "owner" to daniUid, "name" to "Trampa", "createdAt" to ServerValue.TIMESTAMP, "config" to "{}", "state" to "signup",
            "slots" to mapOf("0" to daniUid),
            "players" to mapOf(daniUid to mapOf("name" to "X", "slot" to "0")),
        ) + extra
        val other = db(dani).getReference("tournaments/ZZZZZZ")
        val (a, b) = Tournament.pair(daniUid, betoUid)
        assertDenied(other.trySet(fresh(mapOf("games" to mapOf(a to mapOf(b to mapOf("room" to "QQQQQQ", "host" to daniUid)))))))
        assertDenied(other.trySet(fresh(mapOf("playing" to mapOf(daniUid to betoUid)))))
        assertNull(other.trySet(fresh(emptyMap())))
    }
}
