package com.battleship.ui.online

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import androidx.annotation.StringRes
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.battleship.R
import com.battleship.engine.GameConfig
import com.battleship.nearby.Link
import com.battleship.nearby.NearbyState
import com.battleship.nearby.Stage
import com.battleship.online.JoinResult
import com.battleship.online.ONLINE_RECONNECT_WINDOW_MS
import com.battleship.online.OnlineAccount
import com.battleship.online.OnlineException
import com.battleship.online.OnlineFirebase
import com.battleship.online.OnlineGame
import com.battleship.online.OnlineGames
import com.battleship.online.OnlineMatchStore
import com.battleship.online.ResumeStatus
import com.battleship.online.SavedOnlineMatch
import com.battleship.online.resumeStatus
import com.battleship.online.OnlineSetup
import com.battleship.online.Room
import com.battleship.online.RoomCode
import com.battleship.online.RoomService
import com.battleship.online.SignInResult
import com.battleship.online.TournamentGames
import com.battleship.online.onlineName
import com.battleship.ui.Screen
import com.battleship.ui.game.Variant
import com.battleship.ui.remote.Notice
import com.battleship.ui.remote.NoticeText
import com.battleship.ui.remote.OnLifecycle
import com.battleship.ui.remote.RemoteGame
import com.battleship.ui.remote.RemoteMode
import com.battleship.ui.remote.RulesCard
import com.battleship.ui.remote.Waiting
import com.battleship.ui.remote.isLobby
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAG = "BattleshipOnline"

/** Cuentas de los modos en línea, una por app de Firebase; viven lo que vive el proceso. */
internal object OnlineAccounts {
    private var account: OnlineAccount? = null

    fun get(setup: OnlineSetup.Ready): OnlineAccount = account ?: OnlineAccount(setup).also { account = it }
}

private enum class Page { Home, Create, Join }

/**
 * Jugar en línea: si el modo no está configurado o no hay internet lo dice y vuelve al menú; si no
 * hay sesión pide iniciarla con Google. Con sesión se crea una sala (con reglas y un código de 6
 * letras para compartir) o se une con el código, y se juega la partida igual que en dos
 * dispositivos ([RemoteGame]).
 */
@Composable
fun OnlineScreen(playerName: String, onExit: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val store = remember { OnlineMatchStore.get(context) }
    // Al salir del modo se cierra la partida y se borra la sala. No al rotar, ni cuando el sistema
    // cierra la actividad (por ejemplo, al quitarla de Recientes): ahí queda guardada para volver.
    DisposableEffect(Unit) {
        onDispose {
            val leavingApp = activity?.isFinishing == true || activity?.isDestroyed == true
            if (activity?.isChangingConfigurations != true && !leavingApp) OnlineGames.close()
        }
    }
    // La partida guardada a la que ya no se pudo volver (vencida o sin sala).
    var ended by rememberSaveable { mutableStateOf(false) }
    when (val setup = remember { OnlineFirebase.setup(context) }) {
        OnlineSetup.NotConfigured -> Notice(R.string.online_not_configured_title, stringResource(R.string.online_not_configured_text), onExit)
        is OnlineSetup.Ready -> {
            val game = OnlineGames.game
            when {
                ended -> Notice(R.string.online_rival_closed_title, stringResource(R.string.online_resume_ended_text), onExit)
                game != null -> OnlineMatch(game, onExit)
                else -> OnlineLobby(setup, store, playerName, onEnded = { ended = true }, onExit)
            }
        }
    }
}

// -------------------------------------------------------------------- Antes de la sala

