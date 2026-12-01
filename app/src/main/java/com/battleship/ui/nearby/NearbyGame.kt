package com.battleship.ui.nearby

import androidx.activity.compose.LocalActivity
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.battleship.R
import com.battleship.engine.GameConfig
import com.battleship.engine.GameState
import com.battleship.engine.Player
import com.battleship.engine.SalvoReport
import com.battleship.nearby.EndReason
import com.battleship.nearby.FoundGame
import com.battleship.nearby.Link
import com.battleship.nearby.NearbyGames
import com.battleship.nearby.NearbyLog
import com.battleship.nearby.NearbyPermissions
import com.battleship.nearby.NearbySession
import com.battleship.nearby.NearbyState
import com.battleship.nearby.Radio
import com.battleship.nearby.RadioState
import com.battleship.nearby.Stage
import com.battleship.nearby.Timing
import com.battleship.nearby.TransportEvent
import androidx.core.content.ContextCompat
import com.battleship.theme.BattleOutcome
import com.battleship.ui.Screen
import com.battleship.ui.game.BattleScreen
import com.battleship.ui.game.ConfirmDialog
import com.battleship.ui.game.GameOverScreen
import com.battleship.ui.game.PlacementScreen
import com.battleship.ui.game.PlayerSummary
import com.battleship.ui.game.Variant
import com.battleship.ui.remote.Notice
import com.battleship.ui.remote.OnLifecycle
import com.battleship.ui.remote.RemoteGame
import com.battleship.ui.remote.RemoteMode
import com.battleship.ui.remote.RulesCard
import com.battleship.ui.remote.Waiting
import kotlinx.coroutines.delay

/**
 * Modo dos dispositivos: comprueba Play Services y permisos, arma la sala y juega la partida. Cada
 * dispositivo muestra su tema; el tema no viaja entre dispositivos.
 */
@Composable
fun NearbyGame(playerName: String, onExit: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    // Al salir del modo se cierra la conexión (no al rotar ni recrear la actividad).
    DisposableEffect(Unit) {
        onDispose { if (activity?.isChangingConfigurations != true) NearbyGames.close() }
    }

    val available = remember { NearbyGames.playServicesAvailable(context) }
    if (!available) {
        Notice(R.string.nearby_unavailable_title, stringResource(R.string.nearby_unavailable_text), onExit)
        return
    }

    var granted by remember { mutableStateOf(NearbyPermissions.granted(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val missing = NearbyPermissions.missing(context)
        granted = missing.isEmpty()
        denied = !granted
        if (granted) NearbyLog.i("Permisos concedidos (API ${Build.VERSION.SDK_INT})")
        else NearbyLog.w("Permisos negados (API ${Build.VERSION.SDK_INT}): ${missing.joinToString()}")
    }
    val session = NearbyGames.session
    OnLifecycle { event ->
        when (event) {
            // Puede volver de la configuración con los permisos dados (o quitados).
            Lifecycle.Event.ON_RESUME -> granted = NearbyPermissions.granted(context)
            // En segundo plano no se anuncia ni se busca.
            Lifecycle.Event.ON_STOP -> NearbyGames.session?.pauseLobby()
            Lifecycle.Event.ON_START -> NearbyGames.session?.resumeLobby()
            else -> Unit
        }
    }

    if (session == null) {
        if (!granted) {
            PermissionScreen(
                denied = denied,
                onRequest = {
                    NearbyLog.i("Se piden permisos (API ${Build.VERSION.SDK_INT}): ${NearbyPermissions.required.joinToString()}")
                    launcher.launch(NearbyPermissions.required)
                },
                onSettings = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    context.startActivity(intent)
                },
                onBack = onExit,
            )
            return
        }
        val name = playerName.ifBlank { stringResource(R.string.nearby_default_name) }
        LaunchedEffect(Unit) { NearbyGames.open(context, name) }
        return
    }

    val state by session.state.collectAsState()
    val restart = { NearbyGames.restart(context, state.myName) }
    NearbyContent(session, state, onRestart = { restart() }, onExit = onExit)
}

@Composable
private fun NearbyContent(session: NearbySession, state: NearbyState, onRestart: () -> Unit, onExit: () -> Unit) {
    // Con Bluetooth, Wi‑Fi o (hasta Android 12) la ubicación apagados, la sala no anuncia ni busca
    // y muestra qué encender; sigue sola cuando vuelven a estar encendidos.
    val radios = rememberRadioState()
    val missingRadios = radios.missing(Build.VERSION.SDK_INT)
    SideEffect { session.radiosReady(missingRadios.isEmpty()) }
    LaunchedEffect(missingRadios) {
        if (missingRadios.isNotEmpty()) NearbyLog.w("Radios apagadas: ${missingRadios.joinToString()}")
    }
    RemoteGame(session, state, NearbyMode, onLobbyBack = onRestart, onExit = onExit) { stage ->
        when (stage) {
            Stage.Idle -> Lobby(session, onExit)
            Stage.Hosting, is Stage.Browsing -> if (missingRadios.isNotEmpty()) {
                RadiosOff(missingRadios, onRestart)
            } else if (stage is Stage.Browsing) {
                Browsing(stage, state.lobbyHint, session::join, onRestart)
            } else Hosting(state, onRestart)
            is Stage.Requesting -> Waiting(R.string.play_nearby, stringResource(R.string.nearby_requesting, stage.hostName), onRestart)
            is Stage.Verifying -> Verifying(stage, session, onRestart)
            else -> Unit
        }
    }
}

private val NearbyMode = RemoteMode(
    title = R.string.play_nearby,
    reconnectWindowMs = Timing().reconnectWindowMs,
    lostText = R.string.nearby_lost_text,
    reconnectTitle = { stringResource(R.string.nearby_reconnecting) },
    reconnectLeft = { stringResource(R.string.nearby_reconnecting_left, it) },
    failureText = { failureText(it) },
)

// -------------------------------------------------------------------- Permisos y avisos

@Composable
private fun PermissionScreen(denied: Boolean, onRequest: () -> Unit, onSettings: () -> Unit, onBack: () -> Unit) {
    Screen(R.string.nearby_permissions_title, onBack) {
        Text(stringResource(R.string.nearby_permissions_text), style = MaterialTheme.typography.bodyLarge)
        if (NearbyPermissions.required.any { it.contains("LOCATION") }) {
            Text(stringResource(R.string.nearby_permissions_location), style = MaterialTheme.typography.bodyMedium)
        }
        if (denied) {
            Card(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.nearby_permissions_denied),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Button(onClick = onSettings, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.open_settings))
            }
            OutlinedButton(onClick = onRequest, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.retry))
            }
        } else {
            Button(onClick = onRequest, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.nearby_permissions_continue))
            }
        }
    }
}

