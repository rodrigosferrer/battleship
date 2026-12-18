package com.battleship.ui.game

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import org.jetbrains.compose.resources.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.battleship.BackHandler
import com.battleship.HideFromRecents
import com.battleship.LocalHost
import com.battleship.LocalTopResumed
import com.battleship.res.*
import com.battleship.engine.GameConfig
import com.battleship.engine.Player
import com.battleship.engine.ai.Difficulty
import com.battleship.theme.BattleOutcome
import com.battleship.game.Campaign
import com.battleship.game.CampaignBattleState
import com.battleship.game.CampaignStore
import com.battleship.game.ComputerStatsStore
import com.battleship.game.LocalMatch
import com.battleship.game.LocalMatchStore
import com.battleship.game.MatchPhase
import com.battleship.game.playWhenWatched
import com.battleship.ui.shownName
import kotlin.random.Random
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Tiempo para leer los resultados antes de la pantalla para pasar el dispositivo o la pantalla
 * final. Cubre la espera previa al efecto (280 ms) más el efecto de tiro más largo de los temas
 * (hundido en Naval, 1,8 s), para que ninguno se corte.
 */
private const val HANDOFF_DELAY_MS = 2600L
private const val FINISH_DELAY_MS = 2600L

/** Configuración de una partida nueva; si hay otra en curso, pide confirmación antes de descartarla. */
@Composable
fun LocalSetup(
    store: LocalMatchStore,
    statsStore: ComputerStatsStore,
    onStarted: () -> Unit,
    onBack: () -> Unit,
) {
    val start = rememberMatchStarter(store, statsStore, onStarted)
    SetupScreen(onStart = { config: GameConfig, names: List<String> -> start(LocalMatch.start(config, names)) }, onBack = onBack)
}

/**
 * Configuración de una partida contra la computadora. La persona usa el nombre de Ajustes (o
 * «Jugador»); si hay otra partida en curso, de cualquier modo, pide confirmar el reemplazo.
 */
@Composable
fun ComputerSetup(
    store: LocalMatchStore,
    statsStore: ComputerStatsStore,
    playerName: String,
    onStarted: () -> Unit,
    onBack: () -> Unit,
) {
    val start = rememberMatchStarter(store, statsStore, onStarted)
    val person = playerName.trim().ifEmpty { stringResource(Res.string.player_default) }
    val levels = Difficulty.entries.associateWith { stringResource(Res.string.computer_name, stringResource(it.label)) }
    ComputerSetupScreen(onStart = { config, level ->
        start(LocalMatch.startVsComputer(config, listOf(person, levels.getValue(level)), level))
    }, onBack = onBack)
}

/**
 * Lista de la campaña. Empezar una batalla usa la misma partida guardada que los demás modos: si
 * hay otra en curso, pide confirmar el reemplazo.
 */
@Composable
fun CampaignSetup(
    store: LocalMatchStore,
    statsStore: ComputerStatsStore,
    campaignStore: CampaignStore,
    playerName: String,
    onStarted: () -> Unit,
    onBack: () -> Unit,
) {
    val start = rememberMatchStarter(store, statsStore, onStarted)
    val withLocalMatch = rememberWithLocalMatch()
    val person = playerName.trim().ifEmpty { stringResource(Res.string.player_default) }
    val levels = Difficulty.entries.associateWith { stringResource(Res.string.computer_name, stringResource(it.label)) }
    CampaignScreen(
        progress = campaignStore.progress,
        onPlay = { index -> start(Campaign.start(index, person, levels.getValue(Campaign.battles[index].level))) },
        onReset = { withLocalMatch { campaignStore.reset() } },
        onBack = onBack,
    )
}

/**
 * Devuelve la función que hace algo con la partida de este dispositivo, sus estadísticas o la
 * campaña: si otra pestaña tiene la partida abierta, avisa y no lo hace.
 */
@Composable
internal fun rememberWithLocalMatch(): (action: () -> Unit) -> Unit {
    val host = LocalHost.current
    val scope = rememberCoroutineScope()
    var elsewhere by remember { mutableStateOf(false) }
    if (elsewhere) {
        AlertDialog(
            onDismissRequest = { elsewhere = false },
            title = { Text(stringResource(Res.string.other_tab_title)) },
            text = { Text(stringResource(Res.string.other_tab_text)) },
            confirmButton = {
                TextButton(onClick = { elsewhere = false }) { Text(stringResource(Res.string.accept)) }
            },
        )
    }
    return { action ->
        // Sin despachar: en Android la acción ocurre en el mismo toque.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (host.ownSavedGame("local_match")) action() else elsewhere = true
        }
    }
}

