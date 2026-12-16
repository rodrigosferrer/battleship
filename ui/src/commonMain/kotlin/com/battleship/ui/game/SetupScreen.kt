package com.battleship.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.battleship.res.*
import org.jetbrains.compose.resources.StringResource
import com.battleship.engine.GameConfig
import com.battleship.engine.ai.Difficulty
import com.battleship.game.RulesMode
import com.battleship.ui.Screen

private const val MAX_NAME = 20

/** Nombres de los dos jugadores y variantes de reglas. Las reglas clásicas vienen elegidas. */
@Composable
internal fun SetupScreen(onStart: (GameConfig, List<String>) -> Unit, onBack: () -> Unit) {
    val defaultOne = stringResource(Res.string.player_one_default)
    val defaultTwo = stringResource(Res.string.player_two_default)
    var nameOne by rememberSaveable { mutableStateOf(defaultOne) }
    var nameTwo by rememberSaveable { mutableStateOf(defaultTwo) }
    val store = rememberRulesStore()
    var rules by rememberRules(RulesMode.ONE_DEVICE, store)

    Screen(Res.string.new_game, onBack) {
        Text(stringResource(Res.string.players), style = MaterialTheme.typography.titleLarge)
        NameField(nameOne, Res.string.player_one_name) { nameOne = it }
        NameField(nameTwo, Res.string.player_two_name) { nameTwo = it }
        Text(stringResource(Res.string.variants), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(Res.string.variants_hint), style = MaterialTheme.typography.bodyMedium)
        RulesPicker(rules, { rules = it }, showTimer = false)
        Button(
            onClick = {
                val names = listOf(
                    nameOne.trim().ifEmpty { defaultOne },
                    nameTwo.trim().ifEmpty { defaultTwo },
                )
                store.save(RulesMode.ONE_DEVICE, rules)
                onStart(rules, names)
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp),
        ) {
            Text(stringResource(Res.string.start_game))
        }
    }
}

/** Nivel de la computadora (Normal por defecto) y variantes de reglas. No pide nombres. */
@Composable
internal fun ComputerSetupScreen(onStart: (GameConfig, Difficulty) -> Unit, onBack: () -> Unit) {
    val store = rememberRulesStore()
    var level by rememberSaveable { mutableStateOf(store.loadLevel()) }
    var rules by rememberRules(RulesMode.COMPUTER, store)

    Screen(Res.string.computer_game, onBack) {
        Text(stringResource(Res.string.computer_level), style = MaterialTheme.typography.titleLarge)
        Column(Modifier.selectableGroup()) {
            Difficulty.entries.forEach { option ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .selectable(option == level, role = Role.RadioButton) { level = option }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = option == level, onClick = null)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(option.label), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(option.detail), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        Text(stringResource(Res.string.variants), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(Res.string.variants_hint), style = MaterialTheme.typography.bodyMedium)
        RulesPicker(rules, { rules = it }, showTimer = false)
        Button(
            onClick = {
                store.save(RulesMode.COMPUTER, rules)
                store.saveLevel(level)
                onStart(rules, level)
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp),
        ) {
            Text(stringResource(Res.string.start_game))
        }
    }
}

/** Nombre del nivel, como se muestra en la configuración y en «Computadora (…)». */
internal val Difficulty.label: StringResource
    get() = when (this) {
        Difficulty.EASY -> Res.string.level_easy
        Difficulty.NORMAL -> Res.string.level_normal
        Difficulty.HARD -> Res.string.level_hard
        Difficulty.EXTREME -> Res.string.level_extreme
    }

/** Cómo juega cada nivel, según la estrategia que le asigna el motor (`Difficulty.strategy`). */
private val Difficulty.detail: StringResource
    get() = when (this) {
        Difficulty.EASY -> Res.string.level_easy_detail
        Difficulty.NORMAL -> Res.string.level_normal_detail
        Difficulty.HARD -> Res.string.level_hard_detail
        Difficulty.EXTREME -> Res.string.level_extreme_detail
    }

@Composable
private fun NameField(value: String, label: StringResource, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(MAX_NAME)) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
}
