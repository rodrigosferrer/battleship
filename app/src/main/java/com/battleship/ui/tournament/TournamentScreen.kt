package com.battleship.ui.tournament

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.battleship.R
import com.battleship.engine.GameConfig
import com.battleship.online.MatchStatus
import com.battleship.online.OnlineFirebase
import com.battleship.online.OnlineSetup
import com.battleship.online.RoomCode
import com.battleship.online.Tournament
import com.battleship.online.TournamentJoin
import com.battleship.online.TournamentMatch
import com.battleship.online.TournamentPlayer
import com.battleship.online.TournamentService
import com.battleship.online.TournamentState
import com.battleship.online.onlineName
import com.battleship.ui.Screen
import com.battleship.ui.game.ConfirmDialog
import com.battleship.ui.game.Variant
import com.battleship.ui.isLandscape
import com.battleship.ui.online.EmulatorNote
import com.battleship.ui.online.ErrorText
import com.battleship.ui.online.OnlineAccounts
import com.battleship.ui.online.SignIn
import com.battleship.ui.online.rememberInternet
import com.battleship.ui.online.serverCall
import com.battleship.ui.remote.Notice
import com.battleship.ui.remote.OnLifecycle
import com.battleship.ui.remote.RulesCard
import com.battleship.ui.remote.Waiting
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private enum class Page { List, Create, Join, Detail }

/**
 * Torneos: una liga de todos contra todos de 3 a 8 jugadores. Como «Jugar en línea», si Firebase no
 * está configurado o no hay internet lo dice y vuelve al menú, y sin sesión pide iniciarla con
 * Google. Con sesión se ven los torneos propios, se crea uno (con nombre, reglas y un código de 6
 * letras para compartir) o se anota en uno con el código; adentro, la inscripción, la tabla de
 * posiciones al día y, cerrado, la tabla final con el campeón.
 */
@Composable
fun TournamentsScreen(playerName: String, onExit: () -> Unit) {
    val context = LocalContext.current
    var page by rememberSaveable { mutableStateOf(Page.List) }
    var code by rememberSaveable { mutableStateOf<String?>(null) }
    when (val setup = remember { OnlineFirebase.setup(context) }) {
        OnlineSetup.NotConfigured ->
            Notice(R.string.online_not_configured_title, stringResource(R.string.tournaments_not_configured_text), onExit)
        is OnlineSetup.Ready -> {
            if (!rememberInternet()) {
                Notice(R.string.online_offline_title, stringResource(R.string.tournaments_offline_text), onExit)
                return
            }
            val account = remember(setup) { OnlineAccounts.get(setup) }
            val current by account.account.collectAsState()
            val signedIn = current
            if (signedIn == null) {
                SignIn(setup, account, onExit, title = R.string.tournaments, text = R.string.tournaments_sign_in_text)
                return
            }
            val name = onlineName(playerName, signedIn.googleName, stringResource(R.string.nearby_default_name))
            val service = remember(setup) { TournamentService(setup.database, setup.auth) }
            val toList = { page = Page.List }
            val open = { opened: String ->
                code = opened
                page = Page.Detail
            }
            val opened = code
            when {
                page == Page.Create -> {
                    BackHandler(onBack = toList)
                    CreateTournament(service, name, onCreated = open, onBack = toList)
                }
                page == Page.Join -> {
                    BackHandler(onBack = toList)
                    JoinTournament(service, name, onJoined = open, onBack = toList)
                }
                page == Page.Detail && opened != null -> {
                    BackHandler(onBack = toList)
                    TournamentDetail(service, opened, signedIn.uid, onBack = toList)
                }
                else -> TournamentList(setup, service, name, onCreate = { page = Page.Create }, onJoin = { page = Page.Join }, onOpen = open, onBack = onExit)
            }
        }
    }
}

// -------------------------------------------------------------------- Lista, crear y anotarse

