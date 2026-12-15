package com.battleship

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.battleship.game.get
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.LocalBattleshipTheme
import com.battleship.ui.Brand
import com.battleship.ui.Gallery
import com.battleship.ui.MainMenu
import com.battleship.ui.Rules
import com.battleship.ui.SettingsScreen
import com.battleship.game.CampaignStore
import com.battleship.game.ComputerStatsStore
import com.battleship.game.LocalMatchStore
import com.battleship.ui.StatsScreen
import com.battleship.ui.game.CampaignSetup
import com.battleship.ui.game.ComputerSetup
import com.battleship.ui.game.LocalGame
import com.battleship.ui.game.LocalSetup
import com.battleship.ui.nearby.NearbyGame
import com.battleship.ui.online.OnlineScreen
import com.battleship.ui.tournament.TournamentsScreen
import com.battleship.online.OnlineFirebase
import com.battleship.online.OnlineGames
import com.battleship.online.TournamentGames
import com.battleship.online.TournamentMatchStore
import com.battleship.online.OnlineMatchStore
import com.battleship.online.OnlineSetup
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private lateinit var feedback: Feedback
    private val topResumed = mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Settings(applicationContext)
        val matches = LocalMatchStore.get(applicationContext)
        val statsStore = ComputerStatsStore.get(applicationContext)
        val campaignStore = CampaignStore.get(applicationContext)
        feedback = Feedback(applicationContext, settings)
        setContent {
            val theme = settings.current.theme.theme
            SideEffect {
                val dark = theme.colors.background.luminance() < .5f
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.BLACK)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            MaterialTheme(colorScheme = theme.colors, typography = theme.typography) {
                CompositionLocalProvider(
                    LocalBattleshipTheme provides theme,
                    LocalFeedback provides feedback,
                    LocalTopResumed provides topResumed,
                    LocalContentColor provides theme.colors.onBackground,
                ) {
                    Box(Modifier.fillMaxSize()) {
                        theme.Background(Modifier.matchParentSize())
                        Navigation(settings, matches, statsStore, campaignStore, Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing))
                    }
                }
            }
        }
    }

    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        topResumed.value = isTopResumedActivity
    }

    override fun onStop() {
        feedback.stop()
        super.onStop()
    }

    override fun onDestroy() {
        feedback.close()
        super.onDestroy()
    }
}

/**
 * Si la actividad es la que está al frente (Android 10+). Con navegación por gestos, al abrir
 * Recientes la app sigue RESUMED y conserva el foco hasta soltar el dedo, pero esto pasa a false
 * apenas empieza el gesto. En Android 9 o anterior queda siempre en true: ahí Recientes pausa la
 * actividad.
 */
val LocalTopResumed = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(true) }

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
}

@Composable
private fun Navigation(
    settings: Settings,
    matches: LocalMatchStore,
    statsStore: ComputerStatsStore,
    campaignStore: CampaignStore,
    modifier: Modifier,
) {
    val nav = rememberNavController()
    val feedback = LocalFeedback.current
    fun go(route: String) {
        feedback.play(FeedbackEvent.Button)
        nav.navigate(route) { launchSingleTop = true }
    }
    val back: () -> Unit = {
        feedback.play(FeedbackEvent.Button)
        nav.popBackStack()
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
            val context = LocalContext.current
            val online = remember { OnlineMatchStore.get(context) }
            val saved = matches.resumable
            // La partida en línea guardada puede ser de un torneo: se vuelve a ella desde el torneo.
            val tournamentMatch = remember { TournamentMatchStore.get(context) }
            val linked = TournamentGames.active(tournamentMatch, online)
            MainMenu(
                saved = saved?.let { it.names[0] to it.names[1] },
                savedCountsAsLoss = saved?.countsAsLossOnAbandon == true,
                onContinue = { go(Route.LocalMatch) },
                onDiscard = {
                    matches.resumable?.let { match ->
                        if (match.countsAsLossOnAbandon) statsStore.recordAbandoned(match)
                    }
                    matches.discard()
                },
                onLocal = { go(Route.LocalGame) },
                onComputer = { go(Route.ComputerGame) },
                onCampaign = { go(Route.Campaign) },
                onNearby = { go(Route.NearbyGame) },
                savedOnline = online.saved?.rivalName,
                discardOnlineText = linked?.takeIf { it.battle && !it.reported }
                    ?.let { stringResource(R.string.discard_tournament_game_text, it.rivalName) },
                onContinueOnline = { go(if (linked != null) Route.Tournaments else Route.Online) },
                onDiscardOnline = {
                    val backend = (OnlineFirebase.setup(context) as? OnlineSetup.Ready)?.backend
                    if (!TournamentGames.discardSaved(tournamentMatch, online, backend)) OnlineGames.discardSaved(online, backend)
                },
                onOnline = { go(if (linked != null) Route.Tournaments else Route.Online) },
                onTournaments = { go(Route.Tournaments) },
                onSettings = { go(Route.Settings) },
                onStats = { go(Route.Stats) },
                onRules = { go(Route.Rules) },
            )
        }
        composable(Route.Settings) {
            val current = settings.current
            SettingsScreen(current, update = { next ->
                settings.update(next)
                feedback.applySettings()
                if (next.playerName == current.playerName) feedback.play(FeedbackEvent.Button)
            }, onBack = back, onGallery = { go(Route.Gallery) })
        }
        composable(Route.Gallery) { Gallery(back) }
        composable(Route.Rules) { Rules(back) }
        composable(Route.Stats) {
            StatsScreen(
                stats = statsStore.stats,
                onClear = { statsStore.clear() },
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
            OnlineScreen(settings.current.playerName, onExit = {
                if (!nav.popBackStack(Route.Menu, inclusive = false)) {
                    nav.navigate(Route.Menu) { popUpTo(0) }
                }
            })
        }
        composable(Route.Tournaments) {
            TournamentsScreen(settings.current.playerName, onExit = {
                if (!nav.popBackStack(Route.Menu, inclusive = false)) {
                    nav.navigate(Route.Menu) { popUpTo(0) }
                }
            })
        }
        composable(Route.NearbyGame) {
            NearbyGame(settings.current.playerName, onExit = {
                if (!nav.popBackStack(Route.Menu, inclusive = false)) {
                    nav.navigate(Route.Menu) { popUpTo(0) }
                }
            })
        }
    }
}
