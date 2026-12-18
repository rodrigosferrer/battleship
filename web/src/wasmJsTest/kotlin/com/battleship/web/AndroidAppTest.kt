@file:OptIn(ExperimentalTestApi::class)

package com.battleship.web

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.battleship.AndroidApp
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
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Bajar la app de Android desde el menú. Cómo se ve cada pantalla lo prueba [LanguageTest]. */
class AndroidAppTest {
    private val opened = mutableListOf<String>()

    @BeforeTest
    fun start() = fakeAudio()

    @AfterTest
    fun end() = restoreAudio()

    @Test
    fun theButtonOpensTheLatestRelease() = runSkikoComposeUiTest(Size(360f, 640f)) {
        open(AndroidApp.Download)
        onNodeWithText("Android app").performScrollTo().performClick()
        waitFor("Download the app")
        onNodeWithText("Download the app").performScrollTo().performClick()
        assertEquals(listOf("https://github.com/rodrigosferrer/battleship/releases/latest/download/naval-battle.apk"), opened)
    }

    /** La app de Android no pone [Host.androidApp]. */
    @Test
    fun theAndroidAppDoesNotShowTheOption() = runSkikoComposeUiTest(Size(360f, 640f)) {
        open(null)
        assertEquals(0, onAllNodes(hasText("Android app")).fetchSemanticsNodes().size)
    }

    @Test
    fun iPhonesAndIPadsPlayInTheBrowser() {
        val iPhone = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.2 Mobile/15E148 Safari/604.1"
        val mac = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.2 Safari/605.1.15"
        val android = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"
        assertEquals(AndroidApp.UseBrowser, androidAppFor(iPhone, 5))
        assertEquals(AndroidApp.UseBrowser, androidAppFor(mac, 5), "iPad")
        assertEquals(AndroidApp.Download, androidAppFor(mac, 0))
        assertEquals(AndroidApp.Download, androidAppFor(android, 5))
    }

    private suspend fun SkikoComposeUiTest.open(androidApp: AndroidApp?) {
        val settings = Settings(MemoryStorage())
        val host = Host(
            settings = settings,
            matches = LocalMatchStore(MemoryStorage()),
            stats = ComputerStatsStore(MemoryStorage()),
            campaign = CampaignStore(MemoryStorage()),
            online = OnlineMatchStore(MemoryStorage()),
            tournament = TournamentMatchStore(MemoryStorage()),
            rules = RulesStore(MemoryStorage()),
            modes = GameMode.entries.associateWith { true },
            androidApp = androidApp,
            onlineSetup = { OnlineSetup.NotConfigured },
            lifecycle = object : LifecycleOwner {
                override val lifecycle = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
            },
        )
        val browser = object : UriHandler {
            override fun openUri(uri: String) { opened += uri }
        }
        setContent {
            CompositionLocalProvider(LocalUriHandler provides browser) { BattleshipApp(host, WebFeedback(settings)) }
        }
        mainClock.advanceTimeBy(1_000)
        waitFor("How to play")
    }
}