@Composable
private fun TournamentList(
    setup: OnlineSetup.Ready,
    service: TournamentService,
    name: String,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
) {
    var attempt by remember { mutableIntStateOf(0) }
    var mine by remember { mutableStateOf<List<Tournament>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        failed = false
        val found = serverCall { service.mine() }
        if (found != null) mine = found else failed = true
    }
    Screen(R.string.tournaments, onBack) {
        EmulatorNote(setup)
        Text(stringResource(R.string.tournaments_hint), style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onCreate, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.tournaments_create))
        }
        OutlinedButton(onClick = onJoin, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.tournaments_join))
        }
        Text(stringResource(R.string.tournaments_playing_as, name), style = MaterialTheme.typography.bodyMedium)
        SectionTitle(stringResource(R.string.tournaments_mine))
        val list = mine
        when {
            failed -> {
                ErrorText(stringResource(R.string.online_server_error))
                OutlinedButton(onClick = { attempt++ }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.retry))
                }
            }
            list == null -> Loading(stringResource(R.string.tournaments_loading))
            list.isEmpty() -> Text(stringResource(R.string.tournaments_none), style = MaterialTheme.typography.bodyLarge)
            else -> list.forEach { tournament ->
                Card(Modifier.fillMaxWidth().clickable { onOpen(tournament.code) }) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tournament.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            stringResource(
                                R.string.tournament_list_item,
                                stringResource(tournament.state.label),
                                pluralStringResource(R.plurals.tournament_players, tournament.players.size, tournament.players.size),
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (tournament.ownerUid == service.myUid) {
                            Text(stringResource(R.string.tournament_mine), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

private val TournamentState.label: Int
    @StringRes get() = when (this) {
        TournamentState.SIGNUP -> R.string.tournament_state_signup
        TournamentState.PLAYING -> R.string.tournament_state_playing
        TournamentState.CLOSED -> R.string.tournament_state_closed
    }

@Composable
private fun CreateTournament(service: TournamentService, playerName: String, onCreated: (String) -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var repeat by rememberSaveable { mutableStateOf(false) }
    var touch by rememberSaveable { mutableStateOf(false) }
    var salvo by rememberSaveable { mutableStateOf(false) }
    var hide by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<Int?>(null) }
    Screen(R.string.tournaments_create, onBack) {
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it.take(Tournament.MAX_NAME_LENGTH)
                error = null
            },
            label = { Text(stringResource(R.string.tournament_name_label)) },
            singleLine = true,
            isError = error == R.string.tournament_name_missing,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.variants), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.tournament_rules_hint), style = MaterialTheme.typography.bodyMedium)
        Variant(R.string.variant_repeat, R.string.variant_repeat_detail, repeat) { repeat = it }
        Variant(R.string.variant_touch, R.string.variant_touch_detail, touch) { touch = it }
        Variant(R.string.variant_salvo, R.string.variant_salvo_detail, salvo) { salvo = it }
        Variant(R.string.variant_hide, R.string.variant_hide_detail, hide) { hide = it }
        error?.let { ErrorText(stringResource(it)) }
        Button(
            onClick = {
                if (name.isBlank()) error = R.string.tournament_name_missing
                else {
                    busy = true
                    error = null
                    val config = GameConfig(repeatTurnOnHit = repeat, shipsCanTouch = touch, salvo = salvo, hideUnfoundShips = hide)
                    scope.launch {
                        val code = serverCall { service.create(name, config, playerName) }
                        busy = false
                        if (code != null) onCreated(code) else error = R.string.online_server_error
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp),
        ) { Text(stringResource(R.string.tournament_create_button)) }
        if (busy) CircularProgressIndicator()
    }
}

@Composable
private fun JoinTournament(service: TournamentService, playerName: String, onJoined: (String) -> Unit, onBack: () -> Unit) {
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
                    val result = serverCall { service.join(input, playerName) }
                    busy = false
                    when (result) {
                        is TournamentJoin.Joined -> onJoined(result.code)
                        TournamentJoin.NotFound -> error = R.string.tournament_join_not_found
                        TournamentJoin.Started -> error = R.string.tournament_join_started
                        TournamentJoin.Full -> error = R.string.tournament_join_full
                        null -> error = R.string.online_server_error
                    }
                }
            }
        }
    }
    Screen(R.string.tournaments_join, onBack) {
        Text(stringResource(R.string.tournament_join_hint), style = MaterialTheme.typography.bodyLarge)
        OutlinedTextField(
            value = input,
            onValueChange = {
                input = it.uppercase().take(12)
                error = null
            },
            label = { Text(stringResource(R.string.tournament_code_label)) },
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
        Text(stringResource(R.string.tournaments_playing_as, playerName), style = MaterialTheme.typography.bodyMedium)
        Button(onClick = { join() }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.tournament_join_button))
        }
        if (busy) CircularProgressIndicator()
    }
}

