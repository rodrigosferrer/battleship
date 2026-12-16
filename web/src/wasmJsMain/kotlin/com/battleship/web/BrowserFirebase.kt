@file:OptIn(ExperimentalWasmJsInterop::class)

package com.battleship.web

import com.battleship.online.GameClock
import com.battleship.online.OnlineBackend
import com.battleship.online.OnlineSetup

/**
 * Una app de Firebase en el navegador, con su cuenta y su base. Las pruebas abren varias, con otro
 * [name], para simular varios dispositivos. Con [emulatorHost] usa el emulador local.
 */
class BrowserFirebase(config: FirebaseConfig, emulatorHost: String?, name: String = "[DEFAULT]") {
    private val app = AppSdk.initializeApp(config.run { options(apiKey, authDomain, databaseURL, projectId, appId) }, name)
    val auth: Auth = AuthSdk.getAuth(app)
    private val database: Database = DatabaseSdk.getDatabase(app)

    init {
        // Antes de cualquier otro uso de cada uno.
        if (emulatorHost != null) {
            AuthSdk.connectAuthEmulator(auth, "http://$emulatorHost:$AUTH_PORT", quietEmulator())
            DatabaseSdk.connectDatabaseEmulator(database, emulatorHost, DATABASE_PORT)
        }
    }

    val account = BrowserAccount(auth)
    val backend = OnlineBackend(BrowserDatabase(database), uid = { account.account.value?.uid }, clock = BrowserClock)
    val setup = OnlineSetup.Ready(backend, account, emulatorHost)

    companion object {
        /** Los mismos puertos que firebase.json. */
        private const val AUTH_PORT = 9099
        private const val DATABASE_PORT = 9000

        /** El proyecto de demostración del emulador, el mismo de la app de Android. */
        val emulatorConfig = FirebaseConfig(
            apiKey = "emulator-api-key",
            authDomain = "demo-battleship.firebaseapp.com",
            databaseURL = "https://demo-battleship-default-rtdb.firebaseio.com",
            projectId = "demo-battleship",
            appId = "1:000000000000:web:0000000000000000",
        )

        /** Null sin web/firebase-config.json y sin emulador. */
        fun create(): BrowserFirebase? {
            val config = if (firebaseEmulatorHost != null) emulatorConfig else firebaseConfig ?: return null
            return BrowserFirebase(config, firebaseEmulatorHost)
        }
    }
}

/**
 * [elapsed] usa la hora de pared: `performance.now()` se detiene en algunos navegadores con el equipo
 * dormido, y una espera de más de 5 minutos parecería corta.
 */
private object BrowserClock : GameClock {
    override fun now(): Long = dateNow().toLong()
    override fun elapsed(): Long = now()
}

private fun dateNow(): Double = js("Date.now()")

private fun options(apiKey: String, authDomain: String, databaseURL: String, projectId: String, appId: String): JsAny =
    js("({ apiKey: apiKey, authDomain: authDomain, databaseURL: databaseURL, projectId: projectId, appId: appId })")

private fun quietEmulator(): JsAny = js("({ disableWarnings: true })")
