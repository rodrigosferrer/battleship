package com.battleship.online

import android.app.Activity
import android.content.Context
import com.battleship.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase

/**
 * La app de Firebase que usa el modo en línea. [emulatorHost] no es null cuando usa el Firebase Local
 * Emulator Suite (solo debug). [webClientId] es el ID de cliente web de OAuth que pide el inicio de
 * sesión con Google.
 */
data class FirebaseSetup(val app: FirebaseApp, val emulatorHost: String?, val webClientId: String?) {
    val auth: FirebaseAuth get() = FirebaseAuth.getInstance(app)
    val backend: OnlineBackend get() = firebaseBackend(OnlineFirebase.database(app), auth)
}

/** Una por proceso, igual que la partida en línea: sobrevive a que Android recree la actividad. */
private object GoogleAccounts {
    private var account: GoogleAccount? = null
    fun get(setup: FirebaseSetup): GoogleAccount = account ?: GoogleAccount(setup).also { account = it }
}

/** El modo en línea para las pantallas de [activity], que es quien muestra el selector de cuentas. */
fun onlineSetup(activity: Activity): OnlineSetup {
    val setup = OnlineFirebase.setup(activity) ?: return OnlineSetup.NotConfigured
    val google = GoogleAccounts.get(setup)
    val account = object : OnlineAccount {
        override val account = google.account
        override suspend fun signIn() = google.signIn(activity)
        override suspend fun signOut() = google.signOut(activity)
    }
    return OnlineSetup.Ready(setup.backend, account, setup.emulatorHost)
}

object OnlineFirebase {
    /** Proyecto de demostración del emulador: el prefijo `demo-` no necesita un proyecto real. */
    const val EMULATOR_PROJECT = "demo-battleship"
    const val EMULATOR_DATABASE_URL = "https://$EMULATOR_PROJECT-default-rtdb.firebaseio.com"
    const val AUTH_PORT = 9099
    const val DATABASE_PORT = 9000
    private const val EMULATOR_APP = "battleship-emulator"

    @Volatile private var cached: FirebaseSetup? = null

    /**
     * La instancia de Database de cada app, creada una sola vez. Después de `useEmulator`,
     * `FirebaseDatabase.getInstance(app)` puede devolver una instancia nueva que apunta al servidor
     * real (el SDK guarda sus instancias con una clave que `useEmulator` modifica), así que todo el
     * código pasa por acá.
     */
    private val databases = mutableMapOf<String, FirebaseDatabase>()

    fun database(app: FirebaseApp): FirebaseDatabase = synchronized(databases) {
        databases.getOrPut(app.name) { FirebaseDatabase.getInstance(app) }
    }

    /**
     * Con `battleship.firebaseEmulator` (solo debug) usa el emulador local, aunque exista
     * google-services.json. Si no, usa la app de Firebase que se inicia sola con los recursos de
     * google-services.json; sin ellos, null.
     */
    fun setup(context: Context): FirebaseSetup? = cached ?: synchronized(this) {
        cached ?: resolve(context.applicationContext)?.also { cached = it }
    }

    private fun resolve(context: Context): FirebaseSetup? {
        val host = BuildConfig.FIREBASE_EMULATOR_HOST.trim().ifEmpty { null }
        if (host != null) return FirebaseSetup(emulatorApp(context, EMULATOR_APP, host), host, null)
        val app = FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?: FirebaseApp.initializeApp(context)
            ?: return null
        if (app.options.databaseUrl.isNullOrBlank()) return null
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        val webClientId = if (id == 0) null else context.getString(id).ifBlank { null }
        return FirebaseSetup(app, null, webClientId)
    }

    /**
     * Una app de Firebase con nombre propio apuntada al emulador en [host]. Cada nombre tiene su
     * Auth y su Database: las pruebas usan varias para simular varios dispositivos.
     */
    fun emulatorApp(context: Context, name: String, host: String): FirebaseApp {
        synchronized(databases) {
            FirebaseApp.getApps(context).firstOrNull { it.name == name }?.let { return it }
            val options = FirebaseOptions.Builder()
                .setProjectId(EMULATOR_PROJECT)
                .setApplicationId("1:000000000000:android:0000000000000000")
                .setApiKey("emulator-api-key")
                .setDatabaseUrl(EMULATOR_DATABASE_URL)
                .build()
            val app = FirebaseApp.initializeApp(context, options, name)
            // useEmulator tiene que ir antes de cualquier otro uso de cada instancia.
            FirebaseAuth.getInstance(app).useEmulator(host, AUTH_PORT)
            databases[name] = FirebaseDatabase.getInstance(app).apply { useEmulator(host, DATABASE_PORT) }
            return app
        }
    }
}