/** Qué falló (anunciar o buscar) y con qué código de Nearby, para que se pueda informar. */
@Composable
private fun failureText(failure: TransportEvent.Failure?): String {
    if (failure == null) return stringResource(R.string.nearby_failed_text)
    val code = failure.statusCode?.let(NearbyLog::status) ?: stringResource(R.string.nearby_failed_no_code)
    val what = when (failure.operation) {
        TransportEvent.Operation.ADVERTISE -> stringResource(R.string.nearby_failed_advertise, code)
        TransportEvent.Operation.DISCOVER -> stringResource(R.string.nearby_failed_discover, code)
    }
    return listOf(what, stringResource(R.string.nearby_failed_text), stringResource(R.string.nearby_failed_report))
        .joinToString("\n\n")
}

/** Estado de las radios, al día con los cambios del sistema y al volver de los ajustes. */
@Composable
private fun rememberRadioState(): RadioState {
    val context = LocalContext.current
    var radios by remember { mutableStateOf(RadioState.read(context)) }
    OnLifecycle { event -> if (event == Lifecycle.Event.ON_RESUME) radios = RadioState.read(context) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                radios = RadioState.read(context)
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return radios
}

/** Aviso de radios apagadas, con un botón al ajuste de cada una. */
@Composable
private fun RadiosOff(missing: List<Radio>, onCancel: () -> Unit) {
    val context = LocalContext.current
    Screen(R.string.nearby_radios_title, onCancel) {
        Text(
            stringResource(R.string.nearby_radios_text),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        missing.forEach { radio ->
            Text(
                "• " + stringResource(
                    when (radio) {
                        Radio.BLUETOOTH -> R.string.nearby_radio_bluetooth
                        Radio.WIFI -> R.string.nearby_radio_wifi
                        Radio.LOCATION -> R.string.nearby_radio_location
                    }
                ),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        missing.forEach { radio ->
            val (label, action) = when (radio) {
                Radio.BLUETOOTH -> R.string.nearby_radio_bluetooth_settings to Settings.ACTION_BLUETOOTH_SETTINGS
                Radio.WIFI -> R.string.nearby_radio_wifi_settings to
                    if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
                Radio.LOCATION -> R.string.nearby_radio_location_settings to Settings.ACTION_LOCATION_SOURCE_SETTINGS
            }
            Button(
                onClick = {
                    runCatching { context.startActivity(Intent(action)) }
                        .recoverCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text(stringResource(label)) }
        }
        Text(stringResource(R.string.nearby_radios_resume), style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

/** Pista de qué revisar cuando la sala lleva un rato sin encontrar a nadie. */
@Composable
private fun LobbyHint(@StringRes text: Int) {
    Card(Modifier.fillMaxWidth()) {
        Text(
            stringResource(text),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

// -------------------------------------------------------------------- Sala

@Composable
private fun Lobby(session: NearbySession, onBack: () -> Unit) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var repeat by rememberSaveable { mutableStateOf(false) }
    var touch by rememberSaveable { mutableStateOf(false) }
    var salvo by rememberSaveable { mutableStateOf(false) }
    var hide by rememberSaveable { mutableStateOf(false) }
    if (creating) {
        BackHandler { creating = false }
        Screen(R.string.nearby_create, onBack = { creating = false }) {
            Text(stringResource(R.string.variants), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.variants_hint), style = MaterialTheme.typography.bodyMedium)
            Variant(R.string.variant_repeat, R.string.variant_repeat_detail, repeat) { repeat = it }
            Variant(R.string.variant_touch, R.string.variant_touch_detail, touch) { touch = it }
            Variant(R.string.variant_salvo, R.string.variant_salvo_detail, salvo) { salvo = it }
            Variant(R.string.variant_hide, R.string.variant_hide_detail, hide) { hide = it }
            Button(
                onClick = { session.host(GameConfig(repeatTurnOnHit = repeat, shipsCanTouch = touch, salvo = salvo, hideUnfoundShips = hide)) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp),
            ) { Text(stringResource(R.string.nearby_create_button)) }
        }
        return
    }
    Screen(R.string.play_nearby, onBack) {
        Text(stringResource(R.string.nearby_lobby_hint), style = MaterialTheme.typography.bodyLarge)
        Button(onClick = { creating = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.nearby_create))
        }
        OutlinedButton(onClick = session::browse, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.nearby_join))
        }
    }
}

@Composable
private fun Hosting(state: NearbyState, onCancel: () -> Unit) {
    Screen(R.string.nearby_hosting, onCancel) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator()
            Text(stringResource(R.string.nearby_hosting_text, state.myName), style = MaterialTheme.typography.bodyLarge)
        }
        if (state.lobbyHint) LobbyHint(R.string.nearby_hosting_hint)
        RulesCard(state.config ?: GameConfig.CLASSIC)
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

@Composable
private fun Browsing(stage: Stage.Browsing, hint: Boolean, onJoin: (FoundGame) -> Unit, onCancel: () -> Unit) {
    Screen(R.string.nearby_join, onCancel) {
        if (stage.rejected) {
            Text(
                stringResource(R.string.nearby_rejected),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator()
            Text(stringResource(R.string.nearby_browsing), style = MaterialTheme.typography.bodyLarge)
        }
        if (stage.games.isEmpty()) {
            if (hint) LobbyHint(R.string.nearby_browsing_hint)
            else Text(stringResource(R.string.nearby_browsing_empty), style = MaterialTheme.typography.bodyMedium)
        }
        stage.games.forEach { game ->
            Button(onClick = { onJoin(game) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.nearby_game_of, game.hostName))
            }
        }
    }
}

@Composable
private fun Verifying(stage: Stage.Verifying, session: NearbySession, onCancel: () -> Unit) {
    Screen(R.string.nearby_verify_title, onCancel) {
        Text(stringResource(R.string.nearby_verify_text, stage.rivalName), style = MaterialTheme.typography.bodyLarge)
        Text(
            stage.code,
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().semantics { heading() },
        )
        if (stage.accepted) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator()
                Text(stringResource(R.string.nearby_verify_waiting, stage.rivalName), style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            Button(onClick = session::acceptConnection, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.accept))
            }
        }
        OutlinedButton(onClick = session::rejectConnection, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.reject))
        }
    }
}
