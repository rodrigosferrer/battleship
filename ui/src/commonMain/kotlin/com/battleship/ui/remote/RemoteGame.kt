package com.battleship.ui.remote

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.battleship.BackHandler
import com.battleship.elapsedMs
import com.battleship.res.*
import org.jetbrains.compose.resources.StringResource
import com.battleship.engine.BoardSize
import com.battleship.engine.GameConfig
import com.battleship.engine.TurnTimer
import com.battleship.engine.GameState
import com.battleship.engine.Player
import com.battleship.engine.SalvoReport
import com.battleship.nearby.EndReason
import com.battleship.nearby.Link
import com.battleship.nearby.NearbySession
import com.battleship.nearby.NearbyState
import com.battleship.nearby.Stage
import com.battleship.nearby.TransportEvent
import com.battleship.nearby.TurnClock
import com.battleship.theme.BattleOutcome
import com.battleship.ui.LocalPauseButtons
import com.battleship.ui.PauseButtons
import com.battleship.ui.Screen
import com.battleship.ui.game.label
import com.battleship.ui.isLandscape
import com.battleship.ui.pausedExcept
import com.battleship.ui.shownName
import com.battleship.ui.game.BattleScreen
import com.battleship.ui.game.markKey
import com.battleship.ui.game.myShots
import com.battleship.ui.game.ConfirmDialog
import com.battleship.ui.game.FinalBoards
import com.battleship.ui.game.GameOverScreen
import com.battleship.ui.game.PlacementScreen
import com.battleship.ui.game.PlayerSummary
import kotlinx.coroutines.delay

/**
 * Tiempo para ver el último tiro antes de la pantalla final: la espera previa al efecto (280 ms)
 * más el efecto de tiro más largo de los temas (hundido en Naval, 1,8 s), para que no se corte.
 */
private const val FINISH_DELAY_MS = 2600L
private const val DRAW_NOTICE_MS = 3500L

/**
 * Lo que cambia entre los modos que juegan una [NearbySession] contra otro dispositivo (dos
 * dispositivos cercanos o en línea): el título de las esperas, el plazo de reconexión y los textos
 * de la reconexión y de la conexión perdida.
 */
class RemoteMode(
    val title: StringResource,
    /** El mismo plazo que usa la sesión ([com.battleship.nearby.Timing.reconnectWindowMs]). */
    val reconnectWindowMs: Long,
    val lostText: StringResource,
    /** Título del aviso de reconexión. */
    val reconnectTitle: @Composable (NearbyState) -> String,
    /** Detalle del aviso de reconexión, con los segundos que quedan. */
    val reconnectLeft: @Composable (seconds: Int) -> String,
    /** Texto del final por falla del transporte ([EndReason.TRANSPORT_FAILED]). */
    val failureText: @Composable (TransportEvent.Failure?) -> String,
    /** Texto del final entre versiones distintas ([EndReason.VERSION_MISMATCH]). */
    val versionText: StringResource = Res.string.nearby_version_text,
    /** Si la pantalla final ofrece la revancha (en una partida de torneo, no). */
    val rematch: Boolean = true,
    /** El botón con el que se sale de un aviso y de la pantalla final. */
    val exitLabel: StringResource = Res.string.back_to_menu,
    val overExitLabel: StringResource = Res.string.menu,
    /** Texto del diálogo de abandono; null: el general. */
    val abandonText: (@Composable (NearbyState) -> String)? = null,
    /** El aviso cuando el rival abandona; null: el general («ganaste por abandono»). */
    val rivalAbandoned: (@Composable (NearbyState) -> NoticeText)? = null,
)

/** Título y texto de un aviso ([Notice]). */
class NoticeText(val title: StringResource, val text: String)

/** Etapas de la sala, propias de cada modo; el resto de la partida es común. */
internal fun Stage.isLobby(): Boolean = when (this) {
    Stage.Idle, Stage.Hosting, is Stage.Browsing, is Stage.Requesting, is Stage.Verifying -> true
    else -> false
}

/** El estado con los nombres como se muestran ([shownName]). */
@Composable
private fun NearbyState.withShownNames(): NearbyState =
    copy(myName = shownName(myName), rivalName = rivalName?.let { shownName(it) })

/**
 * La partida contra otro dispositivo, desde que el invitado espera las reglas hasta el final:
 * reglas, colocación, batalla, final con revancha, abandono y la pausa mientras se reconecta.
 * [lobby] dibuja las etapas de la sala ([isLobby]); [onLobbyBack] es «atrás» en la sala.
 */
