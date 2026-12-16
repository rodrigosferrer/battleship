@file:OptIn(ExperimentalWasmJsInterop::class, ExperimentalTestApi::class)

package com.battleship.web

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.battleship.BattleshipApp
import com.battleship.GameMode
import com.battleship.Host
import com.battleship.Language
import com.battleship.LocalFeedback
import com.battleship.LocalHost
import com.battleship.Settings
import com.battleship.setPageLanguage
import com.battleship.engine.Fleet
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.Player
import com.battleship.engine.Special
import com.battleship.engine.TurnTimer
import com.battleship.engine.GameState
import com.battleship.engine.ai.Difficulty
import com.battleship.game.CampaignStore
import com.battleship.game.ComputerStatsStore
import com.battleship.game.LocalMatch
import com.battleship.game.LocalMatchStore
import com.battleship.game.RulesStore
import com.battleship.game.Storage
import com.battleship.nearby.EndpointInfo
import com.battleship.nearby.Link
import com.battleship.nearby.NearbySession
import com.battleship.nearby.Stage
import com.battleship.nearby.NearbyState
import com.battleship.nearby.Role
import androidx.compose.runtime.key
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import com.battleship.nearby.Transport
import com.battleship.nearby.TransportEvent
import com.battleship.online.OnlineMatchStore
import com.battleship.online.OnlineSetup
import com.battleship.online.TournamentMatchStore
import com.battleship.res.*
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.LocalBattleshipTheme
import com.battleship.theme.ThemeId
import com.battleship.ui.game.BattleScreen
import com.battleship.ui.game.PlacementScreen
import com.battleship.ui.remote.RemoteGame
import com.battleship.ui.remote.RemoteMode
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** El botón de sonido en las pantallas de verdad, con los sonidos de la web sobre un audio que los cuenta. */
class SoundButtonTest {
    private val saved = MemoryStorage()
    private val settings = Settings(saved)
    private val matches = LocalMatchStore(MemoryStorage())
    private val host = Host(
        settings = settings,
        matches = matches,
        stats = ComputerStatsStore(MemoryStorage()),
        campaign = CampaignStore(MemoryStorage()),
        online = OnlineMatchStore(MemoryStorage()),
        tournament = TournamentMatchStore(MemoryStorage()),
        rules = RulesStore(MemoryStorage()),
        modes = GameMode.entries.associateWith { true },
        onlineSetup = { OnlineSetup.NotConfigured },
        lifecycle = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
        },
    )

    @BeforeTest
    fun start() {
        fakeAudio()
        // Los textos que busca esta prueba están en español; los dos idiomas los prueba [LanguageTest].
        settings.update(settings.current.copy(language = Language.ES))
    }

    @AfterTest
    fun realAudio() = restoreAudio()

    @Test
    fun theMenuButtonAndTheSettingAreTheSame() = runSkikoComposeUiTest(Size(360f, 640f)) {
        setContent { BattleshipApp(host, WebFeedback(settings)) }
        mainClock.advanceTimeBy(1_000)
        waitFor(MUTE)

        onNodeWithContentDescription(MUTE).performClick()
        waitFor(UNMUTE)
        assertFalse(Settings(saved).current.sound, "queda guardado")
        assertTrue(Settings(saved).current.vibration, "la vibración no cambia")

        onNodeWithText("Ajustes").performScrollTo().performClick()
        waitFor("Sonido")
        onNodeWithContentDescription("Sonido").assertIsOff().performClick().assertIsOn()
        onNodeWithText("Volver", substring = true).performClick()
        waitFor(MUTE)
        assertTrue(Settings(saved).current.sound)
    }

    @Test
    fun mutingABattleStopsTheSoundAndKeepsTheTurnAsItWas() = runSkikoComposeUiTest(Size(360f, 640f)) {
        val config = GameConfig(salvo = true, specialShots = true)
        matches.set(LocalMatch.startVsComputer(config, listOf("Ana", "Computadora"), Difficulty.EASY).placed(fleet(config)).getOrNull()!!)
        setContent { BattleshipApp(host, WebFeedback(settings)) }
        mainClock.advanceTimeBy(1_000)
        waitFor("Continuar")
        onNodeWithText("Continuar").performScrollTo().performClick()
        waitFor("Abandonar")
        val match = matches.match
        // Un sonido que todavía no cargó no suena.
        val sounds = ThemeId.entries.flatMap { id -> FeedbackEvent.entries.map(id.theme::sound) }.distinct().size
        until { soundsLoaded() == sounds }

        cell("A1").performClick()
        cell("B1").performClick()
        assertTrue(soundPlaying())
        val played = soundsPlayed()

        onNodeWithContentDescription(MUTE).performClick()
        waitForIdle()
        assertFalse(soundPlaying(), "se corta en el momento")
        waitFor("Disparar salva (2/5)")
        assertEquals(match, matches.match)

        // Sigue jugando en silencio: marca otra celda y elige el sonar y su centro.
        cell("C1").performClick()
        waitFor("Disparar salva (3/5)")
        onNodeWithText("Sonar ×1").performClick()
        cell("E5").performClick()
        waitFor("Sonar en E5")
        assertEquals(played, soundsPlayed(), "apagado no suena nada")

        onNodeWithContentDescription(UNMUTE).performClick()
        waitForIdle()
        waitFor("Sonar en E5")
        assertEquals(match, matches.match)
        assertEquals(played, soundsPlayed(), "los sonidos de antes no vuelven")

        cell("F6").performClick()
        assertEquals(played + 1, soundsPlayed(), "suena lo próximo que pasa")
    }

    @Test
    fun mutingAgainstAnotherDeviceSendsNothingAndDoesNotPause() = runSkikoComposeUiTest(Size(360f, 640f)) {
        val config = GameConfig(salvo = true, turnTimer = TurnTimer.SECONDS_60)
        val scope = CoroutineScope(Dispatchers.Default)
        val hostSide = PairedTransport()
        val guestSide = PairedTransport().also { it.other = hostSide; hostSide.other = it }
        val session = NearbySession(hostSide, scope, "Ana")
        val rival = NearbySession(guestSide, scope, "Beto")
        session.host(config)
        rival.browse()
        until { (rival.state.value.stage as? Stage.Browsing)?.games?.isNotEmpty() == true }
        rival.join((rival.state.value.stage as Stage.Browsing).games.single())
        until { session.state.value.stage is Stage.Verifying && rival.state.value.stage is Stage.Verifying }
        session.acceptConnection()
        rival.acceptConnection()
        until { session.state.value.stage is Stage.Placing && rival.state.value.stage == Stage.Rules }
        rival.startPlacing()
        rival.ready(fleet(config))
        setContent {
            Themed(WebFeedback(settings)) {
                val state by session.state.collectAsState()
                RemoteGame(session, state, remoteMode, {}, {}) {}
            }
        }

        fun tap(label: String) {
            val before = session.state.value
            val sent = hostSide.sent
            onNodeWithContentDescription(label).performClick()
            waitForIdle()
            assertEquals(sent, hostSide.sent, "no le manda nada al otro")
            assertEquals(before, session.state.value)
            assertEquals(Link.CONNECTED, session.state.value.link)
        }
        waitFor(MUTE)
        tap(MUTE)

        session.ready(fleet(config))
        until { (session.state.value.stage as? Stage.Battle)?.state?.currentPlayer != null && session.state.value.clock?.running == true }
        val mine = (session.state.value.stage as Stage.Battle).state.currentPlayer == Player.ONE
        // El aviso de quién empieza tapa la partida hasta que se acepta.
        waitFor("Aceptar")
        onNodeWithText("Aceptar").performClick()
        cell("A1").performClick()
        val marked = if (mine) "Disparar salva (1/5)" else "Marcaste 1 de 5"
        waitFor(marked)
        tap(UNMUTE)
        tap(MUTE)
        waitFor(marked)
        assertTrue(session.state.value.clock!!.running, "el reloj sigue corriendo")
        scope.cancel()
    }

    @Test
    fun theButtonFitsOnAPhone() = checkLayout(360f, 640f)

    @Test
    fun theButtonFitsOnAPhoneOnItsSide() = checkLayout(640f, 360f)

    @Test
    fun theButtonFitsOnAComputer() = checkLayout(1280f, 720f)

    private fun checkLayout(width: Float, height: Float) = runSkikoComposeUiTest(Size(width, height)) {
        val config = GameConfig(salvo = true, specialShots = true)
        val fleet = fleet(config)
        val game = GameState.start(config, fleet, fleet).getOrNull()!!
        var screen by mutableStateOf(0)
        val feedback = WebFeedback(settings)
        setContent {
            when (screen) {
                0 -> BattleshipApp(host, feedback)
                1 -> Themed(feedback) { PlacementScreen(LONG_NAME, FleetLayout.empty(config), {}, {}, {}) }
                else -> Themed(feedback) {
                    BattleScreen(
                        playerName = "Ana",
                        opponentName = LONG_NAME,
                        target = game.targetBoard(Player.ONE),
                        own = game.ownBoard(Player.ONE).getOrNull()!!,
                        ownFleet = fleet,
                        canFire = true,
                        salvo = true,
                        shotsAllowed = 5,
                        rivalAfloat = 5,
                        lastReport = null,
                        reportKey = 0,
                        keepsTurn = false,
                        onFire = {},
                        onPass = null,
                        onAbandon = {},
                        secondsLeft = 60,
                        ownClock = true,
                        specials = Special.entries,
                    )
                }
            }
        }
        mainClock.advanceTimeBy(1_000)
        for (theme in ThemeId.entries) for (language in Language.entries) {
            settings.update(settings.current.copy(theme = theme, language = language))
            for (shown in 0..2) {
                screen = shown
                val english = language == Language.EN
                // Del título y de la cuenta de barcos, la parte que no es el nombre: no se puede acortar.
                val texts = when (shown) {
                    0 -> if (english) listOf("Naval Battle", "Play against the computer") else listOf("Batalla Naval", "Jugar contra la computadora")
                    1 -> if (english) listOf(", place your fleet", "Drag each ship", "Leave") else listOf(", ubicá tu flota", "Arrastrá cada barco", "Abandonar")
                    else -> if (english) listOf("Ana’s turn", "ships afloat: 5", "60 s", "waters", "Leave")
                    else listOf("Turno de Ana", "a flote: 5", "60 s", "Aguas de", "Abandonar")
                }
                waitForIdle()
                val mute = getString(Res.string.sound_mute)
                (texts + mute).forEach { waitFor(it) }
                val where = "$theme, $language, pantalla $shown, ${width}x$height"
                val button = onNodeWithContentDescription(mute).fetchSemanticsNode()
                val area = button.boundsInRoot
                assertTrue(area.width >= 48f && area.height >= 48f, "$where: $area")
                assertEquals(area.size, Size(button.size.width.toFloat(), button.size.height.toFloat()), "$where: cortado")
                assertTrue(area.left >= 0 && area.top >= 0 && area.right <= width && area.bottom <= height, "$where: $area")
                val others = texts.flatMap { text ->
                    onAllNodesWithText(text, substring = true).fetchSemanticsNodes()
                } + onAllNodes(hasContentDescription(getString(Res.string.cell_water), substring = true) or hasContentDescription(getString(Res.string.cell_ship), substring = true))
                    .fetchSemanticsNodes()
                for (other in others) assertFalse(other.boundsInRoot.overlaps(area), "$where: tapa ${other.config} ${other.boundsInRoot} $area")
                if (shown > 0) for (node in others) {
                    val layouts = mutableListOf<TextLayoutResult>()
                    node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                    assertFalse(layouts.any { it.didOverflowHeight || it.isLineEllipsized(it.lineCount - 1) }, "$where: cortado ${layouts.firstOrNull()?.layoutInput?.text}")
                }
            }
        }
    }

    @Test
    fun theButtonsWorkWhileReconnectingOnAPhone() = checkReconnecting(360f, 640f)

    @Test
    fun theButtonsWorkWhileReconnectingOnAPhoneOnItsSide() = checkReconnecting(640f, 360f)

    @Test
    fun theButtonsWorkWhileReconnectingOnAComputer() = checkReconnecting(1280f, 720f)

    /** En pausa (turno propio) y marcando (turno del rival): «Silenciar» y «Abandonar» se ven y responden. */
    private fun checkReconnecting(width: Float, height: Float) = runSkikoComposeUiTest(Size(width, height)) {
        val config = GameConfig(salvo = true)
        val fleet = fleet(config)
        val (first, second) = config.boardSize.coordinates - fleet.ships.flatMap { it.cells }.toSet()
        // Con un tiro de cada uno ya pasó el aviso de quién empieza.
        val mine = listOf(Player.ONE to first, Player.TWO to first).fold(GameState.start(config, fleet, fleet).getOrNull()!!) { state, (player, cell) ->
            state.fire(player, listOf(cell)).getOrNull()!!.state
        }
        val his = mine.fire(Player.ONE, listOf(second)).getOrNull()!!.state
        val scope = CoroutineScope(Dispatchers.Default)
        val session = NearbySession(PairedTransport(), scope, "Ana")
        var modal by mutableStateOf(true)
        setContent {
            Themed(WebFeedback(settings)) {
                val stage = Stage.Battle(if (modal) mine else his)
                val state = NearbyState("Ana", Role.HOST, LONG_NAME, config, game = 1, stage = stage, link = Link.RECONNECTING)
                key(modal, settings.current.theme, settings.current.language) { RemoteGame(session, state, remoteMode, {}, {}) {} }
            }
        }
        for (theme in ThemeId.entries) for (language in Language.entries) for (pause in listOf(true, false)) {
            settings.update(settings.current.copy(theme = theme, language = language))
            modal = pause
            waitForIdle()
            val where = "$theme, $language, modal $pause, ${width}x$height"
            val card = getString(Res.string.online_reconnecting_rival, LONG_NAME)
            val mute = getString(Res.string.sound_mute)
            val abandon = getString(Res.string.abandon)
            listOf(card, mute, abandon).forEach { waitFor(it) }
            repeat(5) { settle() }
            // El texto y el margen de la tarjeta.
            val notice = onAllNodes(hasText(card)).fetchSemanticsNodes().single().boundsInRoot.run { Rect(left - 12, top - 6, right + 12, bottom + 6) }
            val layouts = mutableListOf<TextLayoutResult>()
            onAllNodes(hasText(card), useUnmergedTree = true).fetchSemanticsNodes().single()
                .config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
            assertFalse(layouts.single().run { didOverflowHeight || isLineEllipsized(lineCount - 1) }, "$where: aviso cortado ${notice} ${layouts.single().size}")
            for (button in listOf(onNodeWithContentDescription(mute), onNodeWithText(abandon))) {
                val area = button.fetchSemanticsNode().boundsInRoot
                assertFalse(area.overlaps(notice), "$where: el aviso ${notice} tapa $area")
                assertTrue(area.left >= 0 && area.top >= 0 && area.right <= width && area.bottom <= height, "$where: $area")
            }
            onNodeWithContentDescription(mute).performClick()
            waitFor(getString(Res.string.sound_unmute))
            onNodeWithContentDescription(getString(Res.string.sound_unmute)).performClick()
            waitFor(mute)
            onNodeWithText(abandon).performClick()
            waitFor(getString(Res.string.abandon_title))
            onNodeWithText(getString(Res.string.cancel)).performClick()
            settle()
            // El tablero rival solo responde si el aviso no es modal.
            val target = cell(second.label)
            assertFalse(!pause && target.fetchSemanticsNode().boundsInRoot.overlaps(notice), "$where: el aviso tapa el tablero")
            cell(config.boardSize.coordinates.last().label).performClick()
            settle()
            val marked = onAllNodes(hasText(getString(Res.string.queue_many, 1, 5)) or hasText(getString(Res.string.fire_salvo, 1, 5)))
            assertEquals(if (pause) 0 else 1, marked.fetchSemanticsNodes().size, "$where: marcas")
            if (!pause) assertFalse(marked.fetchSemanticsNodes().single().boundsInRoot.overlaps(notice), "$where: el aviso tapa el mensaje")
        }
        scope.cancel()
    }

    @Composable
    private fun Themed(feedback: WebFeedback, content: @Composable () -> Unit) {
        setPageLanguage(settings.current.language.tag)
        val theme = settings.current.theme.theme
        MaterialTheme(colorScheme = theme.colors, typography = theme.typography) {
            CompositionLocalProvider(
                LocalHost provides host,
                LocalBattleshipTheme provides theme,
                LocalFeedback provides feedback,
                content = content,
            )
        }
    }
}

