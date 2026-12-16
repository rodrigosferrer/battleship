@file:OptIn(ExperimentalWasmJsInterop::class)

package com.battleship.web

import com.battleship.online.Account
import com.battleship.online.OnlineAccount
import com.battleship.online.SignInResult
import kotlinx.coroutines.await
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * La sesión con Google en una ventana del navegador. El emulador muestra ahí sus cuentas de prueba.
 * Firebase guarda la sesión en el navegador y la recupera al abrir la página: hasta que termina
 * [restored], [account] es null aunque haya una.
 */
class BrowserAccount(private val auth: Auth) : OnlineAccount {
    private val _account = MutableStateFlow<Account?>(null)
    override val account: StateFlow<Account?> = _account.asStateFlow()

    init {
        AuthSdk.onAuthStateChanged(auth) { _account.value = it?.toAccount() }
    }

    suspend fun restored() {
        auth.authStateReady().await<JsAny?>()
    }

    override suspend fun signIn(): SignInResult = try {
        val user = AuthSdk.signInWithPopup(auth, AuthSdk.GoogleAuthProvider()).await<AuthResult>().user
        SignInResult.SignedIn(user.toAccount()).also { _account.value = it.account }
    } catch (e: JsException) {
        val error = e.thrownValue
        when (val code = error?.let(::errorCode)) {
            "auth/popup-closed-by-user", "auth/cancelled-popup-request", "auth/popup-blocked" -> SignInResult.WindowClosed
            else -> SignInResult.Failed("$code: ${error?.let(::errorMessage)}")
        }
    }

    override suspend fun signOut() {
        AuthSdk.signOut(auth).await<JsAny?>()
        _account.value = null
    }
}

private fun AuthUser.toAccount(): Account {
    val name = displayName?.ifBlank { null } ?: providerData.toList().firstNotNullOfOrNull { it.displayName?.ifBlank { null } }
    return Account(uid, name, email)
}
