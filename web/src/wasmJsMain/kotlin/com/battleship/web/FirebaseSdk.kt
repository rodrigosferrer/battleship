@file:OptIn(ExperimentalWasmJsInterop::class)

package com.battleship.web

import kotlin.js.Promise

// Lo que la app usa del SDK de Firebase para JavaScript (paquete npm `firebase`).

external interface FirebaseApp : JsAny

@JsModule("firebase/app")
external object AppSdk {
    fun initializeApp(options: JsAny, name: String): FirebaseApp
}

external interface Auth : JsAny {
    fun authStateReady(): Promise<JsAny?>
}

external interface AuthUser : JsAny {
    val uid: String
    val displayName: String?
    val email: String?
    val providerData: JsArray<AuthProfile>
}

external interface AuthProfile : JsAny {
    val displayName: String?
}

external interface AuthResult : JsAny {
    val user: AuthUser
}

@JsModule("firebase/auth")
external object AuthSdk {
    fun getAuth(app: FirebaseApp): Auth
    fun connectAuthEmulator(auth: Auth, url: String, options: JsAny)
    fun onAuthStateChanged(auth: Auth, listener: (AuthUser?) -> Unit)
    fun signInWithPopup(auth: Auth, provider: JsAny): Promise<AuthResult>
    fun signInWithCredential(auth: Auth, credential: JsAny): Promise<AuthResult>
    fun signOut(auth: Auth): Promise<JsAny?>

    class GoogleAuthProvider : JsAny {
        companion object {
            fun credential(idToken: String): JsAny
        }
    }
}

external interface Database : JsAny

external interface DatabaseReference : JsAny

external interface DataSnapshot : JsAny {
    val key: String?
}

external interface DisconnectActions : JsAny {
    fun remove(): Promise<JsAny?>
    fun cancel(): Promise<JsAny?>
}

@JsModule("firebase/database")
external object DatabaseSdk {
    fun getDatabase(app: FirebaseApp): Database
    fun connectDatabaseEmulator(database: Database, host: String, port: Int)
    fun ref(database: Database): DatabaseReference
    fun ref(database: Database, path: String): DatabaseReference
    fun set(ref: DatabaseReference, value: JsAny?): Promise<JsAny?>
    fun update(ref: DatabaseReference, values: JsAny): Promise<JsAny?>
    fun push(ref: DatabaseReference): DatabaseReference
    fun onValue(ref: DatabaseReference, onChange: (DataSnapshot) -> Unit, onCancelled: (JsAny) -> Unit): () -> Unit
    fun onChildAdded(ref: DatabaseReference, onAdded: (DataSnapshot) -> Unit): () -> Unit
    fun onDisconnect(ref: DatabaseReference): DisconnectActions
    fun goOnline(database: Database)
    fun goOffline(database: Database)
}