@Composable
private fun OnlineLobby(
    setup: OnlineSetup.Ready,
    store: OnlineMatchStore,
    playerName: String,
    onEnded: () -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val internet = rememberInternet()
    if (!internet) {
        Screen(R.string.online_offline_title, onExit) {
            Text(
                stringResource(R.string.online_offline_text),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Button(onClick = onExit, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.back_to_menu))
            }
        }
        return
    }
    val account = remember(setup) { OnlineAccounts.get(setup) }
    val current by account.account.collectAsState()
    val signedIn = current
    if (signedIn == null) {
        SignIn(setup, account, onExit)
        return
    }
    // Hay una partida guardada: se vuelve a ella (una sola partida en línea a la vez). También cuando
    // el sistema restaura la app directo en esta pantalla, sin pasar por el menú.
    val saved = store.saved
    if (saved != null) {
        ResumeOnline(
            setup = setup,
            saved = saved,
            uid = signedIn.uid,
            onResume = { room, remainingMs -> OnlineGames.resume(setup.database, saved, room, remainingMs, store) },
            onEnded = {
                OnlineGames.discardSaved(store, setup)
                onEnded()
            },
            onExit = onExit,
        )
        return
    }
    val name = onlineName(playerName, signedIn.googleName, stringResource(R.string.nearby_default_name))
    var page by rememberSaveable { mutableStateOf(Page.Home) }
    val service = remember(setup) { RoomService(setup.database, setup.auth) }
    val open = { room: Room -> OnlineGames.open(setup.database, room, name, store); page = Page.Home }
    when (page) {
        Page.Home -> Home(
            setup = setup,
            account = signedIn.googleName ?: signedIn.email.orEmpty(),
            name = name,
            onCreate = { page = Page.Create },
            onJoin = { page = Page.Join },
            onSignOut = { account.signOut(context) },
            onBack = onExit,
        )
        Page.Create -> {
            BackHandler { page = Page.Home }
            CreateRoom(service, onCreated = open, onBack = { page = Page.Home })
        }
        Page.Join -> {
            BackHandler { page = Page.Home }
            JoinRoom(service, onJoined = open, onBack = { page = Page.Home })
        }
    }
}

@Composable
internal fun SignIn(
    setup: OnlineSetup.Ready,
    account: OnlineAccount,
    onBack: () -> Unit,
    @StringRes title: Int = R.string.online_title,
    @StringRes text: Int = R.string.online_sign_in_text,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    Screen(title, onBack) {
        EmulatorNote(setup)
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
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
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text(stringResource(R.string.online_sign_in)) }
        if (busy) CircularProgressIndicator()
        error?.let { ErrorText(stringResource(it)) }
    }
}

@Composable
private fun Home(
    setup: OnlineSetup.Ready,
    account: String,
    name: String,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    onSignOut: suspend () -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    Screen(R.string.online_title, onBack) {
        EmulatorNote(setup)
        Text(stringResource(R.string.online_home_hint), style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onCreate, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.online_create))
        }
        OutlinedButton(onClick = onJoin, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.online_join))
        }
        Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.online_signed_in_as), style = MaterialTheme.typography.titleMedium)
                Text(account, style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.online_playing_as, name), style = MaterialTheme.typography.bodyMedium)
                TextButton(
                    onClick = {
                        busy = true
                        scope.launch {
                            onSignOut()
                            busy = false
                        }
                    },
                    enabled = !busy,
                ) { Text(stringResource(R.string.online_sign_out)) }
            }
        }
    }
}

@Composable
private fun CreateRoom(service: RoomService, onCreated: (Room) -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var repeat by rememberSaveable { mutableStateOf(false) }
    var touch by rememberSaveable { mutableStateOf(false) }
    var salvo by rememberSaveable { mutableStateOf(false) }
    var hide by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    Screen(R.string.online_create, onBack) {
        Text(stringResource(R.string.variants), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.variants_hint), style = MaterialTheme.typography.bodyMedium)
        Variant(R.string.variant_repeat, R.string.variant_repeat_detail, repeat) { repeat = it }
        Variant(R.string.variant_touch, R.string.variant_touch_detail, touch) { touch = it }
        Variant(R.string.variant_salvo, R.string.variant_salvo_detail, salvo) { salvo = it }
        Variant(R.string.variant_hide, R.string.variant_hide_detail, hide) { hide = it }
        Button(
            onClick = {
                busy = true
                error = false
                scope.launch {
                    val room = serverCall { service.create(GameConfig(repeatTurnOnHit = repeat, shipsCanTouch = touch, salvo = salvo, hideUnfoundShips = hide)) }
                    busy = false
                    if (room != null) onCreated(room) else error = true
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp),
        ) { Text(stringResource(R.string.online_create_button)) }
        if (busy) CircularProgressIndicator()
        if (error) ErrorText(stringResource(R.string.online_server_error))
    }
}