@Composable
fun RemoteGame(
    session: NearbySession,
    received: NearbyState,
    mode: RemoteMode,
    onLobbyBack: () -> Unit,
    onExit: () -> Unit,
    lobby: @Composable (Stage) -> Unit,
) {
    val state = received.withShownNames()
    val buttons = remember { PauseButtons() }
    var abandoning by rememberSaveable { mutableStateOf(false) }
    val rival = state.rivalName.orEmpty()
    val stage = state.stage
    val inGame = when (stage) {
        Stage.AwaitingRules, Stage.Rules, is Stage.Placing, Stage.Ready, is Stage.Battle -> true
        else -> false
    }

    // Un diálogo de abandono que quedó abierto no reaparece en la partida siguiente.
    LaunchedEffect(inGame) { if (!inGame) abandoning = false }

    BackHandler {
        when {
            stage == Stage.Idle || stage is Stage.Over || stage == Stage.RivalAbandoned || stage is Stage.Ended -> onExit()
            stage.isLobby() -> onLobbyBack()
            else -> abandoning = true
        }
    }

    val reconnecting = state.link == Link.RECONNECTING
    // Durante el turno del rival el aviso no tapa el tablero rival: las marcas de los próximos
    // disparos son locales y se pueden seguir haciendo sin conexión.
    val marking = stage is Stage.Battle && stage.pending == null &&
        stage.state.currentPlayer.let { it != null && it != state.me }
    val paused = reconnecting && !marking
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = .6f)
    SideEffect { buttons.paused = paused }
    Box(buttons.track(Modifier.fillMaxSize())) {
        CompositionLocalProvider(LocalPauseButtons provides buttons) {
            Box(
                Modifier.fillMaxSize().then(if (paused) Modifier.pausedExcept(buttons, scrim) else Modifier),
                contentAlignment = Alignment.TopCenter,
            ) {
                when (stage) {
                    Stage.Idle, Stage.Hosting, is Stage.Browsing, is Stage.Requesting, is Stage.Verifying -> lobby(stage)
                    Stage.AwaitingRules -> Waiting(mode.title, stringResource(Res.string.nearby_awaiting_rules, rival)) { abandoning = true }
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
                    Stage.Ready -> Waiting(mode.title, stringResource(Res.string.nearby_waiting_rival, rival)) { abandoning = true }
                    is Stage.Battle -> key(state.game) {
                        RemoteBattle(session, state, stage.state, stage.pending != null, stage.lastReport, stage.incoming, timedOut = stage.timedOut) {
                            abandoning = true
                        }
                    }
                    is Stage.Over -> key(state.game) { RemoteOver(session, state, stage, mode, onExit) }
                    Stage.RivalAbandoned -> {
                        val notice = mode.rivalAbandoned?.invoke(state)
                            ?: NoticeText(Res.string.nearby_won_abandon_title, stringResource(Res.string.nearby_won_abandon_text, rival))
                        Notice(notice.title, notice.text, onExit, mode.exitLabel)
                    }
                    is Stage.Ended -> when (stage.reason) {
                        EndReason.CONNECTION_LOST -> Notice(Res.string.nearby_lost_title, stringResource(mode.lostText), onExit, mode.exitLabel)
                        EndReason.VERSION_MISMATCH -> Notice(Res.string.nearby_version_title, stringResource(mode.versionText), onExit, mode.exitLabel)
                        EndReason.TRANSPORT_FAILED -> Notice(Res.string.nearby_failed_title, mode.failureText(stage.failure), onExit, mode.exitLabel)
                        EndReason.RIVAL_LEFT ->
                            Notice(Res.string.nearby_rival_left_title, stringResource(Res.string.nearby_rival_left_text, rival), onExit, mode.exitLabel)
                    }
                }
            }
        }
        if (reconnecting) Reconnecting(mode, state, buttons.areas, modal = !marking)
    }

    if (abandoning && inGame) {
        ConfirmDialog(
            title = stringResource(Res.string.abandon_title),
            // Sin enlace el aviso de abandono no puede salir: el otro no gana, la partida queda sin ganador.
            text = mode.abandonText?.invoke(state) ?: stringResource(
                if (state.link == Link.CONNECTED) Res.string.nearby_abandon_text else Res.string.nearby_abandon_offline_text,
                rival,
            ),
            confirm = stringResource(Res.string.abandon),
            onConfirm = {
                abandoning = false
                onExit()
            },
            onDismiss = { abandoning = false },
        )
    }
}

// -------------------------------------------------------------------- Avisos

/** Pantalla final con un mensaje y la vuelta al menú. */
@Composable
fun Notice(title: StringResource, text: String, onMenu: () -> Unit, button: StringResource = Res.string.back_to_menu) {
    Screen(title, onMenu) {
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Button(onClick = onMenu, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(button))
        }
    }
}

@Composable
fun Waiting(title: StringResource, text: String, onCancel: () -> Unit) {
    Screen(title, onCancel) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator()
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(Res.string.cancel))
        }
    }
}

