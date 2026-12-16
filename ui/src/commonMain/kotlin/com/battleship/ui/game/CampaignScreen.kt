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
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import com.battleship.res.*
import org.jetbrains.compose.resources.StringResource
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

    Screen(Res.string.campaign, onBack) {
        Text(
            stringResource(if (progress.complete) Res.string.campaign_complete else Res.string.campaign_hint),
            style = MaterialTheme.typography.bodyLarge,
            color = if (progress.complete) MaterialTheme.colorScheme.primary else Color.Unspecified,
        )
        Campaign.battles.forEachIndexed { index, battle ->
            val state = progress.state(index)
            Card(Modifier.fillMaxWidth().alpha(if (state == CampaignBattleState.LOCKED) .6f else 1f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(Res.string.campaign_battle, index + 1),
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
                            Res.string.campaign_level_board,
                            stringResource(battle.level.label),
                            stringResource(battle.config.boardSize.label),
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(rulesSummary(battle.config), style = MaterialTheme.typography.bodyMedium)
                    when (state) {
                        CampaignBattleState.CURRENT -> Button(onClick = { onPlay(index) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(Res.string.campaign_play))
                        }
                        CampaignBattleState.WON -> OutlinedButton(onClick = { onPlay(index) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(Res.string.campaign_replay))
                        }
                        CampaignBattleState.LOCKED -> Unit
                    }
                }
            }
        }
        OutlinedButton(onClick = { resetting = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(stringResource(Res.string.campaign_reset))
        }
    }

    if (resetting) {
        ConfirmDialog(
            title = stringResource(Res.string.campaign_reset_title),
            text = stringResource(Res.string.campaign_reset_text),
            confirm = stringResource(Res.string.campaign_reset_confirm),
            onConfirm = {
                resetting = false
                onReset()
            },
            onDismiss = { resetting = false },
        )
    }
}

private val CampaignBattleState.label: StringResource
    get() = when (this) {
        CampaignBattleState.WON -> Res.string.campaign_won
        CampaignBattleState.CURRENT -> Res.string.campaign_current
        CampaignBattleState.LOCKED -> Res.string.campaign_locked
    }

/** Las reglas encendidas de la batalla, separadas por coma, o «Reglas clásicas» si no hay ninguna. */
@Composable
private fun rulesSummary(config: GameConfig): String {
    val rules = listOfNotNull(
        Res.string.variant_repeat.takeIf { config.repeatTurnOnHit },
        Res.string.variant_touch.takeIf { config.shipsCanTouch },
        Res.string.variant_salvo.takeIf { config.salvo },
        Res.string.variant_hide.takeIf { config.hideUnfoundShips },
        Res.string.rule_special_shots.takeIf { config.specialShots },
    ).map { stringResource(it) }
    return if (rules.isEmpty()) stringResource(Res.string.campaign_classic_rules) else rules.joinToString(", ")
}