/**
 * Devuelve la función que empieza una partida: si hay otra guardada (sea por turnos o contra la
 * computadora, porque hay una sola), muestra el diálogo para confirmar el reemplazo.
 */
@Composable
private fun rememberMatchStarter(
    store: LocalMatchStore,
    statsStore: ComputerStatsStore,
    onStarted: () -> Unit,
): (LocalMatch) -> Unit {
    val withLocalMatch = rememberWithLocalMatch()
    var replacing by remember { mutableStateOf<LocalMatch?>(null) }
    val pending = replacing
    val current = store.resumable
    if (pending != null && current != null) {
        ConfirmDialog(
            title = stringResource(Res.string.replace_game_title),
            text = stringResource(
                if (current.countsAsLossOnAbandon) Res.string.replace_game_text_computer_loss
                else Res.string.replace_game_text,
                current.shownName(Player.ONE),
                current.shownName(Player.TWO),
            ),
            confirm = stringResource(Res.string.replace_game_confirm),
            onConfirm = {
                if (current.countsAsLossOnAbandon) statsStore.recordAbandoned(current)
                replacing = null
                store.set(pending)
                onStarted()
            },
            onDismiss = { replacing = null },
        )
    }
    return { next ->
        withLocalMatch {
            if (store.resumable != null) replacing = next
            else {
                store.set(next)
                onStarted()
            }
        }
    }
}

/**
 * Partida en un solo dispositivo: coloca las dos flotas, juega por turnos y muestra el final. Toda
 * pantalla con tableros se muestra recién cuando el jugador correcto toca la pantalla para pasar
 * el dispositivo, también al volver de segundo plano o tras un cierre del sistema.
 */