// -------------------------------------------------------------------- El torneo

private sealed interface Watched {
    data object Loading : Watched
    data object Gone : Watched
    data class Open(val tournament: Tournament) : Watched
}

private enum class Ask { Start, Leave, Delete, Close }

@Composable
private fun TournamentDetail(service: TournamentService, code: String, myUid: String, onBack: () -> Unit) {
    val watched by produceState<Watched>(Watched.Loading, service, code) {
        service.watch(code).collect { value = if (it == null) Watched.Gone else Watched.Open(it) }
    }
    // Conectado mientras el torneo está abierto en pantalla; no con la app en segundo plano.
    var presence by remember { mutableStateOf<AutoCloseable?>(null) }
    DisposableEffect(service, code) {
        presence = service.present(code)
        onDispose {
            presence?.close()
            presence = null
        }
    }
    val activity = LocalActivity.current as? ComponentActivity
    OnLifecycle(activity ?: LocalLifecycleOwner.current) { event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> if (activity?.isChangingConfigurations != true) {
                presence?.close()
                presence = null
            }
            Lifecycle.Event.ON_START -> if (presence == null) presence = service.present(code)
            else -> Unit
        }
    }

    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    // Salí o lo borré yo: al dejar de verlo se vuelve a la lista, sin aviso.
    var leaving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var ask by remember { mutableStateOf<Ask?>(null) }
    var kicking by remember { mutableStateOf<TournamentPlayer?>(null) }
    fun run(exits: Boolean = false, call: suspend () -> Int?) {
        busy = true
        error = null
        leaving = exits
        scope.launch {
            val result = serverCall { Result.success(call()) }
            busy = false
            when {
                result == null -> {
                    leaving = false
                    error = R.string.online_server_error
                }
                result.getOrNull() != null -> {
                    leaving = false
                    error = result.getOrNull()
                }
                exits -> onBack()
            }
        }
    }

    when (val state = watched) {
        Watched.Loading -> Waiting(R.string.tournament_title, stringResource(R.string.tournament_opening, code), onBack)
        Watched.Gone -> {
            if (leaving) Waiting(R.string.tournament_title, stringResource(R.string.tournament_opening, code), onBack)
            else Screen(R.string.tournament_gone_title, onBack) {
                Text(
                    stringResource(R.string.tournament_gone_text),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                Button(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.tournament_back_to_list))
                }
            }
        }
        is Watched.Open -> {
            val tournament = state.tournament
            val owner = tournament.ownerUid == myUid
            val actions = TournamentActions(
                busy = busy,
                error = error,
                onStart = { ask = Ask.Start },
                onLeave = { ask = Ask.Leave },
                onDelete = { ask = Ask.Delete },
                onClose = { ask = Ask.Close },
                onKick = { kicking = it },
            )
            when (tournament.state) {
                TournamentState.SIGNUP -> Signup(tournament, myUid, owner, actions, onBack)
                TournamentState.PLAYING, TournamentState.CLOSED -> League(tournament, myUid, owner, actions, onBack)
            }
            val players = tournament.players.size
            when (ask) {
                Ask.Start -> ConfirmDialog(
                    title = stringResource(R.string.tournament_start_title),
                    text = pluralStringResource(R.plurals.tournament_start_text, players * (players - 1) / 2, players, players * (players - 1) / 2),
                    confirm = stringResource(R.string.tournament_start),
                    onConfirm = {
                        ask = null
                        run { if (service.start(code)) null else R.string.tournament_start_too_few }
                    },
                    onDismiss = { ask = null },
                )
                Ask.Leave -> ConfirmDialog(
                    title = stringResource(R.string.tournament_leave_title),
                    text = stringResource(R.string.tournament_leave_text),
                    confirm = stringResource(R.string.tournament_leave),
                    onConfirm = {
                        ask = null
                        run(exits = true) { service.leave(code); null }
                    },
                    onDismiss = { ask = null },
                )
                Ask.Delete -> ConfirmDialog(
                    title = stringResource(if (tournament.state == TournamentState.CLOSED) R.string.tournament_delete_title else R.string.tournament_cancel_title),
                    text = stringResource(if (tournament.state == TournamentState.CLOSED) R.string.tournament_delete_text else R.string.tournament_cancel_text),
                    confirm = stringResource(if (tournament.state == TournamentState.CLOSED) R.string.tournament_delete else R.string.tournament_cancel),
                    onConfirm = {
                        ask = null
                        run(exits = true) { service.delete(code); null }
                    },
                    onDismiss = { ask = null },
                )
                Ask.Close -> ConfirmDialog(
                    title = stringResource(R.string.tournament_close_title),
                    text = stringResource(R.string.tournament_close_text),
                    confirm = stringResource(R.string.tournament_close),
                    onConfirm = {
                        ask = null
                        run { service.close(code); null }
                    },
                    onDismiss = { ask = null },
                )
                null -> Unit
            }
            kicking?.let { player ->
                ConfirmDialog(
                    title = stringResource(R.string.tournament_kick_title, player.name),
                    text = stringResource(R.string.tournament_kick_text, player.name),
                    confirm = stringResource(R.string.tournament_kick),
                    onConfirm = {
                        kicking = null
                        run { service.kick(code, player.uid); null }
                    },
                    onDismiss = { kicking = null },
                )
            }
        }
    }
}