/**
 * El aviso mientras se intenta reconectar. Si es [modal], la partida queda en pausa ([pausedExcept]).
 * Si no (turno del rival), deja tocar el tablero rival para marcar. Nunca tapa [buttons], las áreas
 * de «Silenciar» y «Abandonar».
 */
@Composable
private fun BoxScope.Reconnecting(mode: RemoteMode, state: NearbyState, buttons: List<Rect>, modal: Boolean) {
    // Una partida retomada espera lo que le quedaba al otro, no el plazo entero.
    val windowS = ((state.reconnectWindowMs ?: mode.reconnectWindowMs) / 1000).toInt()
    val since = remember { elapsedMs() }
    var left by remember { mutableIntStateOf(windowS) }
    LaunchedEffect(Unit) {
        while (left > 0) {
            delay(1000)
            left = (windowS - (elapsedMs() - since) / 1000).toInt().coerceAtLeast(0)
        }
    }
    val landscape = isLandscape()
    val below = with(LocalDensity.current) { (buttons.maxOfOrNull { it.bottom } ?: 0f).toDp() }
    var width by remember { mutableIntStateOf(0) }
    val beside = with(LocalDensity.current) { (buttons.maxOfOrNull { width - it.left } ?: 0f).coerceAtLeast(0f).toDp() }
    val measured = Modifier.matchParentSize().onSizeChanged { width = it.width }
    if (!modal) {
        // Arriba, sobre el encabezado de la batalla y sin velo: no tapa el tablero rival ni la fila de
        // mensajes (vertical, al lado de los botones) ni los mensajes de la columna lateral (horizontal,
        // debajo de los botones y encima del título). Textos cortos para que no crezca sobre lo que
        // hay debajo.
        Box(measured)
        Card(
            Modifier.align(if (landscape) Alignment.TopEnd else Alignment.TopStart)
                .padding(top = if (landscape) below else 0.dp, end = if (landscape) 0.dp else beside)
                .padding(horizontal = 12.dp, vertical = 2.dp)
                .then(if (landscape) Modifier.widthIn(max = 200.dp) else Modifier.widthIn(max = 520.dp).fillMaxWidth()),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(
                    mode.reconnectTitle(state),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                // Acá solo entra el tiempo; un lector de pantalla dice el detalle entero.
                val detail = mode.reconnectLeft(left)
                Text(
                    stringResource(Res.string.reconnecting_time, "${left / 60}:${(left % 60).toString().padStart(2, '0')}"),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.semantics { contentDescription = detail },
                )
            }
        }
        return
    }
    // Al lado de los botones en horizontal, debajo en vertical.
    Box(
        measured.padding(top = if (landscape) 0.dp else below, end = if (landscape) beside else 0.dp),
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
                    mode.reconnectTitle(state),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    mode.reconnectLeft(left),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

// -------------------------------------------------------------------- Reglas

@Composable
fun RulesCard(config: GameConfig) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(Res.string.nearby_rules), style = MaterialTheme.typography.titleMedium)
            RuleRow(Res.string.variant_repeat, config.repeatTurnOnHit)
            RuleRow(Res.string.variant_touch, config.shipsCanTouch)
            RuleRow(Res.string.variant_salvo, config.salvo)
            RuleRow(Res.string.variant_hide, config.hideUnfoundShips)
            // Las reglas nuevas solo se listan cuando no están en su valor por defecto.
            if (config.boardSize != BoardSize.CLASSIC) RuleValueRow(Res.string.rule_board_size, config.boardSize.label)
            if (config.specialShots) RuleRow(Res.string.rule_special_shots, true)
            if (config.turnTimer != TurnTimer.OFF) RuleValueRow(Res.string.rule_turn_timer, config.turnTimer.label)
        }
    }
}

