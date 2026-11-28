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
import kotlinx.coroutines.delay

/**
 * Tiempo para ver el último tiro antes de la pantalla final: la espera previa al efecto (280 ms)
 * más el efecto de tiro más largo de los temas (hundido en Naval, 1,8 s), para que no se corte.
 */
private const val FINISH_DELAY_MS = 2600L
private const val DRAW_NOTICE_MS = 3500L
private const val RECONNECT_WINDOW_S = 60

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
    var abandoning by rememberSaveable { mutableStateOf(false) }
    val rival = state.rivalName.orEmpty()
    val stage = state.stage
    // Con Bluetooth, Wi‑Fi o (hasta Android 12) la ubicación apagados, la sala no anuncia ni busca
    // y muestra qué encender; sigue sola cuando vuelven a estar encendidos.
    val radios = rememberRadioState()
    val missingRadios = radios.missing(Build.VERSION.SDK_INT)
    SideEffect { session.radiosReady(missingRadios.isEmpty()) }
    LaunchedEffect(missingRadios) {
        if (missingRadios.isNotEmpty()) NearbyLog.w("Radios apagadas: ${missingRadios.joinToString()}")
    }
    val inGame = when (stage) {
        Stage.AwaitingRules, Stage.Rules, is Stage.Placing, Stage.Ready, is Stage.Battle -> true
        else -> false
    }

    // Un diálogo de abandono que quedó abierto no reaparece en la partida siguiente.
    LaunchedEffect(inGame) { if (!inGame) abandoning = false }

    BackHandler {
        when (stage) {
            Stage.Idle, is Stage.Over, Stage.RivalAbandoned, is Stage.Ended -> onExit()
            Stage.Hosting, is Stage.Browsing, is Stage.Requesting, is Stage.Verifying -> onRestart()
            else -> abandoning = true
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        when (stage) {
            Stage.Idle -> Lobby(session, onExit)
            Stage.Hosting, is Stage.Browsing -> if (missingRadios.isNotEmpty()) {
                RadiosOff(missingRadios, onRestart)
            } else if (stage is Stage.Browsing) {
                Browsing(stage, state.lobbyHint, session::join, onRestart)
            } else Hosting(state, onRestart)
            is Stage.Requesting -> Waiting(stringResource(R.string.nearby_requesting, stage.hostName), onRestart)
            is Stage.Verifying -> Verifying(stage, session, onRestart)
            Stage.AwaitingRules -> Waiting(stringResource(R.string.nearby_awaiting_rules, rival)) { abandoning = true }
            Stage.Rules -> RulesPreview(rival, state.config ?: GameConfig.CLASSIC, session::startPlacing) { abandoning = true }
            is Stage.Placing -> key(state.game) {
                PlacementScreen(
                    playerName = state.myName,
                    layout = stage.layout,
                    onLayoutChange = session::updateLayout,
                    onReady = session::ready,
                    onAbandon = { abandoning = true },
                )
            }
            Stage.Ready -> Waiting(stringResource(R.string.nearby_waiting_rival, rival)) { abandoning = true }
            is Stage.Battle -> key(state.game) {
                NearbyBattle(session, state, stage.state, stage.pending != null, stage.lastReport, stage.incoming) {
                    abandoning = true
                }
            }
            is Stage.Over -> key(state.game) { NearbyOver(session, state, stage, onExit) }
            Stage.RivalAbandoned -> Notice(
                R.string.nearby_won_abandon_title,
                stringResource(R.string.nearby_won_abandon_text, rival),
                onExit,
            )
            is Stage.Ended -> when (stage.reason) {
                EndReason.CONNECTION_LOST -> Notice(R.string.nearby_lost_title, stringResource(R.string.nearby_lost_text), onExit)
                EndReason.VERSION_MISMATCH -> Notice(R.string.nearby_version_title, stringResource(R.string.nearby_version_text), onExit)
                EndReason.TRANSPORT_FAILED -> Notice(R.string.nearby_failed_title, failureText(stage.failure), onExit)
                EndReason.RIVAL_LEFT -> Notice(R.string.nearby_rival_left_title, stringResource(R.string.nearby_rival_left_text, rival), onExit)
            }
        }
        if (state.link == Link.RECONNECTING) Reconnecting()
    }

    if (abandoning && inGame) {
        ConfirmDialog(
            title = stringResource(R.string.abandon_title),
            text = stringResource(R.string.nearby_abandon_text, rival),
            confirm = stringResource(R.string.abandon),
            onConfirm = {
                abandoning = false
                onExit()
            },
            onDismiss = { abandoning = false },
        )
    }
}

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