private class TournamentActions(
    val busy: Boolean,
    @StringRes val error: Int?,
    val onStart: () -> Unit,
    val onLeave: () -> Unit,
    val onDelete: () -> Unit,
    val onClose: () -> Unit,
    val onKick: (TournamentPlayer) -> Unit,
)

/**
 * Las dos mitades del torneo: una debajo de la otra en vertical; lado a lado, cada una con su
 * desplazamiento, en horizontal.
 */
@Composable
private fun TwoPanes(onBack: () -> Unit, first: @Composable ColumnScope.() -> Unit, second: @Composable ColumnScope.() -> Unit) {
    if (!isLandscape()) {
        Screen(R.string.tournament_title, onBack) {
            first()
            second()
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        TextButton(onClick = onBack, modifier = Modifier.padding(start = 8.dp)) { Text(stringResource(R.string.back)) }
        Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            listOf(first, second).forEach { pane ->
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = pane,
                )
            }
        }
    }
}

@Composable
private fun Header(tournament: Tournament) {
    Text(
        tournament.name,
        style = MaterialTheme.typography.headlineSmall,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() },
    )
    Text(
        stringResource(
            R.string.tournament_list_item,
            stringResource(tournament.state.label),
            pluralStringResource(R.plurals.tournament_players, tournament.players.size, tournament.players.size),
        ),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** Inscripción: el código para compartir, los anotados y, para quien organiza, sacar y empezar. */
@Composable
private fun Signup(tournament: Tournament, myUid: String, owner: Boolean, actions: TournamentActions, onBack: () -> Unit) {
    val context = LocalContext.current
    TwoPanes(
        onBack,
        first = {
            Header(tournament)
            Text(
                stringResource(if (owner) R.string.tournament_code_hint else R.string.tournament_code_hint_player),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                tournament.code,
                style = MaterialTheme.typography.displayMedium.copy(fontFamily = FontFamily.Monospace, letterSpacing = 6.sp),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics {
                    // Letra por letra, para que el lector de pantalla no lo lea como una palabra.
                    contentDescription = tournament.code.toList().joinToString(" ")
                },
            )
            Button(
                onClick = { shareCode(context, tournament) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text(stringResource(R.string.tournament_share)) }
            RulesCard(tournament.config)
        },
        second = {
            SectionTitle(stringResource(R.string.tournament_enrolled, tournament.players.size, Tournament.MAX_PLAYERS))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    tournament.players.forEach { player ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OnlineDot(player.uid in tournament.online)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    playerLabel(player, myUid),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (player.uid == myUid) FontWeight.Bold else null,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (player.uid == tournament.ownerUid) {
                                    Text(stringResource(R.string.tournament_organizer), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (owner && player.uid != myUid) {
                                TextButton(onClick = { actions.onKick(player) }, enabled = !actions.busy) {
                                    Text(stringResource(R.string.tournament_kick))
                                }
                            }
                        }
                    }
                }
            }
            Text(stringResource(R.string.tournament_online_legend), style = MaterialTheme.typography.bodySmall)
            actions.error?.let { ErrorText(stringResource(it)) }
            if (owner) {
                val enough = tournament.players.size >= Tournament.MIN_PLAYERS
                if (!enough) Text(stringResource(R.string.tournament_need_players), style = MaterialTheme.typography.bodyLarge)
                Button(
                    onClick = actions.onStart,
                    enabled = enough && !actions.busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text(stringResource(R.string.tournament_start)) }
                OutlinedButton(onClick = actions.onDelete, enabled = !actions.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.tournament_cancel))
                }
            } else {
                Text(
                    stringResource(R.string.tournament_waiting_start),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                OutlinedButton(onClick = actions.onLeave, enabled = !actions.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.tournament_leave))
                }
            }
            if (actions.busy) CircularProgressIndicator()
        },
    )
}

