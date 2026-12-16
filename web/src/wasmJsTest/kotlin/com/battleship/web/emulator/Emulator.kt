@file:OptIn(ExperimentalWasmJsInterop::class, ExperimentalUuidApi::class)

package com.battleship.web.emulator

import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.SalvoReport
import com.battleship.engine.Special
import com.battleship.engine.SpecialShot
import com.battleship.nearby.Link
import com.battleship.nearby.NearbySession
import com.battleship.nearby.Stage
import com.battleship.online.DataNode
import com.battleship.online.DatabaseFailure
import com.battleship.online.JoinResult
import com.battleship.online.OnlineBackend
import com.battleship.online.OnlineDatabase
import com.battleship.online.Room
import com.battleship.online.RoomService
import com.battleship.online.RoomTransport
import com.battleship.online.onlineSession
import com.battleship.web.AuthResult
import com.battleship.web.AuthSdk
import com.battleship.web.BrowserFirebase
import com.battleship.web.firebaseEmulatorHost
import kotlin.js.Promise
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.await
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/** Una prueba en tiempo real, con un alcance para las sesiones que se corta al terminar. */
fun emulatorTest(body: suspend CoroutineScope.() -> Unit): TestResult = runTest(timeout = 4.minutes) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    try {
        withContext(Dispatchers.Main) { scope.body() }
    } finally {
        scope.cancel()
    }
}

/**
 * Un «navegador»: una app de Firebase propia en la misma página, con sesión iniciada. Con el mismo
 * [sub], dos son la misma cuenta de Google en dos dispositivos.
 */
class Browser private constructor(val firebase: BrowserFirebase, val sub: String) {
    val backend: OnlineBackend get() = firebase.backend
    val rooms = RoomService(firebase.backend)

    companion object {
        suspend fun open(name: String, sub: String = "$name-${Uuid.random()}"): Browser {
            val firebase = BrowserFirebase(BrowserFirebase.emulatorConfig, firebaseEmulatorHost, "$name-${Uuid.random()}")
            val credential = AuthSdk.GoogleAuthProvider.credential(
                """{"sub":"$sub","name":"$name","email":"$sub@example.com","email_verified":true}""",
            )
            AuthSdk.signInWithCredential(firebase.auth, credential).await<AuthResult>()
            firebase.account.account.first { it != null }
            return Browser(firebase, sub)
        }
    }
}

/** Dos navegadores en la misma sala: [host] la creó y [guest] entró con el código. */
class Match(val hostRoom: Room, val guestRoom: Room, val host: NearbySession, val guest: NearbySession) {
    val both = listOf(host, guest)
}

suspend fun CoroutineScope.startMatch(
    ana: Browser,
    beto: Browser,
    config: GameConfig,
    hostScope: CoroutineScope = this,
    guestBackend: OnlineBackend = beto.backend,
): Match {
    val hostRoom = ana.rooms.create(config)
    val guestRoom = (beto.rooms.join(hostRoom.code) as JoinResult.Joined).room
    val host = onlineSession(RoomTransport(ana.backend, hostRoom), hostRoom, hostScope, "Ana").first
    val guest = onlineSession(RoomTransport(guestBackend, guestRoom), guestRoom, this, "Beto").first
    guest.await { it == Stage.Rules }
    assertEquals(config, guest.state.value.config)
    guest.startPlacing()
    return Match(hostRoom, guestRoom, host, guest).also { it.placeFleets() }
}

suspend fun Match.placeFleets() {
    for (session in both) {
        session.await { it is Stage.Placing }
        session.ready(checkNotNull(FleetLayout.random(checkNotNull(session.state.value.config)).toFleet().getOrNull()))
    }
    both.forEach { session -> session.await { it is Stage.Battle } }
}

