package com.battleship.online

import com.battleship.engine.GameConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlin.coroutines.resume
import kotlin.random.Random
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json

sealed interface TournamentJoin {
    /** Quedó anotado (o ya lo estaba) en el torneo [code]. */
    data class Joined(val code: String) : TournamentJoin

    /** No hay torneo con ese código. */
    data object NotFound : TournamentJoin

    /** El torneo ya empezó (o ya se cerró): no se anota nadie más. */
    data object Started : TournamentJoin

    /** Ya tiene [Tournament.MAX_PLAYERS] anotados. */
    data object Full : TournamentJoin
}

sealed interface PlayResult {
    /** Ya está en la sala de la partida: esperando al rival (si la creó) o entrando a la del rival. */
    data class Ready(val room: Room) : PlayResult

    /** Está en otra partida del torneo: se juega una a la vez. */
    data object Busy : PlayResult

    /** La partida ya no está pendiente, o el torneo no está en juego. */
    data object NotPending : PlayResult
}

/**
 * Torneos sobre Realtime Database (plan gratuito, sin Cloud Functions). Un torneo es una liga de
 * todos contra todos de 3 a 8 jugadores. Vive en `tournaments/{código}`, un espacio aparte del de
 * las salas (`rooms` y `codes`):
 *
 * - `owner` (el organizador), `name`, `createdAt`, `config` (las reglas, en JSON, fijas para todo
 *   el torneo) y `state`: `signup` (inscripción), `playing` (en juego) o `closed` (cerrado).
 * - `slots/{0..7}`: el uid que ocupa cada uno de los 8 lugares. Es lo que pone el tope de 8 sin
 *   código de servidor: no hay un noveno lugar donde escribir.
 * - `players/{uid}`: `name` y `slot`, siempre a la par de `slots` (se escriben y borran juntos).
 * - `presence/{uid}`: true mientras ese anotado tiene el torneo abierto.
 * - `reports/{uid}/{rival}`: el informe de `uid` sobre su partida contra `rival`: `winner` (uid),
 *   `shots` y `hits` (los propios). Las partidas no se guardan: son todas las parejas de anotados.
 *   Una partida vale cuando los dos informes dicen el mismo ganador ([TournamentMatch]).
 * - `games/{a}/{b}` (los uid de la pareja, el menor primero): `room` y `host`, la sala del modo en
 *   línea donde se juega esa partida y quién la creó. Existe mientras uno espera o los dos juegan;
 *   se crea una sola vez (si los dos tocan «Jugar» a la vez, gana el primero) y la borra cualquiera
 *   de los dos. La partida en sí va por `rooms/{código}`, igual que cualquier sala.
 * - `playing/{uid}`: el rival de la partida del torneo en la que está `uid`. Sin borrarlo no puede
 *   crear ni entrar a otra: una partida del torneo a la vez por jugador.
 *
 * `userTournaments/{uid}/{código}` es el índice de «mis torneos» de cada cuenta.
 *
 * El torneo lo leen solo sus anotados; `state` y `slots` los lee cualquiera con sesión, para que
 * quien tiene el código sepa si existe, si ya empezó o si está completo. Las reglas
 * (database.rules.json) hacen cumplir todo lo demás en el servidor.
 */