/** En juego o cerrado: la tabla, las partidas propias y, para quien organiza, cerrar o borrar. */
@Composable
private fun League(tournament: Tournament, myUid: String, owner: Boolean, actions: TournamentActions, onBack: () -> Unit) {
    val closed = tournament.state == TournamentState.CLOSED
    val matches = tournament.matches
    TwoPanes(
        onBack,
        first = {
            Header(tournament)
            if (closed) Champion(tournament)
            SectionTitle(stringResource(if (closed) R.string.tournament_standings_final else R.string.tournament_standings))
            StandingsTable(tournament, myUid)
            Text(
                stringResource(R.string.tournament_progress, matches.count { it.status == MatchStatus.CONFIRMED }, matches.size),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(stringResource(R.string.tournament_cols_legend), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.tournament_online_legend), style = MaterialTheme.typography.bodySmall)
        },
        second = {
            SectionTitle(stringResource(R.string.tournament_my_matches))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    val mine = matches.filter { it.includes(myUid) }
                    mine.forEachIndexed { index, match ->
                        if (index > 0) HorizontalDivider()
                        MatchRow(match, myUid, closed)
                    }
                }
            }
            RulesCard(tournament.config)
            actions.error?.let { ErrorText(stringResource(it)) }
            if (owner) {
                OutlinedButton(
                    onClick = if (closed) actions.onDelete else actions.onClose,
                    enabled = !actions.busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(if (closed) R.string.tournament_delete else R.string.tournament_close)) }
            }
            if (actions.busy) CircularProgressIndicator()
        },
    )
}