suspend fun NearbySession.await(timeoutMs: Long = 30_000, what: (Stage) -> Boolean): Stage =
    checkNotNull(withTimeoutOrNull(timeoutMs) { state.first { what(it.stage) }.stage }) { "no llegó en $timeoutMs ms: ${state.value}" }

suspend fun NearbySession.awaitLink(link: Link, timeoutMs: Long = 60_000) {
    withTimeout(timeoutMs) { state.first { it.link == link } }
}

val NearbySession.history: List<SalvoReport>
    get() = when (val stage = state.value.stage) {
        is Stage.Battle -> stage.state.history
        is Stage.Over -> stage.state.history
        else -> error("sin partida: $stage")
    }

/** Los dos ya vieron [turns] turnos, o el final. */
suspend fun awaitTurns(sessions: List<NearbySession>, turns: Int) = sessions.forEach { session ->
    session.await { it is Stage.Over || (it is Stage.Battle && it.pending == null && it.state.history.size >= turns) }
}

/** Quien tiene el turno usa un tiro especial, si le queda alguno, o dispara a celdas libres. */
fun fireOnce(sessions: List<NearbySession>, random: Random = Random): NearbySession {
    val shooter = sessions.first { session ->
        val battle = session.state.value.stage as? Stage.Battle
        battle != null && battle.pending == null && battle.state.currentPlayer == session.state.value.me
    }
    val me = checkNotNull(shooter.state.value.me)
    val state = (shooter.state.value.stage as Stage.Battle).state
    val special: Special? = state.specialsLeft(me).firstOrNull()
    if (special != null) {
        shooter.fireSpecial(SpecialShot(special, state.config.boardSize.coordinates.random(random)))
    } else {
        val open = state.config.boardSize.coordinates - state.shotsReceived(me.opponent).map { it.target }.toSet()
        shooter.fire(open.shuffled(random).take(state.shotsAllowed))
    }
    return shooter
}

suspend fun playTurns(sessions: List<NearbySession>, turns: Int) = repeat(turns) {
    val before = sessions.first().history.size
    fireOnce(sessions)
    awaitTurns(sessions, before + 1)
}

suspend fun playToTheEnd(sessions: List<NearbySession>) {
    while (sessions.any { it.state.value.stage is Stage.Battle }) playTurns(sessions, 1)
}

/** Los dos lados tienen los mismos turnos con los mismos resultados, y nadie repitió una celda. */
fun assertSameShots(sessions: List<NearbySession>) {
    val (one, other) = sessions.map { it.history }
    assertEquals(one, other)
    val shots = one.flatMap { turn -> turn.shots.map { turn.shooter to it.target } }
    assertEquals(shots.size, shots.toSet().size, "tiros repetidos")
}

/** El error del servidor, o null si aceptó. */
suspend fun OnlineDatabase.write(values: Map<String, Any?>): DatabaseFailure? {
    val answer = CompletableDeferred<DatabaseFailure?>()
    update(values) { answer.complete(it) }
    return withTimeout(10_000) { answer.await() }
}

suspend fun OnlineDatabase.read(path: String): DataNode {
    val answer = CompletableDeferred<DataNode>()
    return watch(path) { answer.complete(it) }.use { withTimeout(10_000) { answer.await() } }
}

/** Espera a que la base no tenga nada en [path], leída como administrador. */
suspend fun awaitGone(path: String) = withTimeout(15_000) { while (ownerRead(path) != "null") delay(100) }

/** Espera a que la base tenga algo en [path], leída como administrador. */
suspend fun awaitThere(path: String) = withTimeout(15_000) { while (ownerRead(path) == "null") delay(100) }

private suspend fun ownerRead(path: String): String =
    ownerGet("http://$firebaseEmulatorHost:9000/$path.json?ns=demo-battleship-default-rtdb").await<JsString>().toString()

private fun ownerGet(url: String): Promise<JsString> =
    js("fetch(url, { headers: { Authorization: 'Bearer owner' } }).then(function (answer) { return answer.text(); })")
