package com.battleship.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import com.battleship.res.*
import org.jetbrains.compose.resources.StringResource
import com.battleship.engine.ai.Difficulty
import com.battleship.game.ComputerStats
import com.battleship.game.LevelStats
import com.battleship.ui.game.label
import kotlin.math.roundToInt

/**
 * Pantalla de estadísticas acumuladas contra la computadora, accesible desde el menú principal.
 * Muestra cada nivel jugado con sus números; si no hay partidas, un mensaje vacío. «Borrar
 * estadísticas» reinicia todo con un diálogo de confirmación.
 */
@Composable
internal fun StatsScreen(
    stats: ComputerStats,
    onClear: () -> Unit,
    onBack: () -> Unit,
) {
    var clearing by remember { mutableStateOf(false) }

    Screen(Res.string.stats, onBack) {
        if (stats.isEmpty) {
            Text(
                stringResource(Res.string.stats_empty),
                style = MaterialTheme.typography.bodyLarge,
            )
        } else {
            stats.playedLevels.forEach { level ->
                val ls = stats.of(level)
                Text(stringResource(level.label), style = MaterialTheme.typography.titleLarge)
                LevelCard(ls)
            }
            OutlinedButton(
                onClick = { clearing = true },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Text(stringResource(Res.string.stats_clear))
            }
        }
    }

    if (clearing) {
        AlertDialog(
            onDismissRequest = { clearing = false },
            title = { Text(stringResource(Res.string.stats_clear_title)) },
            text = { Text(stringResource(Res.string.stats_clear_text)) },
            confirmButton = {
                TextButton(onClick = {
                    clearing = false
                    onClear()
                }) { Text(stringResource(Res.string.stats_clear_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { clearing = false }) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }
}

@Composable
private fun LevelCard(ls: LevelStats) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            StatLine(
                Res.string.stats_record,
                stringResource(Res.string.stats_record_value, ls.wins, ls.losses),
            )
            StatLine(
                Res.string.stats_accuracy,
                ls.accuracy?.let { stringResource(Res.string.percent, it.roundToInt()) }
                    ?: stringResource(Res.string.stats_none),
            )
            StatLine(
                Res.string.stats_best_win,
                ls.bestWinShots?.let { stringResource(Res.string.stats_shots_count, it) }
                    ?: stringResource(Res.string.stats_none),
            )
            StatLine(Res.string.stats_current_streak, ls.currentStreak.toString())
            StatLine(Res.string.stats_best_streak, ls.bestStreak.toString())
        }
    }
}

@Composable
private fun StatLine(label: StringResource, value: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
