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
internal fun MainMenu(onLocal: () -> Unit, onNearby: () -> Unit, onSettings: () -> Unit, onRules: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Brand()
            Button(onClick = onLocal, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.play_local))
            }
            OutlinedButton(onClick = onNearby, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.play_nearby))
            }
            TextButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.settings))
            }
            TextButton(onClick = onRules, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.how_to_play))
            }
        }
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

@Composable
internal fun ComingSoon(@StringRes mode: Int, onBack: () -> Unit) {
    Screen(mode, onBack) {
        Text(stringResource(R.string.coming_soon), style = MaterialTheme.typography.titleLarge)
    }
}
