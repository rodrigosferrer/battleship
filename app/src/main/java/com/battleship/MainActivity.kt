package com.battleship

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.luminance
import com.battleship.game.CampaignStore
import com.battleship.game.ComputerStatsStore
import com.battleship.game.LocalMatchStore
import com.battleship.game.RulesStore
import com.battleship.game.get
import com.battleship.game.of
import com.battleship.online.OnlineMatchStore
import com.battleship.online.TournamentMatchStore
import com.battleship.online.onlineSetup
import com.battleship.ui.nearby.NearbyGame

class MainActivity : ComponentActivity() {
    private lateinit var feedback: AndroidFeedback
    private val topResumed = mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Settings.of(applicationContext)
        feedback = AndroidFeedback(applicationContext, settings)
        val host = Host(
            settings = settings,
            matches = LocalMatchStore.get(applicationContext),
            stats = ComputerStatsStore.get(applicationContext),
            campaign = CampaignStore.get(applicationContext),
            online = OnlineMatchStore.get(applicationContext),
            tournament = TournamentMatchStore.get(applicationContext),
            rules = RulesStore.of(applicationContext),
            modes = GameMode.entries.associateWith { true },
            onlineSetup = { onlineSetup(this) },
            lifecycle = this,
            recreating = { isChangingConfigurations },
            closing = { isFinishing || isDestroyed || isChangingConfigurations },
            nearby = { playerName, onExit -> NearbyGame(playerName, onExit) },
        )
        setContent {
            val theme = settings.current.theme.theme
            SideEffect {
                val dark = theme.colors.background.luminance() < .5f
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.BLACK)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            CompositionLocalProvider(LocalTopResumed provides topResumed) { BattleshipApp(host, feedback) }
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
