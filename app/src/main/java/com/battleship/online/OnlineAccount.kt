package com.battleship.online

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

/** La cuenta con sesión iniciada. [googleName] es el nombre de la cuenta de Google. */
data class Account(val uid: String, val googleName: String?, val email: String?)

sealed interface SignInResult {
    data class SignedIn(val account: Account) : SignInResult

    /** La persona cerró el selector de cuentas. */
    data object Cancelled : SignInResult

    /** No hay cuentas de Google en el dispositivo. */
    data object NoAccount : SignInResult

    /** Falló el selector, la red o Firebase. [detail] va al registro, no a la pantalla. */
    data class Failed(val detail: String) : SignInResult
}

/**
 * Inicio de sesión con Google: Credential Manager entrega el ID token de Google y Firebase Auth
 * lo cambia por una sesión. Con el emulador de Firebase no hay cliente OAuth real, así que se usa
 * la credencial falsa que el emulador de Auth acepta (un ID token sin firmar en JSON); el resto
 * del camino es el mismo.
 *
 * Se pide solo al entrar al modo en línea; la sesión de Firebase queda guardada entre aperturas.
 */
class OnlineAccount(private val setup: OnlineSetup.Ready) {
    private val auth: FirebaseAuth = setup.auth
    private val _account = MutableStateFlow(auth.currentUser?.toAccount())
    val account: StateFlow<Account?> = _account.asStateFlow()

    init {
        auth.addAuthStateListener { _account.value = it.currentUser?.toAccount() }
    }

    suspend fun signIn(context: Context): SignInResult {
        val credential = try {
            if (setup.emulatorHost != null) emulatorCredential(context) else googleCredential(context)
        } catch (e: GetCredentialCancellationException) {
            return SignInResult.Cancelled
        } catch (e: NoCredentialException) {
            return SignInResult.NoAccount
        } catch (e: GetCredentialException) {
            return SignInResult.Failed("${e.type}: ${e.message}")
        } catch (e: GoogleIdTokenParsingException) {
            return SignInResult.Failed("token: ${e.message}")
        } catch (e: IllegalStateException) {
            return SignInResult.Failed(e.message.orEmpty())
        }
        return try {
            val user = auth.signInWithCredential(credential).await().user
                ?: return SignInResult.Failed("Firebase no devolvió usuario")
            SignInResult.SignedIn(user.toAccount()).also { _account.value = it.account }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseException) {
            SignInResult.Failed("firebase: ${e.message}")
        }
    }

    /** Cierra la sesión de Firebase y olvida la cuenta elegida en Credential Manager. */
    suspend fun signOut(context: Context) {
        auth.signOut()
        _account.value = null
        if (setup.emulatorHost != null) return
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            // La sesión de Firebase ya se cerró; olvidar la cuenta elegida es solo una comodidad.
        }
    }

    private suspend fun googleCredential(context: Context): AuthCredential {
        val clientId = checkNotNull(setup.webClientId) {
            "Falta default_web_client_id: activá el inicio de sesión con Google y volvé a bajar google-services.json"
        }
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(clientId)
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = CredentialManager.create(context).getCredential(context, request).credential
        check(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Credential Manager devolvió ${credential.type}"
        }
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        return GoogleAuthProvider.getCredential(idToken, null)
    }

    private fun emulatorCredential(context: Context): AuthCredential {
        val id = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID)
            ?: "dispositivo"
        return fakeGoogleCredential(sub = "emulador-$id", name = "Cuenta de prueba", email = "prueba-$id@example.com")
    }

    companion object {
        /**
         * Credencial de Google que solo acepta el emulador de Auth: el ID token es JSON sin firmar
         * con el `sub` (identidad estable), el nombre y el correo.
         */
        fun fakeGoogleCredential(sub: String, name: String, email: String): AuthCredential {
            val token = JSONObject()
                .put("sub", sub)
                .put("name", name)
                .put("email", email)
                .put("email_verified", true)
                .toString()
            return GoogleAuthProvider.getCredential(token, null)
        }
    }
}

private fun com.google.firebase.auth.FirebaseUser.toAccount(): Account {
    val name = displayName?.ifBlank { null }
        ?: providerData.firstNotNullOfOrNull { it.displayName?.ifBlank { null } }
    return Account(uid, name, email)
}
