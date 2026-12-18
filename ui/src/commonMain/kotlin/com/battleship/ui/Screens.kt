package com.battleship.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalUriHandler
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.battleship.GameMode
import com.battleship.Language
import com.battleship.LocalFeedback
import com.battleship.LocalHost
import com.battleship.PlayerSettings
import com.battleship.res.*
import org.jetbrains.compose.resources.StringResource
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.ThemeId

internal val LocalScreenScroll = staticCompositionLocalOf<ScrollState> {
    error("Screen scroll state is missing")
}

@Composable
fun Screen(
    title: StringResource,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            TextButton(onClick = onBack, modifier = Modifier.padding(start = 8.dp)) {
                Text(stringResource(Res.string.back))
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
internal fun Brand(action: @Composable () -> Unit = {}) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(Res.drawable.battleship_mark),
            contentDescription = null,
            modifier = Modifier.size(78.dp),
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
        )
        action()
    }
    Text(
        stringResource(Res.string.app_name),
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.displayLarge,
    )
}

/** Lo que se cambia sin entrar a Ajustes. */
@Composable
private fun MenuControls() {
    Row {
        SoundButton()
        LanguageButtons()
    }
}

/** El «Idioma» de Ajustes, con el idioma elegido resaltado. */
@Composable
private fun LanguageButtons() {
    val settings = LocalHost.current.settings
    val feedback = LocalFeedback.current
    Row(Modifier.selectableGroup()) {
        Language.entries.forEach { language ->
            val selected = language == settings.current.language
            Box(
                Modifier.size(48.dp).selectable(selected, role = Role.RadioButton) {
                    settings.update(settings.current.copy(language = language))
                    feedback.play(FeedbackEvent.Button)
                }.padding(4.dp).background(
                    if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    MaterialTheme.shapes.small,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    language.tag.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = language.label },
                )
            }
        }
    }
}