class TournamentService(
    private val database: FirebaseDatabase,
    private val auth: FirebaseAuth,
    private val newCode: () -> String = { RoomCode.random(Random.Default) },
    private val timeoutMs: Long = 15_000,
) {
    private val root: DatabaseReference get() = database.reference
    private val json = Json { ignoreUnknownKeys = true }

    private fun uid(): String = auth.currentUser?.uid ?: throw OnlineException("Sin sesión")

    /** El uid de la sesión actual, o null sin sesión. */
    val myUid: String? get() = auth.currentUser?.uid

    private fun ref(code: String): DatabaseReference = root.child(TOURNAMENTS).child(code)

    /**
     * Crea un torneo con el organizador ya anotado y devuelve su código, único entre los torneos
     * guardados (activos o cerrados; las salas tienen sus propios códigos).
     */
    suspend fun create(name: String, config: GameConfig, playerName: String, attempts: Int = 8): String {
        val uid = uid()
        repeat(attempts) {
            val code = newCode()
            val tournament = mapOf(
                "owner" to uid,
                "name" to name.trim().take(Tournament.MAX_NAME_LENGTH),
                "createdAt" to ServerValue.TIMESTAMP,
                "config" to json.encodeToString(GameConfig.serializer(), config),
                "state" to TournamentState.SIGNUP.wire,
                "slots" to mapOf("0" to uid),
                "players" to mapOf(uid to player(playerName, 0)),
            )
            val error = update(mapOf("$TOURNAMENTS/$code" to tournament, "$INDEX/$uid/$code" to true))
            when {
                error == null -> return code
                // Ya hay un torneo con ese código: se prueba otro.
                error.code == DatabaseError.PERMISSION_DENIED -> Unit
                else -> throw OnlineException("No se pudo crear el torneo: ${error.message}", error)
            }
        }
        throw OnlineException("No se encontró un código libre")
    }

    /** Se anota en el torneo [input] (lo que escribió la persona) con [playerName]. */
    suspend fun join(input: String, playerName: String, attempts: Int = 10): TournamentJoin {
        val uid = uid()
        val code = RoomCode.normalize(input) ?: return TournamentJoin.NotFound
        repeat(attempts) {
            val state = TournamentState.fromWire(read(ref(code).child("state"))?.getValue(String::class.java))
                ?: return TournamentJoin.NotFound
            val slots = readSlots(code)
            if (uid in slots.values) {
                // Ya estaba anotado (por ejemplo, desde otro dispositivo): se asegura el índice.
                update(mapOf("$INDEX/$uid/$code" to true))
                return TournamentJoin.Joined(code)
            }
            if (state != TournamentState.SIGNUP) return TournamentJoin.Started
            val free = (0 until Tournament.MAX_PLAYERS).firstOrNull { it !in slots } ?: return TournamentJoin.Full
            val error = update(
                mapOf(
                    "$TOURNAMENTS/$code/slots/$free" to uid,
                    "$TOURNAMENTS/$code/players/$uid" to player(playerName, free),
                    "$INDEX/$uid/$code" to true,
                ),
            )
            when {
                error == null -> return TournamentJoin.Joined(code)
                // Otro ocupó ese lugar, o el torneo empezó o se borró mientras tanto: se mira de nuevo.
                error.code == DatabaseError.PERMISSION_DENIED -> Unit
                else -> throw OnlineException("No se pudo entrar al torneo: ${error.message}", error)
            }
        }
        throw OnlineException("No se pudo entrar al torneo")
    }

    /** Sale del torneo; solo durante la inscripción y no el organizador (que lo puede borrar). */
    suspend fun leave(code: String) {
        val uid = uid()
        remove(code, uid, extra = mapOf("$INDEX/$uid/$code" to null))
    }

    /** El organizador saca a [player] durante la inscripción. */
    suspend fun kick(code: String, player: String) = remove(code, player)

    private suspend fun remove(code: String, player: String, extra: Map<String, Any?> = emptyMap()) {
        val slot = readSlots(code).entries.firstOrNull { it.value == player }?.key
        val values = buildMap {
            if (slot != null) {
                put("$TOURNAMENTS/$code/slots/$slot", null)
                put("$TOURNAMENTS/$code/players/$player", null)
                put("$TOURNAMENTS/$code/presence/$player", null)
            }
            putAll(extra)
        }
        if (values.isEmpty()) return
        update(values)?.let { throw OnlineException("No se pudo sacar al jugador: ${it.message}", it) }
    }

    /**
     * El organizador cierra la inscripción y empieza el torneo: desde acá las partidas quedan
     * definidas (una por pareja). Devuelve false si hay menos de [Tournament.MIN_PLAYERS] anotados.
     */
    suspend fun start(code: String): Boolean {
        if (readSlots(code).size < Tournament.MIN_PLAYERS) return false
        val error = update(mapOf("$TOURNAMENTS/$code/state" to TournamentState.PLAYING.wire)) ?: return true
        if (error.code != DatabaseError.PERMISSION_DENIED) throw OnlineException("No se pudo empezar: ${error.message}", error)
        // Alguien salió justo antes y quedaron menos de tres; si no, el rechazo es otro.
        if (readSlots(code).size < Tournament.MIN_PLAYERS) return false
        throw OnlineException("No se pudo empezar: ${error.message}", error)
    }

    /** El organizador cierra el torneo: las partidas sin jugar ya no cuentan y la tabla queda final. */
    suspend fun close(code: String) {
        update(mapOf("$TOURNAMENTS/$code/state" to TournamentState.CLOSED.wire))
            ?.let { throw OnlineException("No se pudo cerrar el torneo: ${it.message}", it) }
    }

    /** El organizador borra el torneo (en cualquier estado). */
    suspend fun delete(code: String) {
        val uid = uid()
        update(mapOf("$TOURNAMENTS/$code" to null, "$INDEX/$uid/$code" to null))
            ?.let { throw OnlineException("No se pudo borrar el torneo: ${it.message}", it) }
    }

    /** El torneo [code], o null si no existe o este usuario no está anotado. */
    suspend fun fetch(code: String): Tournament? {
        val snapshot = try {
            read(ref(code))
        } catch (e: OnlineException) {
            if (e.error?.code == DatabaseError.PERMISSION_DENIED) return null else throw e
        }
        return snapshot?.let { parse(code, it) }
    }

    /**
     * Mis torneos (los que creé y en los que estoy anotado), el más nuevo primero. Los que ya no
     * existen o de los que me sacaron se quitan del índice.
     */
    suspend fun mine(): List<Tournament> {
        val uid = uid()
        val codes = read(root.child(INDEX).child(uid))?.children?.mapNotNull { it.key }.orEmpty()
        val found = coroutineScope { codes.map { code -> async { code to fetch(code) } }.awaitAll() }
        val gone = found.filter { it.second == null }.associate { "$INDEX/$uid/${it.first}" to null }
        if (gone.isNotEmpty()) update(gone)
        return found.mapNotNull { it.second }.sortedByDescending { it.createdAt }
    }

    /**
     * El torneo [code] al día. Emite null cuando deja de existir o este usuario ya no lo puede leer
     * (lo borraron o lo sacaron), y ahí termina.
     */
    fun watch(code: String): Flow<Tournament?> = callbackFlow {
        val ref = ref(code)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val tournament = if (snapshot.exists()) parse(code, snapshot) else null
                trySend(tournament)
                if (tournament == null) close()
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(null)
                close()
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /**
     * Anuncia a este usuario como conectado en el torneo mientras no se cierre lo devuelto. El
     * servidor borra el anuncio si se pierde la conexión, y se repite al reconectar.
     */
    fun present(code: String): AutoCloseable {
        val presence = ref(code).child("presence").child(uid())
        val info = database.getReference(".info/connected")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (snapshot.getValue(Boolean::class.java) == true) {
                    presence.onDisconnect().removeValue()
                    presence.setValue(true)
                }
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        info.addValueEventListener(listener)
        return AutoCloseable {
            info.removeEventListener(listener)
            presence.onDisconnect().cancel()
            presence.removeValue()
        }
    }

    // ------------------------------------------------------------------ Partidas

    /**
     * «Jugar» la partida contra [rival]: si nadie la espera, crea una sala con las reglas del torneo
     * y la partida queda apuntando a ella; si el rival ya espera, entra a su sala. Si los dos lo
     * hacen a la vez, el servidor acepta una sola sala y el otro borra la suya y entra a esa.
     */
    suspend fun play(code: String, rival: String, rooms: RoomService, attempts: Int = 4): PlayResult {
        val me = uid()
        val (a, b) = Tournament.pair(me, rival)
        val game = "$TOURNAMENTS/$code/games/$a/$b"
        val marker = "$TOURNAMENTS/$code/playing/$me"
        repeat(attempts) {
            val tournament = fetch(code) ?: return PlayResult.NotPending
            val match = tournament.match(me, rival) ?: return PlayResult.NotPending
            if (tournament.state != TournamentState.PLAYING || match.status != MatchStatus.PENDING) return PlayResult.NotPending
            if (tournament.playing[me].let { it != null && it != rival }) return PlayResult.Busy
            val current = match.game
            if (current == null) {
                val room = rooms.create(tournament.config)
                val error = update(mapOf(game to mapOf("room" to room.code, "host" to me), marker to rival))
                if (error == null) return PlayResult.Ready(room)
                rooms.delete(room.code)
                // El rival llegó primero (o algo cambió mientras tanto): se mira de nuevo.
                if (error.code != DatabaseError.PERMISSION_DENIED) throw OnlineException("No se pudo crear la partida: ${error.message}", error)
            } else {
                val room = if (current.host == me) rooms.fetch(current.room) else (rooms.join(current.room) as? JoinResult.Joined)?.room
                if (room != null) {
                    val error = update(mapOf(marker to rival))
                    if (error == null) return PlayResult.Ready(room)
                    if (error.code != DatabaseError.PERMISSION_DENIED) throw OnlineException("No se pudo entrar a la partida: ${error.message}", error)
                } else {
                    // La sala ya no existe (quien esperaba se fue sin avisar): la partida vuelve a pendiente.
                    release(code, rival, current.room)
                }
            }
        }
        throw OnlineException("No se pudo entrar a la partida")
    }

    /**
     * Deja la partida contra [rival]: ya no figura jugándola y, si la partida apunta a la sala
     * [room], deja de apuntar (queda pendiente, o jugada si ya están los informes). Si apunta a
     * otra sala (el rival ya creó una nueva), esa no se toca.
     */
    suspend fun release(code: String, rival: String, room: String) {
        val me = uid()
        val (a, b) = Tournament.pair(me, rival)
        val game = ref(code).child("games").child(a).child(b)
        val current = try {
            read(game)?.child("room")?.getValue(String::class.java)
        } catch (e: OnlineException) {
            // El torneo se borró o ya no lo puede leer: no queda nada que soltar.
            if (e.error?.code == DatabaseError.PERMISSION_DENIED) return else throw e
        }
        val marker = read(ref(code).child("playing").child(me))?.getValue(String::class.java)
        val values = buildMap<String, Any?> {
            if (current == room) put("$TOURNAMENTS/$code/games/$a/$b", null)
            if (marker == rival) put("$TOURNAMENTS/$code/playing/$me", null)
        }
        if (values.isEmpty()) return
        val error = update(values)
        if (error != null && error.code != DatabaseError.PERMISSION_DENIED) {
            throw OnlineException("No se pudo dejar la partida: ${error.message}", error)
        }
    }

    /**
     * Lo que quedó de partidas a las que este dispositivo ya no puede volver ([keep]: el rival de la
     * partida que sí sigue, si hay): deja de figurar jugando y las salas que creó y nadie espera
     * dejan de estar apuntadas. Se llama al abrir el torneo.
     */
    suspend fun tidy(tournament: Tournament, keep: String? = null, rooms: RoomService? = null) {
        val me = uid()
        val abandoned = mutableListOf<String>()
        val values = buildMap<String, Any?> {
            tournament.playing[me]?.let { if (it != keep) put("$TOURNAMENTS/${tournament.code}/playing/$me", null) }
            for ((pair, game) in tournament.games) {
                val rival = if (pair.first == me) pair.second else pair.first
                if (game.host != me || rival == keep) continue
                put("$TOURNAMENTS/${tournament.code}/games/${pair.first}/${pair.second}", null)
                abandoned += game.room
            }
        }
        if (values.isNotEmpty()) update(values)
        if (rooms != null) for (room in abandoned) rooms.delete(room)
    }

    /**
     * Escribe mi informe de la partida contra [rival]. Devuelve false si el servidor no lo acepta:
     * el torneo se cerró (ese resultado ya no suma), se borró, o ya hay un informe que coincide con
     * el del rival.
     */
    suspend fun report(code: String, rival: String, report: MatchReport): Boolean {
        val me = uid()
        val shots = report.shots.coerceIn(0, Tournament.MAX_SHOTS)
        val value = mapOf("winner" to report.winner, "shots" to shots, "hits" to report.hits.coerceIn(0, shots))
        val error = update(mapOf("$TOURNAMENTS/$code/reports/$me/$rival" to value)) ?: return true
        if (error.code == DatabaseError.PERMISSION_DENIED) return false
        throw OnlineException("No se pudo anotar el resultado: ${error.message}", error)
    }

    // ------------------------------------------------------------------ Lectura

    private fun player(name: String, slot: Int) =
        mapOf("name" to name.trim().take(MAX_PLAYER_NAME).ifEmpty { "?" }, "slot" to slot.toString())

    /** Lugar → uid. Lo puede leer cualquiera con sesión. */
    private suspend fun readSlots(code: String): Map<Int, String> =
        read(ref(code).child("slots"))?.children?.mapNotNull { child ->
            val slot = child.key?.toIntOrNull() ?: return@mapNotNull null
            child.getValue(String::class.java)?.let { slot to it }
        }.orEmpty().toMap()

    private fun parse(code: String, snapshot: DataSnapshot): Tournament? {
        val owner = snapshot.child("owner").getValue(String::class.java) ?: return null
        val state = TournamentState.fromWire(snapshot.child("state").getValue(String::class.java)) ?: return null
        val config = snapshot.child("config").getValue(String::class.java)
            ?.let { runCatching { json.decodeFromString(GameConfig.serializer(), it) }.getOrNull() }
            ?: return null
        val players = snapshot.child("players").children.mapNotNull { child ->
            val uid = child.key ?: return@mapNotNull null
            val slot = child.child("slot").getValue(String::class.java)?.toIntOrNull() ?: return@mapNotNull null
            TournamentPlayer(uid, child.child("name").getValue(String::class.java).orEmpty(), slot)
        }.sortedBy { it.slot }
        val reports = snapshot.child("reports").children.mapNotNull { mine ->
            val uid = mine.key ?: return@mapNotNull null
            uid to mine.children.mapNotNull { report ->
                val rival = report.key ?: return@mapNotNull null
                val winner = report.child("winner").getValue(String::class.java) ?: return@mapNotNull null
                val shots = report.child("shots").getValue(Int::class.java) ?: return@mapNotNull null
                val hits = report.child("hits").getValue(Int::class.java) ?: return@mapNotNull null
                rival to MatchReport(winner, shots, hits)
            }.toMap()
        }.toMap()
        return Tournament(
            code = code,
            name = snapshot.child("name").getValue(String::class.java).orEmpty(),
            ownerUid = owner,
            state = state,
            config = config,
            createdAt = snapshot.child("createdAt").getValue(Long::class.java) ?: 0L,
            players = players,
            reports = reports,
            online = snapshot.child("presence").children.mapNotNull { it.key }.toSet(),
            games = buildMap {
                for (first in snapshot.child("games").children) for (second in first.children) {
                    val room = second.child("room").getValue(String::class.java) ?: continue
                    val host = second.child("host").getValue(String::class.java) ?: continue
                    put((first.key ?: continue) to (second.key ?: continue), TournamentGame(room, host))
                }
            },
            playing = snapshot.child("playing").children.mapNotNull { child ->
                child.getValue(String::class.java)?.let { (child.key ?: return@mapNotNull null) to it }
            }.toMap(),
        )
    }

    /** Escritura en varios lugares a la vez; devuelve el error del servidor o null. */
    private suspend fun update(values: Map<String, Any?>): DatabaseError? = withTimeout(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            root.updateChildren(values) { error, _ -> if (cont.isActive) cont.resume(error) }
        }
    }

    /** Lectura única desde el servidor, con el error de permisos como [DatabaseError]. */
    private suspend fun read(ref: DatabaseReference): DataSnapshot? {
        val result = withTimeout(timeoutMs) {
            suspendCancellableCoroutine<Result<DataSnapshot>> { cont ->
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        if (cont.isActive) cont.resume(Result.success(snapshot))
                    }

                    override fun onCancelled(error: DatabaseError) {
                        if (cont.isActive) cont.resume(Result.failure(OnlineException(error.message, error)))
                    }
                }
                ref.addListenerForSingleValueEvent(listener)
                cont.invokeOnCancellation { ref.removeEventListener(listener) }
            }
        }
        return result.getOrThrow().takeIf { it.exists() }
    }

    companion object {
        const val TOURNAMENTS = "tournaments"
        const val INDEX = "userTournaments"
        private const val MAX_PLAYER_NAME = 64
    }
}
