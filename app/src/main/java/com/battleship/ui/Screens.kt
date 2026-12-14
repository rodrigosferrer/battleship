package com.battleship.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.battleship.PlayerSettings
import com.battleship.R
import com.battleship.theme.ThemeId

internal val LocalScreenScroll = staticCompositionLocalOf<ScrollState> {
    error("Screen scroll state is missing")
}

@Composable
internal fun Screen(
    @StringRes title: Int,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            TextButton(onClick = onBack, modifier = Modifier.padding(start = 8.dp)) {
                Text(stringResource(R.string.back))
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(
                    start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(title), style = MaterialTheme.typography.headlineMedium)
                CompositionLocalProvider(LocalScreenScroll provides scroll) { content() }
            }
        }
    }
}

@Composable
internal fun Brand() {
    Image(
        painter = painterResource(R.drawable.battleship_mark),
        contentDescription = null,
        modifier = Modifier.size(78.dp),
        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
    )
    Text(
        stringResource(R.string.app_name),
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.displayLarge,
    )
}

@Composable
internal fun MainMenu(
    saved: Pair<String, String>?,
    savedCountsAsLoss: Boolean = false,
    onContinue: () -> Unit,
    onDiscard: () -> Unit,
    savedOnline: String? = null,
    /** Reemplaza el texto del diálogo de abandonar la partida en línea (partida de torneo). */
    discardOnlineText: String? = null,
    onContinueOnline: () -> Unit = {},
    onDiscardOnline: () -> Unit = {},
    onLocal: () -> Unit,
    onComputer: () -> Unit,
    onCampaign: () -> Unit,
    onNearby: () -> Unit,
    onOnline: () -> Unit,
    onTournaments: () -> Unit,
    onSettings: () -> Unit,
    onStats: () -> Unit,
    onRules: () -> Unit,
) {
    var discarding by remember { mutableStateOf(false) }
    var discardingOnline by remember { mutableStateOf(false) }
    val options: @Composable () -> Unit = {
        if (saved != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.saved_game), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.saved_game_players, saved.first, saved.second))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onContinue, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.continue_game))
                        }
                        OutlinedButton(onClick = { discarding = true }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.discard_game))
                        }
                    }
                }
            }
        }
        if (savedOnline != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.saved_online_game), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.saved_online_game_rival, savedOnline))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onContinueOnline, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.continue_game))
                        }
                        OutlinedButton(onClick = { discardingOnline = true }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.discard_game))
                        }
                    }
                }
            }
        }
        Button(onClick = onLocal, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.play_local))
        }
        OutlinedButton(onClick = onComputer, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.play_computer))
        }
        OutlinedButton(onClick = onCampaign, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.campaign))
        }
        OutlinedButton(onClick = onNearby, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.play_nearby))
        }
        OutlinedButton(onClick = onOnline, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.play_online))
        }
        OutlinedButton(onClick = onTournaments, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.tournaments))
        }
        TextButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings))
        }
        TextButton(onClick = onStats, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.stats))
        }
        TextButton(onClick = onRules, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.how_to_play))
        }
    }
    if (isLandscape()) {
        // Horizontal: la marca a la izquierda y las opciones a la derecha, con desplazamiento si no entran.
        Row(
            Modifier.fillMaxSize().padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(12.dp)) { Brand() }
            Column(
                Modifier.widthIn(max = 420.dp).weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { options() }
        }
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Brand()
                options()
            }
        }
    }
    if (discarding && saved != null) {
        AlertDialog(
            onDismissRequest = { discarding = false },
            title = { Text(stringResource(R.string.discard_game_title)) },
            text = { Text(stringResource(
                if (savedCountsAsLoss) R.string.discard_game_text_computer_loss else R.string.discard_game_text,
                saved.first, saved.second,
            )) },
            confirmButton = {
                TextButton(onClick = {
                    discarding = false
                    onDiscard()
                }) { Text(stringResource(R.string.discard_game)) }
            },
            dismissButton = {
                TextButton(onClick = { discarding = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    if (discardingOnline && savedOnline != null) {
        AlertDialog(
            onDismissRequest = { discardingOnline = false },
            title = { Text(stringResource(R.string.discard_online_game_title)) },
            text = { Text(discardOnlineText ?: stringResource(R.string.discard_online_game_text, savedOnline)) },
            confirmButton = {
                TextButton(onClick = {
                    discardingOnline = false
                    onDiscardOnline()
                }) { Text(stringResource(R.string.discard_game)) }
            },
            dismissButton = {
                TextButton(onClick = { discardingOnline = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
internal fun SettingsScreen(
    settings: PlayerSettings,
    update: (PlayerSettings) -> Unit,
    onBack: () -> Unit,
    onGallery: () -> Unit,
) {
    Screen(R.string.settings, onBack) {
        OutlinedTextField(
            value = settings.playerName,
            onValueChange = { update(settings.copy(playerName = it)) },
            label = { Text(stringResource(R.string.player_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Toggle(R.string.sound, settings.sound) { update(settings.copy(sound = it)) }
        Toggle(R.string.vibration, settings.vibration) { update(settings.copy(vibration = it)) }
        Text(stringResource(R.string.appearance), style = MaterialTheme.typography.titleLarge)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeId.entries.forEach { id ->
                val selected = id == settings.theme
                Card {
                    Row(
                        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) {
                            update(settings.copy(theme = id))
                        }.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Column {
                            Text(stringResource(id.theme.name), style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(id.theme.description))
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = onGallery, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.gallery))
        }
    }
}

@Composable
private fun Toggle(@StringRes label: Int, checked: Boolean, onChecked: (Boolean) -> Unit) {
    val title = stringResource(label)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title)
        Switch(checked, onChecked, modifier = Modifier.semantics { contentDescription = title })
    }
}

@Composable
internal fun Rules(onBack: () -> Unit) {
    Screen(R.string.how_to_play, onBack) {
        listOf(
            R.string.rules_deploy_title to R.string.rules_deploy,
            R.string.rules_fire_title to R.string.rules_fire,
            R.string.rules_win_title to R.string.rules_win,
        ).forEach { (title, detail) ->
            Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(detail))
        }
    }
}
