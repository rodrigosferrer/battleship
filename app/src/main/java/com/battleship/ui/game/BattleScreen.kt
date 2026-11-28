package com.battleship.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.battleship.LocalFeedback
import com.battleship.R
import com.battleship.engine.BoardView
import com.battleship.engine.CellState
import com.battleship.engine.Coordinate
import com.battleship.engine.SalvoReport
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.LocalBattleshipTheme
import com.battleship.theme.Placement
import com.battleship.ui.BattleBoard
import com.battleship.ui.BoardOverlayScope
import kotlinx.coroutines.delay

private const val RESULT_DELAY_MS = 280L

/**
 * Batalla vista por un jugador: el tablero rival (solo lo descubierto) como objetivo y la flota
 * propia en chico. No sabe si el rival está en el mismo dispositivo: lo reutiliza el modo dos
 * dispositivos.
 *
 * @param reportKey identifica a [lastReport] (por ejemplo, el largo del historial) para mostrar
 *   su efecto y sonido una sola vez.
 * @param onPass si no es null, los resultados ya se mostraron y el turno pasa al rival.
 * @param title reemplaza el «Turno de…» del encabezado.
 * @param incoming tiros recibidos del rival (modo dos dispositivos): su efecto se muestra sobre la
 *   flota propia una vez por cada [incomingKey].
 * @param status texto en lugar del botón de disparo cuando no se puede disparar.
 */
@Composable
fun BattleScreen(
    playerName: String,
    opponentName: String,
    target: BoardView,
    own: BoardView,
    canFire: Boolean,
    salvo: Boolean,
    shotsAllowed: Int,
    rivalAfloat: Int,
    lastReport: SalvoReport?,
    reportKey: Int,
    keepsTurn: Boolean,
    onFire: (List<Coordinate>) -> Unit,
    onPass: (() -> Unit)?,
    onAbandon: () -> Unit,
    title: String? = null,
    incoming: SalvoReport? = null,
    incomingKey: Int = -1,
    status: String? = null,
) {
    val feedback = LocalFeedback.current
    var selection by remember(reportKey) { mutableStateOf(listOf<Coordinate>()) }
    var effect by remember { mutableStateOf<Int?>(null) }
    var incomingEffect by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(reportKey) {
        val report = lastReport ?: return@LaunchedEffect
        delay(RESULT_DELAY_MS)
        feedback.play(report.outcome.event)
        effect = reportKey
    }

    LaunchedEffect(incomingKey) {
        val report = incoming ?: return@LaunchedEffect
        delay(RESULT_DELAY_MS)
        feedback.play(report.outcome.event)
        incomingEffect = incomingKey
    }

    Column(
        Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    title ?: stringResource(R.string.turn_of, playerName),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(R.string.rival_afloat, opponentName, rivalAfloat),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onAbandon) { Text(stringResource(R.string.abandon)) }
        }
        Text(
            stringResource(R.string.rival_waters, opponentName),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BattleBoard(
            cellAt = { position ->
                val c = position.coordinate
                target[c].toBoardCell(if (c in selection) Placement.Selected else Placement.Normal)
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            onCellClick = { position ->
                val c = position.coordinate
                if (!canFire || target[c] != CellState.Water) return@BattleBoard
                selection = when {
                    c in selection -> selection - c
                    !salvo -> listOf(c)
                    selection.size < shotsAllowed -> selection + c
                    else -> return@BattleBoard
                }
                feedback.play(FeedbackEvent.Button)
            },
            overlay = {
                val shown = effect
                if (shown != null && shown == reportKey && lastReport != null) {
                    ShotEffects(lastReport, shown) { effect = null }
                }
            },
        )
        Row(Modifier.fillMaxWidth().height(156.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.your_fleet), style = MaterialTheme.typography.labelMedium)
                BattleBoard(
                    cellAt = own::cellAt,
                    modifier = Modifier.size(136.dp),
                    overlay = {
                        val shown = incomingEffect
                        if (shown != null && shown == incomingKey && incoming != null) {
                            ShotEffects(incoming, shown) { incomingEffect = null }
                        }
                    },
                )
            }
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
            ) {
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    if (incoming != null) {
                        Text(compactLines(incomingLines(incoming)), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (lastReport != null) {
                        Text(compactLines(reportLines(lastReport)), style = MaterialTheme.typography.bodyMedium)
                        if (keepsTurn) {
                            Text(
                                stringResource(R.string.keep_firing),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                when {
                    onPass != null -> Button(
                        onClick = onPass,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) { Text(stringResource(R.string.pass_phone)) }
                    canFire -> {
                        val ready = selection.size == shotsAllowed
                        val label = when {
                            salvo && selection.isEmpty() -> stringResource(R.string.pick_targets, shotsAllowed)
                            salvo -> stringResource(R.string.fire_salvo, selection.size, shotsAllowed)
                            selection.isEmpty() -> stringResource(R.string.pick_target)
                            else -> stringResource(R.string.fire_at, selection.first().label)
                        }
                        Button(
                            onClick = {
                                feedback.play(FeedbackEvent.Shot)
                                onFire(selection)
                            },
                            enabled = ready,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        ) { Text(label, maxLines = 2) }
                    }
                    status != null -> Text(
                        status,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.heightIn(min = 52.dp),
                    )
                }
            }
        }
    }
}

/**
 * Los resultados de una salva en un solo texto que se ajusta al ancho («A1: agua · B7: impacto…»),
 * para que entren junto al tablero propio sin quedar tapados por el botón. Ningún resultado se
 * separa de su celda.
 */
private fun compactLines(lines: List<String>): String =
    lines.joinToString("\u00A0· ") { it.replaceFirst(' ', '\u00A0') }

/**
 * Un efecto por tiro de [report], todos a la vez, cada uno anclado a su celda y con su propio
 * resultado. [onFinished] se llama cuando terminaron todos.
 */
@Composable
private fun BoardOverlayScope.ShotEffects(report: SalvoReport, runKey: Int, onFinished: () -> Unit) {
    val theme = LocalBattleshipTheme.current
    val finish by rememberUpdatedState(onFinished)
    val pending = remember(runKey) { report.shots.map { it.target }.toMutableSet() }
    report.shots.forEach { shot ->
        key(runKey, shot.target) {
            theme.ShotEffect(shot.result.outcome, Modifier.shotEffectArea(shot.target.position)) {
                pending -= shot.target
                if (pending.isEmpty()) finish()
            }
        }
    }
}
