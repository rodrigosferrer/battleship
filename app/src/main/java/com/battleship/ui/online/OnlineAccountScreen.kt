package com.battleship.ui.online

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.battleship.R
import com.battleship.online.OnlineAccount
import com.battleship.online.OnlineFirebase
import com.battleship.online.OnlineSetup
import com.battleship.online.SignInResult
import com.battleship.online.onlineName
import com.battleship.ui.Screen
import kotlinx.coroutines.launch

private const val TAG = "BattleshipOnline"

/** Cuentas de los modos en línea, una por app de Firebase; viven lo que vive el proceso. */
private object OnlineAccounts {
    private var account: OnlineAccount? = null

    fun get(setup: OnlineSetup.Ready): OnlineAccount = account ?: OnlineAccount(setup).also { account = it }
}

/**
 * Entrada al modo en línea. Por ahora solo la cuenta: si el modo no está configurado lo dice; si
 * no hay sesión pide iniciarla con Google (recién acá, no al abrir la app); con sesión muestra con
 * qué nombre se va a jugar y permite cerrarla. Crear y unirse a salas llega en la próxima versión.
 */
@Composable
fun OnlineAccountScreen(playerName: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val setup = remember { OnlineFirebase.setup(context) }
    Screen(R.string.online_title, onBack) {
        when (setup) {
            OnlineSetup.NotConfigured -> {
                Text(stringResource(R.string.online_not_configured_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.online_not_configured_text))
            }
            is OnlineSetup.Ready -> SignedInOrNot(setup, playerName)
        }
    }
}

@Composable
private fun SignedInOrNot(setup: OnlineSetup.Ready, playerName: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account = remember(setup) { OnlineAccounts.get(setup) }
    val current by account.account.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }

    if (setup.emulatorHost != null) {
        Text(stringResource(R.string.online_emulator, setup.emulatorHost), style = MaterialTheme.typography.bodySmall)
    }
    val signedIn = current
    if (signedIn == null) {
        Text(stringResource(R.string.online_sign_in_text))
        Button(
            onClick = {
                busy = true
                error = null
                scope.launch {
                    val result = account.signIn(context)
                    busy = false
                    error = when (result) {
                        is SignInResult.SignedIn, SignInResult.Cancelled -> null
                        SignInResult.NoAccount -> R.string.online_sign_in_no_account
                        is SignInResult.Failed -> {
                            Log.w(TAG, "Inicio de sesión fallido: ${result.detail}")
                            R.string.online_sign_in_failed
                        }
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.online_sign_in)) }
        if (busy) CircularProgressIndicator()
        error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    } else {
        val fallback = stringResource(R.string.nearby_default_name)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.online_signed_in_as), style = MaterialTheme.typography.titleLarge)
                Text(signedIn.googleName ?: signedIn.email.orEmpty())
                signedIn.email?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
        Text(stringResource(R.string.online_playing_as, onlineName(playerName, signedIn.googleName, fallback)))
        Text(stringResource(R.string.online_coming_soon))
        OutlinedButton(
            onClick = {
                busy = true
                scope.launch {
                    account.signOut(context)
                    busy = false
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.online_sign_out)) }
    }
}
