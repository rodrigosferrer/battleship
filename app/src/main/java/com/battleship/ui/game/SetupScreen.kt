package com.battleship.ui.game

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.battleship.R
import com.battleship.engine.GameConfig
import com.battleship.ui.Screen

private const val MAX_NAME = 20

/** Nombres de los dos jugadores y variantes de reglas. Las reglas clásicas vienen elegidas. */
@Composable
internal fun SetupScreen(onStart: (GameConfig, List<String>) -> Unit, onBack: () -> Unit) {
    val defaultOne = stringResource(R.string.player_one_default)
    val defaultTwo = stringResource(R.string.player_two_default)
    var nameOne by rememberSaveable { mutableStateOf(defaultOne) }
    var nameTwo by rememberSaveable { mutableStateOf(defaultTwo) }
    var repeat by rememberSaveable { mutableStateOf(false) }
    var touch by rememberSaveable { mutableStateOf(false) }
    var salvo by rememberSaveable { mutableStateOf(false) }

    Screen(R.string.new_game, onBack) {
        Text(stringResource(R.string.players), style = MaterialTheme.typography.titleLarge)
        NameField(nameOne, R.string.player_one_name) { nameOne = it }
        NameField(nameTwo, R.string.player_two_name) { nameTwo = it }
        Text(stringResource(R.string.variants), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.variants_hint), style = MaterialTheme.typography.bodyMedium)
        Variant(R.string.variant_repeat, R.string.variant_repeat_detail, repeat) { repeat = it }
        Variant(R.string.variant_touch, R.string.variant_touch_detail, touch) { touch = it }
        Variant(R.string.variant_salvo, R.string.variant_salvo_detail, salvo) { salvo = it }
        Button(
            onClick = {
                val names = listOf(
                    nameOne.trim().ifEmpty { defaultOne },
                    nameTwo.trim().ifEmpty { defaultTwo },
                )
                onStart(GameConfig(repeatTurnOnHit = repeat, shipsCanTouch = touch, salvo = salvo), names)
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp),
        ) {
            Text(stringResource(R.string.start_game))
        }
    }
}

@Composable
private fun NameField(value: String, @StringRes label: Int, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(MAX_NAME)) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun Variant(@StringRes title: Int, @StringRes detail: Int, checked: Boolean, onChecked: (Boolean) -> Unit) {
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
