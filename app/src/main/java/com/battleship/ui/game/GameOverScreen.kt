package com.battleship.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.battleship.LocalFeedback
import com.battleship.R
import com.battleship.engine.BoardView
import com.battleship.engine.PlayerStats
import com.battleship.theme.BattleOutcome
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.LocalBattleshipTheme
import com.battleship.ui.BattleBoard
import com.battleship.ui.isLandscape
import kotlin.math.roundToInt

/** Lo que se muestra de cada jugador al terminar: su tablero completo y sus tiros. */
data class PlayerSummary(val name: String, val stats: PlayerStats, val board: BoardView)

/**
 * Fin de partida. [outcome] es el efecto para quien mira esta pantalla: en un dispositivo siempre
 * se celebra al ganador; en dos dispositivos, el que perdió ve la derrota.
 *
 * @param rematchLabel reemplaza «Revancha» (por ejemplo, mientras se espera al rival).
 * @param notice aviso sobre los botones (el rival pidió revancha, se fue, etc.).
 */
@Composable
fun GameOverScreen(
    winnerName: String,
    players: List<PlayerSummary>,
    onRematch: () -> Unit,
    onMenu: () -> Unit,
    outcome: BattleOutcome = BattleOutcome.Victory,
    rematchEnabled: Boolean = true,
    rematchLabel: String? = null,
    notice: String? = null,
) {
    val theme = LocalBattleshipTheme.current
    val feedback = LocalFeedback.current
    val landscape = isLandscape()
    // La celebración guarda la distribución en la que empezó: al girar se corta, no se repite.
    var celebratingIn by remember { mutableStateOf<Boolean?>(landscape) }
    LaunchedEffect(Unit) {
        feedback.play(if (outcome == BattleOutcome.Victory) FeedbackEvent.Victory else FeedbackEvent.Defeat)
    }

    val banner: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier, contentAlignment = Alignment.Center) {
            if (celebratingIn == landscape) {
                theme.BattleEffect(outcome, Modifier.fillMaxWidth().aspectRatio(2f)) { celebratingIn = null }
            }
            Text(
                stringResource(R.string.winner, winnerName),
                style = MaterialTheme.typography.displayLarge.copy(fontSize = MaterialTheme.typography.headlineLarge.fontSize),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
        }
    }
    val statistics: @Composable () -> Unit = {
        Text(stringResource(R.string.stats), style = MaterialTheme.typography.titleLarge)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatRow("", players.map { it.name }, header = true)
                StatRow(stringResource(R.string.stat_shots), players.map { it.stats.shots.toString() })
                StatRow(stringResource(R.string.stat_hits), players.map { it.stats.hits.toString() })
                StatRow(
                    stringResource(R.string.stat_accuracy),
                    players.map { stringResource(R.string.percent, it.stats.accuracy.roundToInt()) },
                )
            }
        }
    }
    val fleets: @Composable (Modifier, Modifier) -> Unit = { rowModifier, boardModifier ->
        Row(rowModifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            players.forEach { player ->
                // En horizontal, rótulo y tablero van juntos y centrados en el alto disponible.
                Column(
                    Modifier.weight(1f).then(if (landscape) Modifier.fillMaxHeight() else Modifier),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = if (landscape) {
                        Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                    } else Arrangement.Top,
                ) {
                    Text(
                        stringResource(R.string.fleet_of, player.name),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    BattleBoard(
                        cellAt = player.board::cellAt,
                        modifier = if (landscape) {
                            Modifier.weight(1f, fill = false).fillMaxWidth().aspectRatio(1f)
                        } else boardModifier,
                    )
                }
            }
        }
    }
    val buttons: @Composable () -> Unit = {
        if (notice != null) {
            Text(notice, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        }
        Button(
            onClick = onRematch,
            enabled = rematchEnabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) {
            Text(rematchLabel ?: stringResource(R.string.rematch))
        }
        OutlinedButton(onClick = onMenu, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.menu))
        }
    }

    if (landscape) {
        // Horizontal: resultado, estadísticas y botones a la izquierda; las dos flotas a la derecha.
        Row(
            Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                banner(Modifier.fillMaxWidth().heightIn(min = 72.dp))
                statistics()
                buttons()
            }
            fleets(Modifier.weight(1.2f).fillMaxHeight(), Modifier)
        }
        return
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            banner(Modifier.fillMaxWidth().heightIn(min = 140.dp))
            statistics()
            fleets(Modifier.fillMaxWidth(), Modifier.fillMaxWidth().aspectRatio(1f))
            buttons()
        }
    }
}

@Composable
private fun StatRow(label: String, values: List<String>, header: Boolean = false) {
    val style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyLarge
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = style, modifier = Modifier.weight(1f))
        values.forEach {
            Text(
                it, style = style, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