@Composable
private fun JoinRoom(service: RoomService, onJoined: (Room) -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var input by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<Int?>(null) }
    val join = {
        if (!busy) {
            if (RoomCode.normalize(input) == null) error = R.string.online_join_invalid
            else {
                busy = true
                error = null
                scope.launch {
                    val result = serverCall { service.join(input) }
                    busy = false
                    when (result) {
                        is JoinResult.Joined -> onJoined(result.room)
                        JoinResult.Full -> error = R.string.online_join_full
                        JoinResult.NotFound -> error = R.string.online_join_not_found
                        null -> error = R.string.online_server_error
                    }
                }
            }
        }
    }
    Screen(R.string.online_join, onBack) {
        Text(stringResource(R.string.online_join_hint), style = MaterialTheme.typography.bodyLarge)
        OutlinedTextField(
            value = input,
            onValueChange = {
                input = it.uppercase().take(12)
                error = null
            },
            label = { Text(stringResource(R.string.online_code_label)) },
            singleLine = true,
            isError = error != null,
            textStyle = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace, letterSpacing = 4.sp),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { join() }),
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let { ErrorText(stringResource(it)) }
        Button(onClick = { join() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.online_join_button))
        }
        if (busy) CircularProgressIndicator()
    }
}

/** Lo que contestó el servidor al buscar la sala: null si ya no existe. */
private class Fetched(val room: Room?)

/**
 * Vuelve a la partida guardada [saved]: con la misma cuenta, dentro del plazo y si la sala sigue,
 * retoma la sesión donde quedó ([onResume], con la sala y lo que le queda de espera al otro); si
 * no, la partida terminó ([onEnded]). La usan el modo en línea y las partidas de torneo.
 */
@Composable
internal fun ResumeOnline(
    setup: OnlineSetup.Ready,
    saved: SavedOnlineMatch,
    uid: String?,
    onResume: (Room, Long) -> Unit,
    onEnded: () -> Unit,
    onExit: () -> Unit,
    @StringRes title: Int = R.string.online_title,
) {
    val onResume by rememberUpdatedState(onResume)
    val onEnded by rememberUpdatedState(onEnded)
    val service = remember(setup) { RoomService(setup.database, setup.auth) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(saved.code, attempt) {
        failed = false
        val end = { onEnded() }
        if (uid != saved.myUid || resumeStatus(saved, System.currentTimeMillis()) == ResumeStatus.Expired) {
            end()
            return@LaunchedEffect
        }
        val fetched = serverCall { Fetched(service.fetch(saved.code)) }
        if (fetched == null) {
            failed = true
            return@LaunchedEffect
        }
        val room = fetched.room
        // Lo que quedaba se mide recién ahora, después de esperar al servidor.
        val status = resumeStatus(saved, System.currentTimeMillis())
        if (room == null || status !is ResumeStatus.Resumable) {
            end()
            return@LaunchedEffect
        }
        onResume(room, status.remainingMs)
    }
    if (failed) {
        Screen(title, onExit) {
            ErrorText(stringResource(R.string.online_server_error))
            Button(onClick = { attempt++ }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.retry))
            }
        }
    } else {
        Waiting(title, stringResource(R.string.online_resuming, saved.rivalName), onExit)
    }
}

/** Una llamada al servidor; null si no respondió o falló (sin internet, servidor caído). */
internal suspend fun <T> serverCall(call: suspend () -> T): T? = try {
    call()
} catch (e: TimeoutCancellationException) {
    Log.w(TAG, "El servidor no respondió", e)
    null
} catch (e: CancellationException) {
    throw e
} catch (e: OnlineException) {
    Log.w(TAG, "Falló la operación en el servidor", e)
    null
}