@Composable
private fun RuleValueRow(name: StringResource, value: StringResource) {
    Row(Modifier.fillMaxWidth()) {
        Text(stringResource(name), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(stringResource(value), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun RuleRow(name: StringResource, on: Boolean) {
    Row(Modifier.fillMaxWidth()) {
        Text(stringResource(name), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            stringResource(if (on) Res.string.nearby_rule_on else Res.string.nearby_rule_off),
            style = MaterialTheme.typography.bodyLarge,
            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun RulesPreview(hostName: String, config: GameConfig, onPlace: () -> Unit, onAbandon: () -> Unit) {
    Screen(Res.string.nearby_rules, onAbandon) {
        Text(stringResource(Res.string.nearby_rules_hint, hostName), style = MaterialTheme.typography.bodyLarge)
        RulesCard(config)
        Button(onClick = onPlace, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(Res.string.nearby_place_fleet))
        }
    }
}

// -------------------------------------------------------------------- Partida

@Composable
private fun RemoteBattle(
    session: NearbySession,
    state: NearbyState,
    game: GameState,
    pending: Boolean,
    lastReport: SalvoReport?,
    incoming: SalvoReport?,
    finished: Boolean = false,
    timedOut: Boolean = false,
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
            title = { Text(stringResource(Res.string.nearby_draw_title)) },
            text = {
                Text(
                    if (game.firstPlayer == me) stringResource(Res.string.nearby_draw_you)
                    else stringResource(Res.string.nearby_draw_rival, rival),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            confirmButton = { TextButton(onClick = { drawSeen = true }) { Text(stringResource(Res.string.accept)) } },
        )
    }

    BattleScreen(
        playerName = state.myName,
        opponentName = rival,
        target = game.targetBoard(me),
        own = game.ownBoard(me).getOrNull() ?: return,
        ownFleet = game.fleet(me) ?: return,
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
            myTurn -> stringResource(Res.string.nearby_your_turn)
            else -> stringResource(Res.string.turn_of, rival)
        },
        incoming = incoming.takeIf { latest != null && !mineLast },
        incomingKey = game.history.size,
        status = when {
            pending -> stringResource(Res.string.nearby_waiting_result)
            !myTurn && !finished -> stringResource(Res.string.nearby_rival_aiming, rival)
            else -> null
        },
        // Marcas de los próximos disparos: locales, se borran solo cuando se resuelve un disparo
        // propio y se pueden hacer durante el turno del rival aunque se haya caído la conexión.
        selectionKey = markKey(game.history, me),
        canQueue = !myTurn && !pending && !finished && game.currentPlayer != null,
        myShots = game.myShots(me),
        secondsLeft = if (finished) null else secondsLeft(state.clock),
        ownClock = myTurn,
        // Hasta el próximo tiro propio: mientras sale y con su resultado.
        notice = if (timedOut && (pending || mineLast)) stringResource(Res.string.turn_timeout) else null,
        onSelection = session::aim,
        specials = game.specialsLeft(me).takeIf { game.config.specialShots },
        onSpecial = session::fireSpecial,
    )
}

/** Segundos que se ven del reloj del turno: descuenta en pantalla mientras corre. */
@Composable
private fun secondsLeft(clock: TurnClock?): Int? {
    if (clock == null) return null
    var left by remember(clock) { mutableLongStateOf(clock.leftMs) }
    if (clock.running) LaunchedEffect(clock) {
        val since = elapsedMs()
        while (left > 0) {
            delay(200)
            left = (clock.leftMs - (elapsedMs() - since)).coerceAtLeast(0)
        }
    }
    return ((left + 999) / 1000).toInt()
}

@Composable
private fun RemoteOver(session: NearbySession, state: NearbyState, over: Stage.Over, mode: RemoteMode, onMenu: () -> Unit) {
    val me = state.me ?: return
    val rival = state.rivalName.orEmpty()
    // Unos segundos con el último tiro a la vista antes de la pantalla final.
    var showSummary by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(FINISH_DELAY_MS)
        showSummary = true
    }
    if (!showSummary) {
        RemoteBattle(session, state, over.state, false, over.lastReport, over.incoming, finished = true) {}
        return
    }
    val winner = over.state.winner ?: Player.ONE
    val stats = over.state.stats()
    val own = over.state.ownBoard(me).getOrNull() ?: return
    GameOverScreen(
        winnerName = state.name(winner),
        players = listOf(
            PlayerSummary(state.myName, stats.of(me), own, over.state.fleet(me)),
            PlayerSummary(rival, stats.of(me.opponent), FinalBoards.remoteRival(over.state, me, over.rivalBoard), null),
        ),
        onRematch = session::requestRematch,
        onMenu = onMenu,
        outcome = if (winner == me) BattleOutcome.Victory else BattleOutcome.Defeat,
        rematchEnabled = !over.rematchRequested && !over.rivalLeft && over.rivalBoard != null,
        rematchLabel = if (over.rematchRequested && !over.rivalLeft) stringResource(Res.string.nearby_rematch_waiting, rival) else null,
        notice = when {
            over.rivalLeft -> if (mode.rematch) stringResource(Res.string.nearby_rival_left_over, rival) else null
            over.rivalBoard == null -> stringResource(Res.string.nearby_waiting_fleet, rival)
            over.rivalWantsRematch && mode.rematch -> stringResource(Res.string.nearby_rematch_asked, rival)
            else -> null
        },
        showRematch = mode.rematch,
        menuLabel = mode.overExitLabel,
    )
}

@Composable
fun OnLifecycle(
    owner: LifecycleOwner = LocalLifecycleOwner.current,
    onEvent: (Lifecycle.Event) -> Unit,
) {
    val current by rememberUpdatedState(onEvent)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> current(event) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}
