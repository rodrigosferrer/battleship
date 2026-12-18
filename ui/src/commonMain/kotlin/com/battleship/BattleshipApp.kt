package com.battleship

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.battleship.engine.Player
import com.battleship.online.OnlineGames
import com.battleship.online.OnlineSetup
import com.battleship.online.TournamentGames
import com.battleship.res.*
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.LocalBattleshipTheme
import com.battleship.ui.AndroidAppScreen
import com.battleship.theme.ThemeId
import com.battleship.ui.Brand
import com.battleship.ui.Gallery
import com.battleship.ui.MainMenu
import com.battleship.ui.Rules
import com.battleship.ui.SettingsScreen
import com.battleship.ui.StatsScreen
import com.battleship.ui.game.CampaignSetup
import com.battleship.ui.game.ComputerSetup
import com.battleship.ui.game.LocalGame
import com.battleship.ui.game.LocalSetup
import com.battleship.ui.game.rememberWithLocalMatch
import com.battleship.ui.online.OnlineScreen
import com.battleship.ui.shownName
import com.battleship.ui.tournament.TournamentsScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** La app entera, igual en Android y en la web: lo que cambia entre las dos viene en [host]. */
@Composable
fun BattleshipApp(host: Host, feedback: Feedback) {
    val theme = host.settings.current.theme.theme
    val language = host.settings.current.language
    ApplyLanguage(language)
    MaterialTheme(colorScheme = theme.colors, typography = theme.typography) {
        CompositionLocalProvider(
            LocalHost provides host,
            LocalLanguage provides language,
            LocalLifecycleOwner provides host.lifecycle,
            LocalBattleshipTheme provides theme,
            LocalFeedback provides feedback,
            LocalContentColor provides theme.colors.onBackground,
        ) {
            Box(Modifier.fillMaxSize()) {
                theme.Background(Modifier.matchParentSize())
                Navigation(host, Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing))
            }
        }
    }
}

/** Estático: al cambiar de idioma se recompone todo lo de adentro, que si no seguiría con los textos de antes. */
private val LocalLanguage = staticCompositionLocalOf { Language.EN }

private object Route {
    const val Splash = "splash"
    const val Menu = "menu"
    const val Settings = "settings"
    const val Gallery = "gallery"
    const val Rules = "rules"
    const val LocalGame = "local_game"
    const val LocalMatch = "local_match"
    const val ComputerGame = "computer_game"
    const val Campaign = "campaign"
    const val Stats = "stats"
    const val NearbyGame = "nearby_game"
    const val Online = "online"
    const val Tournaments = "tournaments"
    const val AndroidApp = "android_app"
}