// -------------------------------------------------------------------- Partida

/**
 * La partida en línea abierta. Una partida de torneo es esta misma, con otro [mode] (sin revancha,
 * con sus avisos), otra sala de espera ([lobby]), [onLobbyBack] para cancelarla y [closedNotice]
 * para el aviso de la sala borrada sin conexión (gaveUp: el otro esperó todo el plazo).
 */
@Composable
internal fun OnlineMatch(
    game: OnlineGame,
    onExit: () -> Unit,
    onLobbyBack: () -> Unit = OnlineGames::close,
    mode: RemoteMode = remember(game) { onlineMode(game) },
    closedNotice: (@Composable (gaveUp: Boolean, rival: String) -> NoticeText)? = null,
    lobby: (@Composable (Stage) -> Unit)? = null,
) {
    val session = game.session
    val state by session.state.collectAsState()
    val roomClosed by game.transport.roomClosed.collectAsState()
    // Segundo plano es el de la actividad, no el de esta pantalla: al salir de la partida (por
    // ejemplo, al abandonar) la pantalla se detiene, y si eso desconectara del servidor el aviso de
    // abandono no le llegaría al otro. Al rotar tampoco hay que desconectarse.
    val activity = LocalActivity.current as? ComponentActivity
    OnLifecycle(activity ?: LocalLifecycleOwner.current) { event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> if (activity?.isChangingConfigurations != true) game.background(true)
            Lifecycle.Event.ON_START -> game.background(false)
            else -> Unit
        }
    }
    val stage = state.stage
    val finished = stage is Stage.Over || stage == Stage.RivalAbandoned || stage is Stage.Ended
    if (roomClosed && state.link != Link.CONNECTED && !finished) {
        // La sala ya no existe: el otro salió antes de empezar, o se rindió la espera del otro lado.
        if (stage.isLobby() || stage == Stage.AwaitingRules) {
            Screen(R.string.online_room_closed_title, onLobbyBack) {
                Text(
                    stringResource(if (lobby == null) R.string.online_room_closed_text else R.string.tournament_play_room_closed_text),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                Button(onClick = onLobbyBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.back))
                }
            }
            BackHandler(onBack = onLobbyBack)
            return
        }
        // El otro esperó todo el plazo y se rindió; o salió antes (por ejemplo, abandonó sin
        // conexión) y su aviso no llegó.
        val gaveUp = game.transport.downWhenClosedMs >= ONLINE_RECONNECT_WINDOW_MS - TournamentGames.GAVE_UP_MARGIN_MS
        val notice = closedNotice?.invoke(gaveUp, state.rivalName.orEmpty())
            ?: if (gaveUp) NoticeText(R.string.nearby_lost_title, stringResource(R.string.online_lost_text))
            else NoticeText(R.string.online_rival_closed_title, stringResource(R.string.online_rival_closed_text, state.rivalName.orEmpty()))
        Notice(notice.title, notice.text, onExit, mode.exitLabel)
        return
    }
    RemoteGame(session, state, mode, onLobbyBack = onLobbyBack, onExit = onExit) { stage ->
        if (lobby != null) lobby(stage)
        else if (stage == Stage.Hosting) HostRoom(game.room, onCancel = onLobbyBack)
        else Waiting(R.string.online_title, stringResource(R.string.online_entering, game.room.code), onLobbyBack)
    }
}