private const val MUTE = "Silenciar los sonidos"
private const val UNMUTE = "Activar los sonidos"

/** Tan largo como deja escribirlo la pantalla de una partida. */
internal const val LONG_NAME = "Capitana Maximiliana"

private val remoteMode = RemoteMode(
    title = Res.string.app_name,
    reconnectWindowMs = 60_000,
    lostText = Res.string.app_name,
    reconnectTitle = { stringResource(Res.string.online_reconnecting_rival, it.rivalName!!) },
    reconnectLeft = { stringResource(Res.string.nearby_reconnecting_left, it) },
    failureText = { "" },
)

internal fun fleet(config: GameConfig): Fleet = FleetLayout.random(config).toFleet().getOrNull()!!

internal fun SkikoComposeUiTest.cell(label: String): SemanticsNodeInteraction =
    onAllNodes(hasContentDescription("$label, ", substring = true))[0]

/** Los textos llegan por la red: deja correr el navegador, que `waitUntil` no suelta. */
internal suspend fun SkikoComposeUiTest.waitFor(label: String) = try {
    until {
        settle()
        onAllNodes(hasText(label, substring = true) or hasContentDescription(label)).fetchSemanticsNodes().isNotEmpty()
    }
} catch (_: IllegalStateException) {
    val shown = onAllNodes(SemanticsMatcher("con texto") { SemanticsProperties.Text in it.config }).fetchSemanticsNodes()
    error("No apareció «$label» en: ${shown.map { it.config[SemanticsProperties.Text] }}")
}