@Composable
private fun Navigation(host: Host, modifier: Modifier) {
    val settings = host.settings
    val matches = host.matches
    val statsStore = host.stats
    val campaignStore = host.campaign
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val feedback = LocalFeedback.current
    fun go(route: String) {
        feedback.play(FeedbackEvent.Button)
        nav.navigate(route) { launchSingleTop = true }
    }
    val back: () -> Unit = {
        feedback.play(FeedbackEvent.Button)
        nav.popBackStack()
    }
    fun update(next: PlayerSettings) {
        val renamed = next.playerName != settings.current.playerName
        settings.update(next)
        feedback.applySettings()
        if (!renamed) feedback.play(FeedbackEvent.Button)
    }
    // La carga de un tema sigue aunque la persona salga de los ajustes; elegir otro la reemplaza.
    var themeJob by remember { mutableStateOf<Job?>(null) }
    var loadingTheme by remember { mutableStateOf<ThemeId?>(null) }
    var failedTheme by remember { mutableStateOf<ThemeId?>(null) }
    fun chooseTheme(id: ThemeId) {
        themeJob?.cancel()
        loadingTheme = null
        failedTheme = null
        val load = host.loadTheme
        if (load == null || id == settings.current.theme) return update(settings.current.copy(theme = id))
        loadingTheme = id
        themeJob = scope.launch {
            val loaded = try {
                load(id.theme)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) { // en la web, una promesa rechazada no llega como Exception
                false
            }
            loadingTheme = null
            if (loaded) update(settings.current.copy(theme = id)) else failedTheme = id
        }
    }
    NavHost(nav, startDestination = Route.Splash, modifier = modifier) {
        composable(Route.Splash) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { Brand() }
            }
            LaunchedEffect(Unit) {
                delay(650)
                nav.navigate(Route.Menu) { popUpTo(Route.Splash) { inclusive = true } }
            }
        }
        composable(Route.Menu) {
            val online = host.online
            val saved = matches.resumable
            // La partida en línea guardada puede ser de un torneo: se vuelve a ella desde el torneo.
            val tournamentMatch = host.tournament
            val linked = TournamentGames.active(tournamentMatch, online)
            val withLocalMatch = rememberWithLocalMatch()
            MainMenu(
                modes = host.modes,
                saved = saved?.let { it.shownName(Player.ONE) to it.shownName(Player.TWO) },
                savedCountsAsLoss = saved?.countsAsLossOnAbandon == true,
                onContinue = { withLocalMatch { go(Route.LocalMatch) } },
                onDiscard = {
                    withLocalMatch {
                        // Si otra pestaña cambió la partida, no es la que la persona confirmó descartar.
                        val match = matches.resumable?.takeIf { it.id == saved?.id } ?: return@withLocalMatch
                        if (match.countsAsLossOnAbandon) statsStore.recordAbandoned(match)
                        matches.discard()
                    }
                },
                onLocal = { go(Route.LocalGame) },
                onComputer = { go(Route.ComputerGame) },
                onCampaign = { go(Route.Campaign) },
                onNearby = { go(Route.NearbyGame) },
                savedOnline = online.saved?.rivalName?.let { shownName(it) },
                discardOnlineText = linked?.takeIf { it.battle && !it.reported }
                    ?.let { stringResource(Res.string.discard_tournament_game_text, shownName(it.rivalName)) },
                onContinueOnline = { go(if (linked != null) Route.Tournaments else Route.Online) },
                onDiscardOnline = {
                    val backend = (host.onlineSetup() as? OnlineSetup.Ready)?.backend
                    val discard = {
                        if (!TournamentGames.discardSaved(tournamentMatch, online, backend)) OnlineGames.discardSaved(online, backend)
                    }
                    val open = host.openOnline
                    // Si la partida está abierta en otra pestaña, el modo en línea lo avisa.
                    if (open == null) discard() else scope.launch { if (open()) discard() else go(Route.Online) }
                },
                onOnline = { go(if (linked != null) Route.Tournaments else Route.Online) },
                onTournaments = { go(Route.Tournaments) },
                onSettings = { go(Route.Settings) },
                onStats = { go(Route.Stats) },
                onRules = { go(Route.Rules) },
                onAndroidApp = host.androidApp?.let { { go(Route.AndroidApp) } },
            )
        }
        composable(Route.Settings) {
            SettingsScreen(
                settings = settings.current,
                canVibrate = feedback.canVibrate,
                loadingTheme = loadingTheme,
                failedTheme = failedTheme,
                update = ::update,
                onTheme = ::chooseTheme,
                onBack = back,
                onGallery = { go(Route.Gallery) },
            )
        }
        composable(Route.Gallery) { Gallery(back) }
        composable(Route.Rules) { Rules(back) }
        composable(Route.AndroidApp) { AndroidAppScreen(canInstall = host.androidApp == AndroidApp.Download, back) }
        composable(Route.Stats) {
            val withLocalMatch = rememberWithLocalMatch()
            StatsScreen(
                stats = statsStore.stats,
                onClear = { withLocalMatch { statsStore.clear() } },
                onBack = back,
            )
        }
        composable(Route.LocalGame) {
            LocalSetup(matches, statsStore, onStarted = {
                nav.navigate(Route.LocalMatch) { popUpTo(Route.Menu) }
            }, onBack = back)
        }
        composable(Route.ComputerGame) {
            ComputerSetup(matches, statsStore, settings.current.playerName, onStarted = {
                nav.navigate(Route.LocalMatch) { popUpTo(Route.Menu) }
            }, onBack = back)
        }
        composable(Route.Campaign) {
            CampaignSetup(matches, statsStore, campaignStore, settings.current.playerName, onStarted = {
                nav.navigate(Route.LocalMatch) { popUpTo(Route.Campaign) }
            }, onBack = back)
        }
        composable(Route.LocalMatch) {
            LocalGame(matches, statsStore, campaignStore, onExit = {
                // Al salir hacia la campaña, la partida que se va todavía se recompone sin partida y llama acá.
                if (nav.currentBackStackEntry?.destination?.route != Route.LocalMatch) return@LocalGame
                if (!nav.popBackStack(Route.Menu, inclusive = false)) {
                    nav.navigate(Route.Menu) { popUpTo(0) }
                }
            }, onCampaign = {
                // Si la partida se retomó desde el menú, la campaña no está en la pila.
                if (!nav.popBackStack(Route.Campaign, inclusive = false)) {
                    nav.navigate(Route.Campaign) { popUpTo(Route.Menu) }
                }
            })
        }
        composable(Route.Online) {
            var tournament by remember { mutableStateOf(false) }
            val exit = {
                if (!nav.popBackStack(Route.Menu, inclusive = false)) {
                    nav.navigate(Route.Menu) { popUpTo(0) }
                }
            }
            if (tournament) TournamentsScreen(settings.current.playerName, exit)
            else OnlineScreen(settings.current.playerName, onTournament = { tournament = true }, exit)
        }
        composable(Route.Tournaments) {
            TournamentsScreen(settings.current.playerName, onExit = {
                if (!nav.popBackStack(Route.Menu, inclusive = false)) {
                    nav.navigate(Route.Menu) { popUpTo(0) }
                }
            })
        }
        composable(Route.NearbyGame) {
            host.nearby(settings.current.playerName) {
                if (!nav.popBackStack(Route.Menu, inclusive = false)) {
                    nav.navigate(Route.Menu) { popUpTo(0) }
                }
            }
        }
    }
}