/** El modo en línea de [RemoteGame]; los demás parámetros ajustan lo propio de una partida de torneo. */
internal fun onlineMode(
    game: OnlineGame,
    @StringRes title: Int = R.string.online_title,
    @StringRes lostText: Int = R.string.online_lost_text,
    rematch: Boolean = true,
    @StringRes exitLabel: Int = R.string.back_to_menu,
    @StringRes overExitLabel: Int = R.string.menu,
    abandonText: (@Composable (NearbyState) -> String)? = null,
    rivalAbandoned: (@Composable (NearbyState) -> NoticeText)? = null,
) = RemoteMode(
    title = title,
    reconnectWindowMs = ONLINE_RECONNECT_WINDOW_MS,
    lostText = lostText,
    reconnectTitle = { state ->
        val online by game.transport.online.collectAsState()
        val reachable by game.transport.reachable.collectAsState()
        // En un corte silencioso este dispositivo sigue creyéndose en línea: se prueba si el servidor
        // contesta, para no culpar al otro cuando el que no llega es este.
        LaunchedEffect(online) {
            while (online) {
                game.transport.probeServer()
                delay(PROBE_EVERY_MS)
            }
        }
        if (online && reachable) stringResource(R.string.online_reconnecting_rival, state.rivalName.orEmpty())
        else stringResource(R.string.online_reconnecting_self)
    },
    reconnectLeft = { seconds -> stringResource(R.string.online_reconnecting_left, "%d:%02d".format(seconds / 60, seconds % 60)) },
    // En línea el transporte no falla al anunciar ni al buscar; queda el texto general.
    failureText = { stringResource(R.string.online_server_error) },
    rematch = rematch,
    exitLabel = exitLabel,
    overExitLabel = overExitLabel,
    abandonText = abandonText,
    rivalAbandoned = rivalAbandoned,
)

private const val PROBE_EVERY_MS = 3_000L

/** La sala del anfitrión: el código grande para compartir, las reglas y la espera. */
@Composable
private fun HostRoom(room: Room, onCancel: () -> Unit) {
    Screen(R.string.online_room_title, onCancel) {
        Text(stringResource(R.string.online_room_code_hint), style = MaterialTheme.typography.bodyLarge)
        Text(
            room.code,
            style = MaterialTheme.typography.displayMedium.copy(fontFamily = FontFamily.Monospace, letterSpacing = 6.sp),
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics {
                heading()
                // Letra por letra, para que el lector de pantalla no lo lea como una palabra.
                contentDescription = room.code.toList().joinToString(" ")
            },
        )
        // Con poca altura (horizontal) «Cancelar sala» va al lado de «Compartir»: abajo quedaría fuera
        // de la pantalla.
        val short = LocalConfiguration.current.screenHeightDp < 480
        if (short) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShareButton(room, Modifier.weight(1f))
                CancelRoomButton(onCancel, Modifier.weight(1f))
            }
        } else ShareButton(room, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator()
            Text(
                stringResource(R.string.online_room_waiting),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        RulesCard(room.config)
        if (!short) CancelRoomButton(onCancel, Modifier.fillMaxWidth())
    }
}

@Composable
private fun ShareButton(room: Room, modifier: Modifier) {
    val context = LocalContext.current
    Button(onClick = { shareCode(context, room.code) }, modifier = modifier.heightIn(min = 52.dp)) {
        Text(stringResource(R.string.online_share))
    }
}

@Composable
private fun CancelRoomButton(onCancel: () -> Unit, modifier: Modifier) {
    OutlinedButton(onClick = onCancel, modifier = modifier.heightIn(min = 52.dp)) {
        Text(stringResource(R.string.online_cancel_room))
    }
}

private fun shareCode(context: Context, code: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, context.getString(R.string.online_share_text, code))
    }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.online_share_title)))
}

// -------------------------------------------------------------------- Detalles

@Composable
internal fun EmulatorNote(setup: OnlineSetup.Ready) {
    setup.emulatorHost?.let {
        Text(stringResource(R.string.online_emulator, it), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun ErrorText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Si hay una red con internet, al día con los cambios de red. */
@Composable
internal fun rememberInternet(): Boolean {
    val context = LocalContext.current
    var internet by remember { mutableStateOf(hasInternet(context)) }
    DisposableEffect(context) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                internet = hasInternet(context)
            }

            override fun onLost(network: Network) {
                internet = hasInternet(context)
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                internet = hasInternet(context)
            }
        }
        runCatching { manager?.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { manager?.unregisterNetworkCallback(callback) } }
    }
    return internet
}

private fun hasInternet(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
