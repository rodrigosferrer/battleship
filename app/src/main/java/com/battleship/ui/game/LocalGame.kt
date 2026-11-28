package com.battleship.ui.game

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.battleship.R
import com.battleship.engine.GameConfig
import com.battleship.engine.Player
import com.battleship.game.LocalMatch
import com.battleship.game.LocalMatchStore
import com.battleship.game.MatchPhase
import kotlinx.coroutines.delay

/**
 * Tiempo para leer los resultados antes de la pantalla para pasar el dispositivo o la pantalla
 * final. Cubre la espera previa al efecto (280 ms) más el efecto de tiro más largo de los temas
 * (hundido en Naval, 1,8 s), para que ninguno se corte.
 */
private const val HANDOFF_DELAY_MS = 2600L
private const val FINISH_DELAY_MS = 2600L

/** Configuración de una partida nueva; si hay otra en curso, pide confirmación antes de descartarla. */
@Composable
fun LocalSetup(store: LocalMatchStore, onStarted: () -> Unit, onBack: () -> Unit) {
    var replacing by remember { mutableStateOf<LocalMatch?>(null) }
    SetupScreen(onStart = { config: GameConfig, names: List<String> ->
        val next = LocalMatch.start(config, names)
        if (store.resumable != null) replacing = next
        else {
            store.set(next)
            onStarted()
        }
    }, onBack = onBack)
    val pending = replacing
    val current = store.resumable
    if (pending != null && current != null) {
        ConfirmDialog(
            title = stringResource(R.string.replace_game_title),
            text = stringResource(R.string.replace_game_text, current.names[0], current.names[1]),
            confirm = stringResource(R.string.replace_game_confirm),
            onConfirm = {
                replacing = null
                store.set(pending)
                onStarted()
            },
            onDismiss = { replacing = null },
        )
    }
}

/**
 * Partida en un solo dispositivo: coloca las dos flotas, juega por turnos y muestra el final. Toda
 * pantalla con tableros se muestra recién cuando el jugador correcto toca la pantalla para pasar
 * el dispositivo, también al volver de segundo plano o tras un cierre del sistema.
 */
@Composable
fun LocalGame(store: LocalMatchStore, onExit: () -> Unit) {
    val match = store.match
    if (match == null) {
        LaunchedEffect(Unit) { onExit() }
        return
    }
    HideFromRecents()
    HideWhenStopped(store)

    var abandoning by rememberSaveable { mutableStateOf(false) }
    BackHandler {
        if (store.match?.phase is MatchPhase.Finished) {
            store.discard()
            onExit()
        } else abandoning = true
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val phase = match.phase
        when {
            match.curtain -> HandoffScreen(
                playerName = match.name(match.viewer ?: Player.ONE),
                placing = phase is MatchPhase.Placing,
                onReveal = { store.update { it.reveal() } },
            )
            phase is MatchPhase.Placing -> key(phase.player) {
                PlacementScreen(
                    playerName = match.name(phase.player),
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
            phase is MatchPhase.Battle -> LocalBattle(store, match, phase) { abandoning = true }
            phase is MatchPhase.Finished -> {
                val state = phase.state
                val stats = state.stats()
                GameOverScreen(
                    winnerName = match.name(state.winner ?: Player.ONE),
                    players = Player.entries.map { p ->
                        PlayerSummary(match.name(p), stats.of(p), state.ownBoard(p).getOrNull()!!)
                    },
                    onRematch = { store.set(match.rematch()) },
                    onMenu = {
                        store.discard()
                        onExit()
                    },
                )
            }
        }
    }

    if (abandoning) {
        ConfirmDialog(
            title = stringResource(R.string.abandon_title),
            text = stringResource(R.string.abandon_text),
            confirm = stringResource(R.string.abandon),
            onConfirm = {
                abandoning = false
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
        playerName = match.name(viewer),
        opponentName = match.name(viewer.opponent),
        target = state.targetBoard(viewer),
        own = state.ownBoard(viewer).getOrNull()!!,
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
    )
}

/**
 * Sin esto, la captura que Android guarda para «Recientes» (y que muestra al volver, antes del
 * primer cuadro) dejaría ver la flota del jugador que estaba jugando.
 */
@Composable
private fun HideFromRecents() {
    val activity = LocalContext.current as? Activity ?: return
    DisposableEffect(activity) {
        if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(false)
        else activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(true)
            else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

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