@Composable
fun LocalGame(
    store: LocalMatchStore,
    statsStore: ComputerStatsStore,
    campaignStore: CampaignStore,
    onExit: () -> Unit,
    onCampaign: () -> Unit,
) {
    val match = store.match
    if (match == null) {
        LaunchedEffect(Unit) { onExit() }
        return
    }
    // Contra la computadora no hay nada que esconder: la flota rival nunca se muestra y no se pasa el dispositivo.
    if (match.computer == null) {
        HideFromRecents()
        HideWhenStopped(store)
    }

    var abandoning by rememberSaveable { mutableStateOf(false) }
    BackHandler {
        if (store.match?.phase is MatchPhase.Finished) {
            store.discard()
            if (match.campaignBattle != null) onCampaign() else onExit()
        } else abandoning = true
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val phase = match.phase
        when {
            match.curtain -> HandoffScreen(
                playerName = match.shownName(match.viewer ?: Player.ONE),
                placing = phase is MatchPhase.Placing,
                onReveal = { store.update { it.reveal() } },
            )
            phase is MatchPhase.Placing -> key(phase.player) {
                PlacementScreen(
                    playerName = match.shownName(phase.player),
                    layout = phase.layout,
                    onLayoutChange = { layout ->
                        store.update { m ->
                            val p = m.phase as? MatchPhase.Placing
                            if (p != null && p.player == phase.player) m.copy(phase = p.copy(layout = layout)) else m
                        }
                    },
                    onReady = { fleet -> store.update { it.placed(fleet).getOrNull() ?: it } },
                    onAbandon = { abandoning = true },
                )
            }
            phase is MatchPhase.Battle && match.computer != null -> ComputerBattle(store, statsStore, campaignStore, match, phase) { abandoning = true }
            phase is MatchPhase.Battle -> LocalBattle(store, match, phase) { abandoning = true }
            phase is MatchPhase.Finished -> {
                val state = phase.state
                val stats = state.stats()
                val computer = match.computer
                if (computer != null) {
                    LaunchedEffect(match.id) {
                        statsStore.recordMatch(match)
                        campaignStore.record(match)
                    }
                }
                val computerRecord = computer?.let {
                    val levelStats = statsStore.stats.recordMatch(match).of(it.level)
                    stringResource(
                        Res.string.computer_record,
                        stringResource(it.level.label),
                        levelStats.wins,
                        levelStats.losses,
                    )
                }
                // Campaña: sin revancha; tras ganar, la batalla siguiente; tras perder, reintentar.
                val battle = match.campaignBattle
                val won = state.winner == Player.ONE
                // Si se reinició la campaña durante la partida, no se ofrece una batalla bloqueada.
                val next = battle?.let { if (won) it + 1 else it }?.takeIf {
                    it in Campaign.battles.indices && campaignStore.progress.state(it) != CampaignBattleState.LOCKED
                }
                val nextComputer = next?.let { stringResource(Res.string.computer_name, stringResource(Campaign.battles[it].level.label)) }
                GameOverScreen(
                    winnerName = match.shownName(state.winner ?: Player.ONE),
                    players = Player.entries.map { p ->
                        val shown = FinalBoards.local(state, p, vsComputer = computer != null)
                        PlayerSummary(match.shownName(p), stats.of(p), shown.board, shown.fleet)
                    },
                    onRematch = {
                        if (next == null) store.set(match.rematch())
                        else store.set(Campaign.start(next, match.names[0], nextComputer!!))
                    },
                    onMenu = {
                        store.discard()
                        if (battle != null) onCampaign() else onExit()
                    },
                    // En un dispositivo se celebra al ganador; contra la computadora, la persona ve si perdió.
                    outcome = if (computer != null && state.winner == Player.TWO) BattleOutcome.Defeat
                    else BattleOutcome.Victory,
                    computerRecord = computerRecord,
                    showRematch = battle == null || next != null,
                    rematchLabel = when {
                        battle == null -> null
                        won -> stringResource(Res.string.campaign_next)
                        else -> stringResource(Res.string.campaign_retry)
                    },
                    notice = if (won && battle == Campaign.battles.lastIndex) stringResource(Res.string.campaign_complete) else null,
                    menuLabel = if (battle != null) Res.string.campaign_back else Res.string.menu,
                )
            }
        }
    }

    if (abandoning) {
        val countsAsLoss = match.countsAsLossOnAbandon
        ConfirmDialog(
            title = stringResource(Res.string.abandon_title),
            text = stringResource(if (countsAsLoss) Res.string.abandon_text_computer_loss else Res.string.abandon_text),
            confirm = stringResource(Res.string.abandon),
            onConfirm = {
                abandoning = false
                if (countsAsLoss) statsStore.recordAbandoned(match)
                store.discard()
                onExit()
            },
            onDismiss = { abandoning = false },
        )
    }
}

@Composable
private fun LocalBattle(store: LocalMatchStore, match: LocalMatch, phase: MatchPhase.Battle, onAbandon: () -> Unit) {
    val state = phase.state
    val viewer = phase.viewer
    val report = phase.lastReport
    val turnPasses = match.needsHandoff

    // Tras mostrar los resultados: fin de partida o pantalla para pasar el dispositivo, según la variante.
    LaunchedEffect(state.history.size, report) {
        if (report == null) return@LaunchedEffect
        when {
            state.isOver -> {
                delay(FINISH_DELAY_MS)
                store.update { it.finish() }
            }
            turnPasses -> {
                delay(HANDOFF_DELAY_MS)
                store.update { m -> if ((m.phase as? MatchPhase.Battle)?.lastReport === report) m.hide() else m }
            }
        }
    }

    BattleScreen(
        playerName = match.shownName(viewer),
        opponentName = match.shownName(viewer.opponent),
        target = state.targetBoard(viewer),
        own = state.ownBoard(viewer).getOrNull()!!,
        ownFleet = state.fleet(viewer)!!,
        canFire = state.currentPlayer == viewer,
        salvo = state.config.salvo,
        shotsAllowed = state.shotsAllowed,
        rivalAfloat = state.shipsAfloat(viewer.opponent),
        lastReport = report,
        reportKey = state.history.size,
        keepsTurn = report != null && state.currentPlayer == viewer,
        onFire = { shots -> store.update { it.fire(shots).getOrNull() ?: it } },
        onPass = if (turnPasses) {
            { store.update { m -> if ((m.phase as? MatchPhase.Battle)?.lastReport === report) m.hide() else m } }
        } else null,
        onAbandon = onAbandon,
        specials = state.specialsLeft(viewer).takeIf { state.config.specialShots },
        onSpecial = { special -> store.update { it.fire(special).getOrNull() ?: it } },
    )
}

