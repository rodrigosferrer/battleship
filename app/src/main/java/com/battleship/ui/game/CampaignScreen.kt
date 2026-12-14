package com.battleship.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.battleship.R
import com.battleship.engine.GameConfig
import com.battleship.game.Campaign
import com.battleship.game.CampaignBattleState
import com.battleship.game.CampaignProgress
import com.battleship.ui.Screen

/**
 * Las diez batallas de la campaña con su estado, nivel, tablero y reglas. Las ganadas y la actual
 * se pueden jugar; las bloqueadas no. «Reiniciar campaña» pide confirmación.
 */
@Composable
internal fun CampaignScreen(
    progress: CampaignProgress,
    onPlay: (Int) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
) {
    var resetting by remember { mutableStateOf(false) }

    Screen(R.string.campaign, onBack) {
        Text(
            stringResource(if (progress.complete) R.string.campaign_complete else R.string.campaign_hint),
            style = MaterialTheme.typography.bodyLarge,
            color = if (progress.complete) MaterialTheme.colorScheme.primary else Color.Unspecified,
        )
        Campaign.battles.forEachIndexed { index, battle ->
            val state = progress.state(index)
            Card(Modifier.fillMaxWidth().alpha(if (state == CampaignBattleState.LOCKED) .6f else 1f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.campaign_battle, index + 1),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            stringResource(state.label),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (state == CampaignBattleState.CURRENT) MaterialTheme.colorScheme.primary
                            else Color.Unspecified,
                        )
                    }
                    Text(
                        stringResource(
                            R.string.campaign_level_board,
                            stringResource(battle.level.label),
                            stringResource(battle.config.boardSize.label),
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(rulesSummary(battle.config), style = MaterialTheme.typography.bodyMedium)
                    when (state) {
                        CampaignBattleState.CURRENT -> Button(onClick = { onPlay(index) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.campaign_play))
                        }
                        CampaignBattleState.WON -> OutlinedButton(onClick = { onPlay(index) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.campaign_replay))
                        }
                        CampaignBattleState.LOCKED -> Unit
                    }
                }
            }
        }
        OutlinedButton(onClick = { resetting = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(stringResource(R.string.campaign_reset))
        }
    }

    if (resetting) {
        ConfirmDialog(
            title = stringResource(R.string.campaign_reset_title),
            text = stringResource(R.string.campaign_reset_text),
            confirm = stringResource(R.string.campaign_reset_confirm),
            onConfirm = {
                resetting = false
                onReset()
            },
            onDismiss = { resetting = false },
        )
    }
}

private val CampaignBattleState.label: Int
    get() = when (this) {
        CampaignBattleState.WON -> R.string.campaign_won
        CampaignBattleState.CURRENT -> R.string.campaign_current
        CampaignBattleState.LOCKED -> R.string.campaign_locked
    }

/** Las reglas encendidas de la batalla, separadas por coma, o «Reglas clásicas» si no hay ninguna. */
@Composable
private fun rulesSummary(config: GameConfig): String {
    val rules = listOfNotNull(
        R.string.variant_repeat.takeIf { config.repeatTurnOnHit },
        R.string.variant_touch.takeIf { config.shipsCanTouch },
        R.string.variant_salvo.takeIf { config.salvo },
        R.string.variant_hide.takeIf { config.hideUnfoundShips },
        R.string.rule_special_shots.takeIf { config.specialShots },
    ).map { stringResource(it) }
    return if (rules.isEmpty()) stringResource(R.string.campaign_classic_rules) else rules.joinToString(", ")
}
