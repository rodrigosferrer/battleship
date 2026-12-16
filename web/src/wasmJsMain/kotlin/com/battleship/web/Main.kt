@file:OptIn(ExperimentalWasmJsInterop::class)

package com.battleship.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.platform.SystemFont
import androidx.compose.ui.window.ComposeViewport
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.battleship.BattleshipApp
import com.battleship.GameMode
import com.battleship.Host
import com.battleship.Settings
import com.battleship.game.CampaignStore
import com.battleship.game.ComputerStatsStore
import com.battleship.game.LocalMatchStore
import com.battleship.game.RulesStore
import com.battleship.online.OnlineMatchStore
import com.battleship.online.OnlineSetup
import com.battleship.online.TournamentMatchStore
import com.battleship.res.*
import com.battleship.theme.ThemeId
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.preloadImageVector

/** Los modos de la web. En false, el menú lo muestra y avisa que todavía no está disponible. */
private val webModes = mapOf(
    GameMode.Computer to true,
    GameMode.Campaign to true,
    GameMode.Online to false,
    GameMode.Tournaments to false,
)

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val settings = Settings(BrowserStorage("player_settings"))
    val feedback = WebFeedback(settings)
    val tab = TabLifecycle()
    tab.lifecycle.addObserver(LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_STOP) feedback.stop()
    })
    val matches = LocalMatchStore(BrowserStorage("local_match"))
    val stats = ComputerStatsStore(BrowserStorage("computer_stats"))
    val campaign = CampaignStore(BrowserStorage("campaign"))
    val owner = SavedGameOwner()
    var localMatchIsMine = false
    val host = Host(
        settings = settings,
        matches = matches,
        stats = stats,
        campaign = campaign,
        online = OnlineMatchStore(BrowserStorage("online_match")),
        tournament = TournamentMatchStore(BrowserStorage("tournament_match")),
        rules = RulesStore(BrowserStorage("remembered_rules")),
        modes = webModes,
        // La web todavía no tiene conexión con Firebase. Cuando la tenga, la arma con [firebaseConfig].
        onlineSetup = { OnlineSetup.NotConfigured },
        lifecycle = tab,
        ownSavedGame = { game ->
            val mine = owner.own(game)
            // Desde que se abrió esta pestaña, otra pudo jugar y cerrarse: lo leído al abrir ya no vale.
            if (mine && game == "local_match" && !localMatchIsMine) {
                localMatchIsMine = true
                matches.reload()
                stats.reload()
                campaign.reload()
            }
            mine
        },
    )
    ComposeViewport("app") {
        if (resourcesLoaded()) {
            BrowserBack()
            BattleshipApp(host, feedback)
            LaunchedEffect(Unit) { removeLoading() }
        }
    }
}

/**
 * Los textos y las letras llegan por la red, y hasta que llegan Compose dibuja textos vacíos y otra
 * letra. La app espera a tenerlos detrás del indicador de carga. Si algo no llega, abre igual.
 */
@OptIn(ExperimentalResourceApi::class)
@Composable
private fun resourcesLoaded(): Boolean {
    var texts by remember { mutableStateOf(false) }
    var waited by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Uno por archivo de textos: el archivo se lee entero.
        getString(Res.string.app_name)
        getString(Res.string.theme_minimal)
        getString(Res.string.theme_paper)
        texts = true
    }
    LaunchedEffect(Unit) {
        delay(MAX_WAIT_MS)
        waited = true
    }
    val mark by preloadImageVector(Res.drawable.battleship_mark)
    val fonts = ThemeId.entries.map { id -> id.theme.typography.run { displayLarge.loaded() && bodyLarge.loaded() } }
    return waited || texts && mark != null && fonts.all { it }
}

private const val MAX_WAIT_MS = 15_000L

/** Mientras una letra carga, Compose pone en su lugar una del sistema. */
@OptIn(ExperimentalTextApi::class)
private fun TextStyle.loaded() = (fontFamily as FontListFontFamily).fonts.none { it is SystemFont }

private fun removeLoading(): Unit = js("document.getElementById('loading').remove()")