/**
 * Batalla contra la computadora, siempre vista por la persona ([Player.ONE]). En el turno de la
 * computadora deja leer el último resultado y, con [playWhenWatched], muestra que está pensando
 * durante una pausa de [THINK_MIN_MS]–[THINK_MAX_MS] y dispara. Solo cuenta la pausa mientras la
 * persona mira la partida: actividad RESUMED, al frente ([LocalTopResumed]) y con su ventana con
 * el foco (no en Recientes, ni en Inicio, ni con el diálogo de abandonar abierto); si deja de
 * mirar, al volver empieza otra pausa. [LocalMatch.computerTurn] ignora la llamada si el
 * historial ya cambió: ni girar, ni volver de segundo plano, ni restaurar tras un cierre repiten o
 * pierden un tiro.
 */
@Composable
private fun ComputerBattle(
    store: LocalMatchStore,
    statsStore: ComputerStatsStore,
    campaignStore: CampaignStore,
    match: LocalMatch,
    phase: MatchPhase.Battle,
    onAbandon: () -> Unit,
) {
    val state = phase.state
    val report = phase.lastReport
    val size = state.history.size
    val computerTurn = state.currentPlayer == Player.TWO
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val window = LocalWindowInfo.current
    val topResumed = LocalTopResumed.current
    var thinking by remember { mutableStateOf(false) }

    LaunchedEffect(size, computerTurn) {
        thinking = false
        when {
            state.isOver -> {
                statsStore.recordMatch(match)
                campaignStore.record(match)
                if (report != null) delay(FINISH_DELAY_MS)
                store.update { it.finish() }
            }
            computerTurn -> {
                // Primero se leen los resultados del último tiro (su efecto no se corta); después piensa.
                if (report != null) delay(HANDOFF_DELAY_MS)
                val watching = combine(
                    lifecycle.currentStateFlow,
                    snapshotFlow { window.isWindowFocused && topResumed.value },
                ) { life, front -> life.isAtLeast(Lifecycle.State.RESUMED) && front }
                playWhenWatched(
                    watching,
                    pauseMs = { Random.nextLong(THINK_MIN_MS, THINK_MAX_MS + 1) },
                    onThink = { thinking = true },
                    fire = { store.update { it.computerTurn(size).getOrNull() ?: it } },
                )
            }
        }
    }

    val latest = state.history.lastOrNull()
    val mine = latest?.shooter == Player.ONE
    BattleScreen(
        playerName = match.shownName(Player.ONE),
        opponentName = match.shownName(Player.TWO),
        target = state.targetBoard(Player.ONE),
        own = state.ownBoard(Player.ONE).getOrNull()!!,
        ownFleet = state.fleet(Player.ONE)!!,
        canFire = state.currentPlayer == Player.ONE,
        salvo = state.config.salvo,
        shotsAllowed = state.shotsAllowed,
        rivalAfloat = state.shipsAfloat(Player.TWO),
        lastReport = report.takeIf { mine },
        reportKey = size,
        keepsTurn = report != null && mine && state.currentPlayer == Player.ONE,
        onFire = { shots -> store.update { it.fire(shots).getOrNull() ?: it } },
        onPass = null,
        onAbandon = onAbandon,
        title = if (computerTurn) stringResource(Res.string.computer_turn) else null,
        incoming = report.takeIf { latest != null && !mine },
        incomingKey = size,
        status = if (computerTurn && thinking && !state.isOver) stringResource(Res.string.computer_thinking) else null,
        specials = state.specialsLeft(Player.ONE).takeIf { state.config.specialShots },
        onSpecial = { special -> store.update { it.fire(special).getOrNull() ?: it } },
    )
}

/** Pausa del turno de la computadora, después de leer el resultado anterior. */
private const val THINK_MIN_MS = 800L
private const val THINK_MAX_MS = 1200L

/** Al pasar a segundo plano se levanta la pantalla para pasar el dispositivo. */
@Composable
private fun HideWhenStopped(store: LocalMatchStore) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, store) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) store.update { it.hide() }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}