internal fun SkikoComposeUiTest.settle() {
    mainClock.advanceTimeBy(100)
    waitForIdle()
}

internal suspend fun until(tries: Int = 200, condition: () -> Boolean) {
    repeat(tries) {
        if (condition()) return
        withContext(Dispatchers.Default) { delay(50) }
    }
    error("No pasó a tiempo")
}

internal class MemoryStorage : Storage {
    private val values = mutableMapOf<String, String>()
    override fun readAll() = values.toMap()
    override fun write(values: Map<String, String?>, sync: Boolean) =
        values.forEach { (key, value) -> if (value == null) this.values.remove(key) else this.values[key] = value }
}

/** Dos dispositivos conectados entre sí en memoria. */
internal class PairedTransport : Transport {
    lateinit var other: PairedTransport
    private var listener: ((TransportEvent) -> Unit)? = null
    private var advertised: EndpointInfo? = null
    private var accepted = false
    var sent = 0
        private set

    private fun emit(event: TransportEvent) = listener?.invoke(event) ?: Unit

    /** Se corta la conexión de los dos lados. */
    fun cut() {
        emit(TransportEvent.Disconnected(PEER))
        other.emit(TransportEvent.Disconnected(PEER))
    }

    override fun setListener(listener: ((TransportEvent) -> Unit)?) { this.listener = listener }
    override fun startAdvertising(info: EndpointInfo) { advertised = info }
    override fun stopAdvertising() = Unit
    override fun startDiscovery() = emit(TransportEvent.EndpointFound(PEER, other.advertised!!))
    override fun stopDiscovery() = Unit
    override fun requestConnection(endpointId: String, info: EndpointInfo) {
        emit(TransportEvent.ConnectionInitiated(PEER, other.advertised!!, "1234"))
        other.emit(TransportEvent.ConnectionInitiated(PEER, info, "1234"))
    }
    override fun acceptConnection(endpointId: String) {
        accepted = true
        if (!other.accepted) return
        emit(TransportEvent.Connected(PEER))
        other.emit(TransportEvent.Connected(PEER))
    }
    override fun rejectConnection(endpointId: String) = Unit
    override fun send(endpointId: String, text: String) {
        sent++
        other.emit(TransportEvent.Received(PEER, text))
    }
    override fun disconnect(endpointId: String) = Unit
    override fun stopAll() = Unit
}

private const val PEER = "peer"

/** Un audio que no suena y cuenta qué se le pidió. */
internal fun fakeAudio(): Unit = js(
    """{
        window.realAudioContext = window.AudioContext;
        window.soundsLoaded = 0;
        window.soundsPlayed = 0;
        window.soundPlaying = null;
        window.AudioContext = function () {
            this.state = "running";
            this.decodeAudioData = function () { window.soundsLoaded++; return Promise.resolve({}); };
            this.createBufferSource = function () {
                return {
                    connect: function () {},
                    start: function () { window.soundsPlayed++; window.soundPlaying = this; },
                    stop: function () { if (window.soundPlaying === this) window.soundPlaying = null; }
                };
            };
        };
    }"""
)

internal fun restoreAudio(): Unit = js("{ window.AudioContext = window.realAudioContext; }")

private fun soundsLoaded(): Int = js("window.soundsLoaded")

private fun soundsPlayed(): Int = js("window.soundsPlayed")

private fun soundPlaying(): Boolean = js("window.soundPlaying !== null")
