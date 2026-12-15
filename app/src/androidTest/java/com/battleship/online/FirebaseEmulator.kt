package com.battleship.online

import androidx.test.platform.app.InstrumentationRegistry
import com.battleship.nearby.EndpointInfo
import com.battleship.nearby.Transport
import com.battleship.nearby.TransportEvent
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Acceso al Firebase Local Emulator Suite desde las pruebas instrumentadas. Cada «dispositivo» es
 * una app de Firebase con nombre propio (su Auth y su Database). El host del emulador se pasa con
 * `-Pandroid.testInstrumentationRunnerArguments.firebaseEmulatorHost=…`; por defecto 127.0.0.1
 * con `adb reverse` de los puertos 9099 y 9000 (lo hace scripts/online-tests.sh). No sirve
 * 10.0.2.2: el emulador de Database anuncia 127.0.0.1 y el SDK usa ese host al reconectar.
 */
object FirebaseEmulator {
    val host: String = InstrumentationRegistry.getArguments().getString("firebaseEmulatorHost") ?: "127.0.0.1"
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    fun app(name: String): FirebaseApp = OnlineFirebase.emulatorApp(context, name, host)
    fun auth(app: FirebaseApp): FirebaseAuth = FirebaseAuth.getInstance(app)
    fun database(app: FirebaseApp): FirebaseDatabase = OnlineFirebase.database(app)

    /** Inicia sesión «con Google» con la credencial falsa que acepta el emulador de Auth. */
    suspend fun signIn(app: FirebaseApp, sub: String, name: String): String {
        val auth = auth(app)
        auth.signOut()
        val credential = OnlineAccount.fakeGoogleCredential(sub, name, "$sub@example.com")
        return auth.signInWithCredential(credential).await().user!!.uid
    }

    // ---------------------------------------------------------------- REST como administrador

    private fun url(path: String) =
        URL("http://$host:${OnlineFirebase.DATABASE_PORT}/$path.json?ns=${OnlineFirebase.EMULATOR_PROJECT}-default-rtdb")

    /** El emulador acepta «owner» como administrador: ignora las reglas. */
    private fun owner(method: String, path: String, body: String? = null): String {
        val connection = url(path).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.setRequestProperty("Authorization", "Bearer owner")
        if (body != null) {
            connection.doOutput = true
            connection.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = connection.responseCode
        val text = (if (code < 400) connection.inputStream else connection.errorStream).bufferedReader().readText()
        check(code < 400) { "$method $path → $code $text" }
        return text
    }

    fun clear() {
        owner("PUT", "", "{}")
    }

    fun ownerGet(path: String): String = owner("GET", path)
    fun ownerPut(path: String, json: String) = owner("PUT", path, json)

    /** Espera a que el administrador vea [path] vacío (por ejemplo, una sala borrada). */
    suspend fun awaitGone(path: String, timeoutMs: Long = 10_000) {
        withTimeout(timeoutMs) {
            while (ownerGet(path) != "null") kotlinx.coroutines.delay(100)
        }
    }
}

fun RoomService(database: FirebaseDatabase, auth: FirebaseAuth) = RoomService(firebaseBackend(database, auth))
fun RoomService(database: FirebaseDatabase, auth: FirebaseAuth, newCode: () -> String) = RoomService(firebaseBackend(database, auth), newCode)
fun TournamentService(database: FirebaseDatabase, auth: FirebaseAuth) = TournamentService(firebaseBackend(database, auth))
fun TournamentService(database: FirebaseDatabase, auth: FirebaseAuth, newCode: () -> String) =
    TournamentService(firebaseBackend(database, auth), newCode)

fun RoomTransport(database: FirebaseDatabase, room: Room, resumedInfo: EndpointInfo? = null, downForMs: Long? = null) =
    RoomTransport(firebaseBackend(database, FirebaseAuth.getInstance(database.app)), room, resumedInfo = resumedInfo, downForMs = downForMs)

/** Escritura en varios lugares; devuelve el error del servidor o null. */
suspend fun FirebaseDatabase.tryUpdate(values: Map<String, Any?>): DatabaseError? = withTimeout(10_000) {
    suspendCancellableCoroutine { cont -> reference.updateChildren(values) { error, _ -> cont.resume(error) } }
}

suspend fun DatabaseReference.trySet(value: Any?): DatabaseError? = withTimeout(10_000) {
    suspendCancellableCoroutine { cont -> setValue(value) { error, _ -> cont.resume(error) } }
}

/** Lectura desde el servidor: el valor o el error. */
suspend fun DatabaseReference.tryRead(): Result<DataSnapshot> = withTimeout(10_000) {
    suspendCancellableCoroutine { cont ->
        addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) = cont.resume(Result.success(snapshot))
            override fun onCancelled(error: DatabaseError) = cont.resume(Result.failure(error.toException()))
        })
    }
}

/** Anota los eventos de un transporte para esperarlos en orden. */
class Probe(transport: Transport) {
    val events = Channel<TransportEvent>(Channel.UNLIMITED)

    init {
        transport.setListener { events.trySend(it) }
    }

    suspend inline fun <reified T : TransportEvent> await(timeoutMs: Long = 15_000): T = withTimeout(timeoutMs) {
        var event: TransportEvent
        do event = events.receive() while (event !is T)
        event
    }
}
