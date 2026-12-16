package com.battleship.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.battleship.LocalHost
import com.battleship.res.*
import org.jetbrains.compose.resources.StringResource
import com.battleship.engine.BoardSize
import com.battleship.engine.GameConfig
import com.battleship.engine.TurnTimer
import com.battleship.game.AvailableRules
import com.battleship.game.RulesMode
import com.battleship.game.RulesStore

/** Las reglas de la pantalla de configuración, que arrancan con las últimas usadas en [mode]. */
@Composable
fun rememberRules(mode: RulesMode, store: RulesStore): MutableState<GameConfig> =
    rememberSaveable(mode, saver = RulesSaver) { mutableStateOf(store.load(mode)) }

@Composable
fun rememberRulesStore(): RulesStore = LocalHost.current.rules

private val RulesSaver = Saver<MutableState<GameConfig>, String>(
    save = { RulesStore.encode(it.value) },
    restore = { mutableStateOf(RulesStore.decode(it)) },
)

/**
 * El selector de reglas único de las cinco pantallas de configuración: los cuatro interruptores de
 * siempre más las reglas nuevas cuyo control esté encendido en [available]. [showTimer] es solo de
 * los modos de red (dos dispositivos, en línea y torneo).
 */
@Composable
fun RulesPicker(
    config: GameConfig,
    onChange: (GameConfig) -> Unit,
    showTimer: Boolean,
    available: AvailableRules = AvailableRules.CURRENT,
) {
    Variant(Res.string.variant_repeat, Res.string.variant_repeat_detail, config.repeatTurnOnHit) { onChange(config.copy(repeatTurnOnHit = it)) }
    Variant(Res.string.variant_touch, Res.string.variant_touch_detail, config.shipsCanTouch) { onChange(config.copy(shipsCanTouch = it)) }
    Variant(Res.string.variant_salvo, Res.string.variant_salvo_detail, config.salvo) { onChange(config.copy(salvo = it)) }
    Variant(Res.string.variant_hide, Res.string.variant_hide_detail, config.hideUnfoundShips) { onChange(config.copy(hideUnfoundShips = it)) }
    if (available.boardSize) {
        Choice(Res.string.rule_board_size, BoardSize.entries, config.boardSize, { it.label }) { onChange(config.copy(boardSize = it)) }
    }
    if (available.specialShots) {
        Variant(Res.string.rule_special_shots, Res.string.rule_special_shots_detail, config.specialShots) { onChange(config.copy(specialShots = it)) }
    }
    if (available.turnTimer && showTimer) {
        Choice(Res.string.rule_turn_timer, TurnTimer.entries, config.turnTimer, { it.label }) { onChange(config.copy(turnTimer = it)) }
    }
}

internal val BoardSize.label: StringResource
    get() = when (this) {
        BoardSize.SMALL -> Res.string.board_size_small
        BoardSize.CLASSIC -> Res.string.board_size_classic
        BoardSize.LARGE -> Res.string.board_size_large
    }

internal val TurnTimer.label: StringResource
    get() = when (this) {
        TurnTimer.OFF -> Res.string.turn_timer_off
        TurnTimer.SECONDS_30 -> Res.string.turn_timer_30
        TurnTimer.SECONDS_60 -> Res.string.turn_timer_60
    }

@Composable
private fun <T> Choice(title: StringResource, options: List<T>, selected: T, label: (T) -> StringResource, onSelect: (T) -> Unit) {
    Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
    Column(Modifier.selectableGroup()) {
        options.forEach { option ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(option == selected, role = Role.RadioButton) { onSelect(option) },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Text(stringResource(label(option)), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
internal fun Variant(title: StringResource, detail: StringResource, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(checked, role = Role.Switch, onValueChange = onChecked),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
