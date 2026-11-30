package com.battleship.ui

import androidx.annotation.StringRes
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.battleship.R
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

    Screen(R.string.stats, onBack) {
        if (stats.isEmpty) {
            Text(
                stringResource(R.string.stats_empty),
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
                Text(stringResource(R.string.stats_clear))
            }
        }
    }

    if (clearing) {
        AlertDialog(
            onDismissRequest = { clearing = false },
            title = { Text(stringResource(R.string.stats_clear_title)) },
            text = { Text(stringResource(R.string.stats_clear_text)) },
            confirmButton = {
                TextButton(onClick = {
                    clearing = false
                    onClear()
                }) { Text(stringResource(R.string.stats_clear_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { clearing = false }) { Text(stringResource(R.string.cancel)) }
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
                R.string.stats_record,
                stringResource(R.string.stats_record_value, ls.wins, ls.losses),
            )
            StatLine(
                R.string.stats_accuracy,
                ls.accuracy?.let { stringResource(R.string.percent, it.roundToInt()) }
                    ?: stringResource(R.string.stats_none),
            )
            StatLine(
                R.string.stats_best_win,
                ls.bestWinShots?.let { stringResource(R.string.stats_shots_count, it) }
                    ?: stringResource(R.string.stats_none),
            )
            StatLine(R.string.stats_current_streak, ls.currentStreak.toString())
            StatLine(R.string.stats_best_streak, ls.bestStreak.toString())
        }
    }
}

@Composable
private fun StatLine(@StringRes label: Int, value: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