@Composable
internal fun MainMenu(
    modes: Map<GameMode, Boolean>,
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
    /** Null: el menú no ofrece la app de Android. */
    onAndroidApp: (() -> Unit)?,
) {
    var discarding by remember { mutableStateOf(false) }
    var discardingOnline by remember { mutableStateOf(false) }
    var unavailable by remember { mutableStateOf<StringResource?>(null) }
    val options: @Composable () -> Unit = {
        if (saved != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.saved_game), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(Res.string.saved_game_players, saved.first, saved.second))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onContinue, modifier = Modifier.weight(1f)) {
                            Text(stringResource(Res.string.continue_game))
                        }
                        OutlinedButton(onClick = { discarding = true }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(Res.string.discard_game))
                        }
                    }
                }
            }
        }
        if (savedOnline != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.saved_online_game), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(Res.string.saved_online_game_rival, savedOnline))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onContinueOnline, modifier = Modifier.weight(1f)) {
                            Text(stringResource(Res.string.continue_game))
                        }
                        OutlinedButton(onClick = { discardingOnline = true }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(Res.string.discard_game))
                        }
                    }
                }
            }
        }
        val entries = listOf(
            Triple(GameMode.Local, Res.string.play_local, onLocal),
            Triple(GameMode.Computer, Res.string.play_computer, onComputer),
            Triple(GameMode.Campaign, Res.string.campaign, onCampaign),
            Triple(GameMode.Nearby, Res.string.play_nearby, onNearby),
            Triple(GameMode.Online, Res.string.play_online, onOnline),
            Triple(GameMode.Tournaments, Res.string.tournaments, onTournaments),
        ).filter { (mode) -> mode in modes }
        entries.forEachIndexed { index, (mode, label, open) ->
            val onClick = { if (modes[mode] == true) open() else unavailable = label }
            if (index == 0) Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(stringResource(label)) }
            else OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(stringResource(label)) }
        }
        TextButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.settings))
        }
        TextButton(onClick = onStats, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.stats))
        }
        TextButton(onClick = onRules, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.how_to_play))
        }
        if (onAndroidApp != null) TextButton(onClick = onAndroidApp, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.android_app))
        }
    }
    if (isLandscape()) {
        // Horizontal: la marca a la izquierda y las opciones a la derecha, con desplazamiento si no entran.
        Row(
            Modifier.fillMaxSize().padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(12.dp)) { Brand { MenuControls() } }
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
                Brand { MenuControls() }
                options()
            }
        }
    }
    unavailable?.let { mode ->
        AlertDialog(
            onDismissRequest = { unavailable = null },
            title = { Text(stringResource(mode)) },
            text = { Text(stringResource(Res.string.mode_unavailable)) },
            confirmButton = {
                TextButton(onClick = { unavailable = null }) { Text(stringResource(Res.string.accept)) }
            },
        )
    }
    if (discarding && saved != null) {
        AlertDialog(
            onDismissRequest = { discarding = false },
            title = { Text(stringResource(Res.string.discard_game_title)) },
            text = { Text(stringResource(
                if (savedCountsAsLoss) Res.string.discard_game_text_computer_loss else Res.string.discard_game_text,
                saved.first, saved.second,
            )) },
            confirmButton = {
                TextButton(onClick = {
                    discarding = false
                    onDiscard()
                }) { Text(stringResource(Res.string.discard_game)) }
            },
            dismissButton = {
                TextButton(onClick = { discarding = false }) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }
    if (discardingOnline && savedOnline != null) {
        AlertDialog(
            onDismissRequest = { discardingOnline = false },
            title = { Text(stringResource(Res.string.discard_online_game_title)) },
            text = { Text(discardOnlineText ?: stringResource(Res.string.discard_online_game_text, savedOnline)) },
            confirmButton = {
                TextButton(onClick = {
                    discardingOnline = false
                    onDiscardOnline()
                }) { Text(stringResource(Res.string.discard_game)) }
            },
            dismissButton = {
                TextButton(onClick = { discardingOnline = false }) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }
}

@Composable
internal fun SettingsScreen(
    settings: PlayerSettings,
    canVibrate: Boolean,
    /** El tema que se está bajando y el que no se pudo bajar. Mientras tanto sigue el de [settings]. */
    loadingTheme: ThemeId?,
    failedTheme: ThemeId?,
    update: (PlayerSettings) -> Unit,
    onTheme: (ThemeId) -> Unit,
    onBack: () -> Unit,
    onGallery: () -> Unit,
) {
    Screen(Res.string.settings, onBack) {
        OutlinedTextField(
            value = settings.playerName,
            onValueChange = { update(settings.copy(playerName = it)) },
            label = { Text(stringResource(Res.string.player_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Toggle(Res.string.sound, settings.sound) { update(settings.copy(sound = it)) }
        if (canVibrate) Toggle(Res.string.vibration, settings.vibration) { update(settings.copy(vibration = it)) }
        Text(stringResource(Res.string.language), style = MaterialTheme.typography.titleLarge)
        Column(Modifier.selectableGroup()) {
            Language.entries.forEach { language ->
                val selected = language == settings.language
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton) {
                        update(settings.copy(language = language))
                    },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selected, onClick = null)
                    Text(language.label)
                }
            }
        }
        Text(stringResource(Res.string.appearance), style = MaterialTheme.typography.titleLarge)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeId.entries.forEach { id ->
                val selected = id == settings.theme
                Card {
                    Row(
                        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) {
                            onTheme(id)
                        }.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Column {
                            Text(stringResource(id.theme.name), style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(id.theme.description))
                            if (id == loadingTheme) ThemeNotice(Res.string.theme_loading, MaterialTheme.colorScheme.primary)
                            if (id == failedTheme) ThemeNotice(Res.string.theme_load_failed, MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = onGallery, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.gallery))
        }
    }
}

@Composable
private fun ThemeNotice(text: StringResource, color: Color) = Text(
    stringResource(text),
    color = color,
    style = MaterialTheme.typography.labelLarge,
    modifier = Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
)

@Composable
private fun Toggle(label: StringResource, checked: Boolean, onChecked: (Boolean) -> Unit) {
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
    Screen(Res.string.how_to_play, onBack) {
        listOf(
            Res.string.rules_deploy_title to Res.string.rules_deploy,
            Res.string.rules_fire_title to Res.string.rules_fire,
            Res.string.rules_win_title to Res.string.rules_win,
        ).forEach { (title, detail) ->
            Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(detail))
        }
    }
}

/**
 * El APK de la última Release de GitHub: la dirección no cambia al publicar otro. El repositorio y el
 * nombre del archivo son los de scripts/publish-apk.sh.
 */
private const val APK_URL = "https://github.com/rodrigosferrer/battleship/releases/latest/download/naval-battle.apk"

@Composable
internal fun AndroidAppScreen(canInstall: Boolean, onBack: () -> Unit) {
    Screen(Res.string.android_app, onBack) {
        if (!canInstall) {
            Text(stringResource(Res.string.android_app_use_browser))
            return@Screen
        }
        val uriHandler = LocalUriHandler.current
        Text(stringResource(Res.string.android_app_requires))
        // Abre otra pestaña: la app y la partida siguen en esta.
        Button(onClick = { uriHandler.openUri(APK_URL) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.android_app_download))
        }
        Text(stringResource(Res.string.android_app_steps_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(Res.string.android_app_steps))
        Text(stringResource(Res.string.android_app_replace_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(Res.string.android_app_replace))
    }
}