@Composable
private fun Champion(tournament: Tournament) {
    val champions = tournament.champions
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (champions.isEmpty()) {
                Text(stringResource(R.string.tournament_no_champion), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            } else {
                Text(
                    stringResource(if (champions.size == 1) R.string.tournament_champion else R.string.tournament_champions),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                champions.forEach { champion ->
                    Text(
                        "🏆 ${champion.name}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun StandingsTable(tournament: Tournament, myUid: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            TableRow(
                position = stringResource(R.string.tournament_col_position),
                name = stringResource(R.string.tournament_col_player),
                played = stringResource(R.string.tournament_col_played),
                won = stringResource(R.string.tournament_col_won),
                lost = stringResource(R.string.tournament_col_lost),
                accuracy = stringResource(R.string.tournament_col_accuracy),
                online = null,
                bold = false,
                header = true,
                modifier = Modifier.clearAndSetSemantics {},
            )
            tournament.standings.forEach { row ->
                val player = tournament.player(row.uid) ?: return@forEach
                val accuracy = row.accuracy?.let { stringResource(R.string.tournament_accuracy, (it * 100).roundToInt()) }
                    ?: stringResource(R.string.tournament_no_accuracy)
                val online = player.uid in tournament.online
                val name = playerLabel(player, myUid)
                val description = stringResource(
                    R.string.tournament_row_description,
                    row.position, name, row.played, row.won, row.lost, accuracy,
                    stringResource(if (online) R.string.tournament_online else R.string.tournament_offline),
                )
                HorizontalDivider()
                TableRow(
                    position = row.position.toString(),
                    name = name,
                    played = row.played.toString(),
                    won = row.won.toString(),
                    lost = row.lost.toString(),
                    accuracy = accuracy,
                    online = online,
                    bold = player.uid == myUid,
                    header = false,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = description },
                )
            }
        }
    }
}

@Composable
private fun TableRow(
    position: String,
    name: String,
    played: String,
    won: String,
    lost: String,
    accuracy: String,
    online: Boolean?,
    bold: Boolean,
    header: Boolean,
    modifier: Modifier,
) {
    val style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyLarge
    val weight = if (bold) FontWeight.Bold else null
    Row(modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(position, style = style, fontWeight = weight, maxLines = 1, modifier = Modifier.width(30.dp))
        Box(Modifier.width(18.dp)) { if (online != null) OnlineDot(online) }
        Text(name, style = style, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        listOf(played to 32, won to 28, lost to 28, accuracy to 56).forEach { (text, width) ->
            Text(text, style = style, fontWeight = weight, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.width(width.dp))
        }
    }
}

@Composable
private fun MatchRow(match: TournamentMatch, myUid: String, closed: Boolean) {
    val rival = match.rivalOf(myUid)
    val mine = if (match.a.uid == myUid) match.reportA else match.reportB
    val status = when (match.status) {
        MatchStatus.PENDING -> stringResource(if (closed) R.string.tournament_match_unplayed else R.string.tournament_match_pending)
        MatchStatus.UNCONFIRMED ->
            if (closed) stringResource(R.string.tournament_match_not_counted)
            else if (mine != null) stringResource(R.string.tournament_match_unconfirmed_rival, rival.name)
            else stringResource(R.string.tournament_match_unconfirmed_mine)
        MatchStatus.DISPUTED -> stringResource(R.string.tournament_match_disputed)
        MatchStatus.CONFIRMED ->
            if (match.winner?.uid == myUid) stringResource(R.string.tournament_match_won)
            else stringResource(R.string.tournament_match_lost, rival.name)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
        Text(
            stringResource(R.string.tournament_match_vs, rival.name),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            status,
            style = MaterialTheme.typography.bodyMedium,
            color = if (match.status == MatchStatus.CONFIRMED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

// -------------------------------------------------------------------- Detalles

@Composable
private fun playerLabel(player: TournamentPlayer, myUid: String): String =
    if (player.uid == myUid) stringResource(R.string.tournament_you, player.name) else player.name

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp).semantics { heading() })
}

@Composable
private fun Loading(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator()
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Punto lleno: tiene el torneo abierto ahora. Vacío: no. */
@Composable
private fun OnlineDot(online: Boolean) {
    val description = stringResource(if (online) R.string.tournament_online else R.string.tournament_offline)
    val color = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(12.dp)
            .then(if (online) Modifier.background(color, CircleShape) else Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape))
            .semantics { contentDescription = description },
    )
}

private fun shareCode(context: Context, tournament: Tournament) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, context.getString(R.string.tournament_share_text, tournament.name, tournament.code))
    }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.tournament_share_title)))
}
