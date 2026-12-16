package com.battleship.online

import kotlinx.coroutines.flow.StateFlow

/** Si el modo en línea se puede usar en esta compilación. */
sealed interface OnlineSetup {
    /** Sin la configuración de Firebase: el modo en línea no está disponible. */
    data object NotConfigured : OnlineSetup

    /** [emulatorHost] no es null cuando la app usa el Firebase Local Emulator Suite (solo debug). */
    class Ready(val backend: OnlineBackend, val account: OnlineAccount, val emulatorHost: String?) : OnlineSetup
}

/** La cuenta con sesión iniciada. [googleName] es el nombre de la cuenta de Google. */
data class Account(val uid: String, val googleName: String?, val email: String?)

sealed interface SignInResult {
    data class SignedIn(val account: Account) : SignInResult

    /** La persona cerró el selector de cuentas. */
    data object Cancelled : SignInResult

    /** En la web: la persona cerró la ventana de Google o el navegador la bloqueó. */
    data object WindowClosed : SignInResult

    /** No hay cuentas de Google en el dispositivo. */
    data object NoAccount : SignInResult

    /** Falló el selector, la red o Firebase. [detail] va al registro, no a la pantalla. */
    data class Failed(val detail: String) : SignInResult
}

/** La sesión con Google que piden los modos en línea. */
interface OnlineAccount {
    val account: StateFlow<Account?>

    suspend fun signIn(): SignInResult

    suspend fun signOut()
}