/** Pantalla final con un mensaje y la vuelta al menú. */
@Composable
private fun Notice(@StringRes title: Int, text: String, onMenu: () -> Unit) {
    Screen(title, onMenu) {
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Button(onClick = onMenu, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back_to_menu))
        }
    }
}

@Composable
private fun Waiting(text: String, onCancel: () -> Unit) {
    Screen(R.string.play_nearby, onCancel) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator()
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

/** Cubre la pantalla mientras se intenta reconectar: la partida queda en pausa. */
@Composable
private fun Reconnecting() {
    val since = remember { SystemClock.elapsedRealtime() }
    var left by remember { mutableIntStateOf(RECONNECT_WINDOW_S) }
    LaunchedEffect(Unit) {
        while (left > 0) {
            delay(1000)
            left = (RECONNECT_WINDOW_S - (SystemClock.elapsedRealtime() - since) / 1000).toInt().coerceAtLeast(0)
        }
    }
    Box(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = .6f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Card(Modifier.padding(24.dp).widthIn(max = 420.dp)) {
            Column(
                Modifier.padding(20.dp).semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Text(
                    stringResource(R.string.nearby_reconnecting),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(R.string.nearby_reconnecting_left, left),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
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
    if (creating) {
        BackHandler { creating = false }
        Screen(R.string.nearby_create, onBack = { creating = false }) {
            Text(stringResource(R.string.variants), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.variants_hint), style = MaterialTheme.typography.bodyMedium)
            Variant(R.string.variant_repeat, R.string.variant_repeat_detail, repeat) { repeat = it }
            Variant(R.string.variant_touch, R.string.variant_touch_detail, touch) { touch = it }
            Variant(R.string.variant_salvo, R.string.variant_salvo_detail, salvo) { salvo = it }
            Button(
                onClick = { session.host(GameConfig(repeatTurnOnHit = repeat, shipsCanTouch = touch, salvo = salvo)) },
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

// -------------------------------------------------------------------- Reglas

@Composable
private fun RulesCard(config: GameConfig) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.nearby_rules), style = MaterialTheme.typography.titleMedium)
            RuleRow(R.string.variant_repeat, config.repeatTurnOnHit)
            RuleRow(R.string.variant_touch, config.shipsCanTouch)
            RuleRow(R.string.variant_salvo, config.salvo)
        }
    }
}

@Composable
private fun RuleRow(@StringRes name: Int, on: Boolean) {
    Row(Modifier.fillMaxWidth()) {
        Text(stringResource(name), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            stringResource(if (on) R.string.nearby_rule_on else R.string.nearby_rule_off),
            style = MaterialTheme.typography.bodyLarge,
            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun RulesPreview(hostName: String, config: GameConfig, onPlace: () -> Unit, onAbandon: () -> Unit) {
    Screen(R.string.nearby_rules, onAbandon) {
        Text(stringResource(R.string.nearby_rules_hint, hostName), style = MaterialTheme.typography.bodyLarge)
        RulesCard(config)
        Button(onClick = onPlace, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.nearby_place_fleet))
        }
    }
}

// -------------------------------------------------------------------- Partida

@Composable
private fun NearbyBattle(
    session: NearbySession,
    state: NearbyState,
    game: GameState,
    pending: Boolean,
    lastReport: SalvoReport?,
    incoming: SalvoReport?,
    finished: Boolean = false,
    onAbandon: () -> Unit,
) {
    val me = state.me ?: return
    val rival = state.rivalName.orEmpty()
    val latest = game.history.lastOrNull()
    val mineLast = latest?.shooter == me
    val myTurn = !finished && game.currentPlayer == me
    val connected = state.link == Link.CONNECTED

    // Sorteo: los dos ven quién empieza.
    var drawSeen by rememberSaveable { mutableStateOf(false) }
    if (!drawSeen && game.history.isEmpty()) {
        LaunchedEffect(Unit) {
            delay(DRAW_NOTICE_MS)
            drawSeen = true
        }
        AlertDialog(
            onDismissRequest = { drawSeen = true },
            title = { Text(stringResource(R.string.nearby_draw_title)) },
            text = {
                Text(
                    if (game.firstPlayer == me) stringResource(R.string.nearby_draw_you)
                    else stringResource(R.string.nearby_draw_rival, rival),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            confirmButton = { TextButton(onClick = { drawSeen = true }) { Text(stringResource(R.string.accept)) } },
        )
    }

    BattleScreen(
        playerName = state.myName,
        opponentName = rival,
        target = game.targetBoard(me),
        own = game.ownBoard(me).getOrNull() ?: return,
        canFire = myTurn && !pending && connected,
        salvo = game.config.salvo,
        shotsAllowed = game.shotsAllowed,
        rivalAfloat = game.shipsAfloat(me.opponent),
        lastReport = lastReport.takeIf { mineLast },
        reportKey = game.history.size,
        keepsTurn = mineLast && myTurn,
        onFire = session::fire,
        onPass = null,
        onAbandon = onAbandon,
        title = when {
            finished -> null
            myTurn -> stringResource(R.string.nearby_your_turn)
            else -> stringResource(R.string.turn_of, rival)
        },
        incoming = incoming.takeIf { latest != null && !mineLast },
        incomingKey = game.history.size,
        status = when {
            pending -> stringResource(R.string.nearby_waiting_result)
            !myTurn && !finished -> stringResource(R.string.nearby_rival_aiming, rival)
            else -> null
        },
    )
}

@Composable
private fun NearbyOver(session: NearbySession, state: NearbyState, over: Stage.Over, onMenu: () -> Unit) {
    val me = state.me ?: return
    val rival = state.rivalName.orEmpty()
    // Unos segundos con el último tiro a la vista antes de la pantalla final.
    var showSummary by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(FINISH_DELAY_MS)
        showSummary = true
    }
    if (!showSummary) {
        NearbyBattle(session, state, over.state, false, over.lastReport, over.incoming, finished = true) {}
        return
    }
    val winner = over.state.winner ?: Player.ONE
    val stats = over.state.stats()
    val own = over.state.ownBoard(me).getOrNull() ?: return
    GameOverScreen(
        winnerName = state.name(winner),
        players = listOf(
            PlayerSummary(state.myName, stats.of(me), own),
            PlayerSummary(rival, stats.of(me.opponent), over.rivalBoard ?: over.state.targetBoard(me)),
        ),
        onRematch = session::requestRematch,
        onMenu = onMenu,
        outcome = if (winner == me) BattleOutcome.Victory else BattleOutcome.Defeat,
        rematchEnabled = !over.rematchRequested && !over.rivalLeft && over.rivalBoard != null,
        rematchLabel = if (over.rematchRequested && !over.rivalLeft) stringResource(R.string.nearby_rematch_waiting, rival) else null,
        notice = when {
            over.rivalLeft -> stringResource(R.string.nearby_rival_left_over, rival)
            over.rivalBoard == null -> stringResource(R.string.nearby_waiting_fleet, rival)
            over.rivalWantsRematch -> stringResource(R.string.nearby_rematch_asked, rival)
            else -> null
        },
    )
}

@Composable
private fun OnLifecycle(onEvent: (Lifecycle.Event) -> Unit) {
    val owner = LocalLifecycleOwner.current
    val current by rememberUpdatedState(onEvent)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> current(event) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}
