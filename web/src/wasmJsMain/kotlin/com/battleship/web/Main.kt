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
import com.battleship.AndroidApp
import com.battleship.BattleshipApp
import com.battleship.GameMode
import com.battleship.Host
import com.battleship.Language
import com.battleship.Settings
import com.battleship.game.CampaignStore
import com.battleship.game.ComputerStatsStore
import com.battleship.game.LocalMatchStore
import com.battleship.game.RulesStore
import com.battleship.online.OnlineGames
import com.battleship.online.OnlineMatchStore
import com.battleship.online.OnlineSetup
import com.battleship.online.TournamentMatchStore
import com.battleship.res.*
import com.battleship.setPageLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.configureWebResources
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.preloadImageVector

/** Los modos de la web. En false, el menú lo muestra y avisa que todavía no está disponible. */
private val webModes = mapOf(
    GameMode.Computer to true,
    GameMode.Campaign to true,
    GameMode.Online to true,
    GameMode.Tournaments to true,
)

@OptIn(ExperimentalComposeUiApi::class, ExperimentalResourceApi::class)
fun main() {
    // Los recursos se piden desde la raíz: el sitio abre la app en cualquier dirección, también en /a/b/.
    configureWebResources { resourcePathMapping { path -> "/$path" } }
    val settings = Settings(BrowserStorage("player_settings"))
    val feedback = WebFeedback(settings)
    val tab = TabLifecycle()
    tab.lifecycle.addObserver(LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_STOP) feedback.stop()
    })
    val matches = LocalMatchStore(BrowserStorage("local_match"))
    val stats = ComputerStatsStore(BrowserStorage("computer_stats"))
    val campaign = CampaignStore(BrowserStorage("campaign"))
    val online = OnlineMatchStore(BrowserStorage("online_match"))
    val tournament = TournamentMatchStore(BrowserStorage("tournament_match"))
    val savedGames = SavedGameOwner()
    var localMatchIsMine = false
    val firebase by lazy { BrowserFirebase.create() }
    val host = Host(
        settings = settings,
        matches = matches,
        stats = stats,
        campaign = campaign,
        online = online,
        tournament = tournament,
        rules = RulesStore(BrowserStorage("remembered_rules")),
        modes = webModes,
        androidApp = androidAppFor(userAgent(), touchPoints()),
        onlineSetup = { firebase?.setup ?: OnlineSetup.NotConfigured },
        openOnline = {
            firebase?.account?.restored()
            savedGames.own("online_match").also { mine ->
                if (mine && OnlineGames.game == null) {
                    online.reload()
                    tournament.reload()
                }
            }
        },
        lifecycle = tab,
        ownSavedGame = { game ->
            val mine = savedGames.own(game)
            // Desde que se abrió esta pestaña, otra pudo jugar y cerrarse: lo leído al abrir ya no vale.
            if (mine && game == "local_match" && !localMatchIsMine) {
                localMatchIsMine = true
                matches.reload()
                stats.reload()
                campaign.reload()
            }
            mine
        },
        loadTheme = { theme -> loadTheme(theme, feedback) },
    )
    ComposeViewport("app") {
        val language = settings.current.language
        if (resourcesLoaded(host, language)) {
            LaunchedEffect(language) { setTitle(getString(Res.string.app_name)) }
            BrowserBack()
            BattleshipApp(host, feedback)
            LaunchedEffect(Unit) { removeLoading() }
        }
    }
}

/**
 * Los textos y los recursos del tema guardado llegan por la red, y hasta que llegan Compose dibuja
 * textos vacíos y otra letra. La app espera a tenerlos detrás del indicador de carga. Si algo no
 * llega, abre igual. Los demás temas se bajan al elegirlos.
 */
@OptIn(ExperimentalResourceApi::class)
@Composable
private fun resourcesLoaded(host: Host, chosen: Language): Boolean {
    // El tema con el que abre la app: cambiarlo después no vuelve a esperar.
    val theme = remember { host.settings.current.theme.theme }
    var themeReady by remember { mutableStateOf(false) }
    var texts by remember { mutableStateOf(false) }
    var waited by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Uno por archivo de textos: el archivo se lee entero. Los dos idiomas, para que cambiar no espere a la red.
        // Termina en el elegido. Si la app ya se abrió por la espera máxima, no se le cambia el idioma.
        for (language in Language.entries.sortedBy { it == chosen }) {
            if (waited) break
            setPageLanguage(language.tag)
            getString(Res.string.app_name)
            getString(Res.string.minimal_description)
            getString(Res.string.paper_description)
        }
        texts = true
    }
    LaunchedEffect(Unit) {
        try {
            host.loadTheme?.invoke(theme)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Sin un sonido se juega igual; si faltan las letras, abajo se espera hasta el máximo.
        }
        themeReady = true
    }
    LaunchedEffect(Unit) {
        delay(MAX_WAIT_MS)
        waited = true
    }
    val mark by preloadImageVector(Res.drawable.battleship_mark)
    val fonts = theme.typography.run { displayLarge.loaded() && bodyLarge.loaded() }
    return waited || texts && mark != null && themeReady && fonts
}

/** Un iPad se presenta como una Mac; se lo distingue porque tiene pantalla táctil. */
internal fun androidAppFor(userAgent: String, touchPoints: Int): AndroidApp =
    if (Regex("iPhone|iPad|iPod").containsMatchIn(userAgent) || "Macintosh" in userAgent && touchPoints > 1) AndroidApp.UseBrowser
    else AndroidApp.Download

private fun userAgent(): String = js("navigator.userAgent")

private fun touchPoints(): Int = js("navigator.maxTouchPoints")

private fun setTitle(text: String): Unit = js("{ document.title = text; }")

private const val MAX_WAIT_MS = 15_000L

/** Mientras una letra carga, Compose pone en su lugar una del sistema. */
@OptIn(ExperimentalTextApi::class)
private fun TextStyle.loaded() = (fontFamily as FontListFontFamily).fonts.none { it is SystemFont }

private fun removeLoading(): Unit = js("document.getElementById('loading').remove()")
