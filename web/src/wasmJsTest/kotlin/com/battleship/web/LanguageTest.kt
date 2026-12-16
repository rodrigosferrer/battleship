@file:OptIn(ExperimentalWasmJsInterop::class, ExperimentalTestApi::class)

package com.battleship.web

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.battleship.AndroidApp
import com.battleship.BattleshipApp
import com.battleship.GameMode
import com.battleship.Host
import com.battleship.Language
import com.battleship.Settings
import com.battleship.engine.GameConfig
import com.battleship.engine.Player
import com.battleship.engine.ai.Difficulty
import com.battleship.game.Campaign
import com.battleship.game.CampaignStore
import com.battleship.game.ComputerStatsStore
import com.battleship.game.LocalMatch
import com.battleship.game.LocalMatchStore
import com.battleship.game.MatchPhase
import com.battleship.game.RulesStore
import com.battleship.nearby.Link
import com.battleship.nearby.Stage
import com.battleship.online.Account
import com.battleship.online.JoinResult
import com.battleship.online.MatchReport
import com.battleship.online.OnlineAccount
import com.battleship.online.OnlineGames
import com.battleship.online.OnlineMatchStore
import com.battleship.online.OnlineSetup
import com.battleship.online.RoomService
import com.battleship.online.RoomTransport
import com.battleship.online.SignInResult
import com.battleship.online.TournamentMatchStore
import com.battleship.online.TournamentService
import com.battleship.online.onlineSession
import com.battleship.res.*
import com.battleship.setPageLanguage
import com.battleship.theme.ThemeId
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/** Los dos idiomas: que los textos estén completos y que ninguna pantalla mezcle ni recorte. */
class LanguageTest {
    private val saved = MemoryStorage()
    private val savedMatch = MemoryStorage()
    private val settings = Settings(saved)
    private val matches = LocalMatchStore(savedMatch)
    private val campaign = CampaignStore(MemoryStorage().apply { write(mapOf("won" to "2"), sync = true) })
    private val stats = ComputerStatsStore(MemoryStorage())
    private val scope = CoroutineScope(Dispatchers.Default)
    private val server = FakeServer(scope)
    private val account = FakeAccount()
    private var onlineSetup: OnlineSetup = OnlineSetup.NotConfigured
    private val host = host(AndroidApp.Download)
    private fun host(androidApp: AndroidApp?) = Host(
        settings = settings,
        matches = matches,
        stats = stats,
        campaign = campaign,
        online = OnlineMatchStore(MemoryStorage()),
        tournament = TournamentMatchStore(MemoryStorage()),
        rules = RulesStore(MemoryStorage()),
        modes = GameMode.entries.associateWith { it != GameMode.Nearby },
        androidApp = androidApp,
        onlineSetup = { onlineSetup },
        lifecycle = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
        },
    )

    /** Lo que encontró [checkScreen]: se informa todo junto al final. */
    private val failures = mutableListOf<String>()

    @BeforeTest
    fun start() = fakeAudio()

    @AfterTest
    fun end() {
        OnlineGames.close()
        scope.cancel()
        restoreAudio()
    }

    // ------------------------------------------------------------ Textos

    @Test
    fun bothLanguagesHaveTheSameTexts() = runTest {
        val english = texts(Language.EN)
        val spanish = texts(Language.ES)
        assertTrue(english.size > 400, "${english.size}")
        assertEquals(emptySet(), english.keys - spanish.keys, "faltan en español")
        assertEquals(emptySet(), spanish.keys - english.keys, "faltan en inglés")
        for ((key, text) in english) {
            assertEquals(text.size, spanish.getValue(key).size, key)
            val forms = text.map(::placeholders) + spanish.getValue(key).map(::placeholders)
            assertEquals(1, forms.toSet().size, "$key: $forms")
        }
    }

    @Test
    fun theTargetsToMarkAreSingularOrPlural() = runTest {
        setPageLanguage("en")
        assertEquals("Mark 1 target", getPluralString(Res.plurals.pick_targets, 1, 1))
        assertEquals("Mark up to 3 targets", getPluralString(Res.plurals.pick_targets, 3, 3))
        assertEquals("You can mark 1 target: it is fired on your turn", getPluralString(Res.plurals.queue_pick_many, 1, 1))
        assertEquals("You can mark up to 3 targets: they are fired on your turn", getPluralString(Res.plurals.queue_pick_many, 3, 3))
        setPageLanguage("es")
        assertEquals("Marcá 1 objetivo", getPluralString(Res.plurals.pick_targets, 1, 1))
        assertEquals("Marcá hasta 3 objetivos", getPluralString(Res.plurals.pick_targets, 3, 3))
        assertEquals("Podés marcar 1 objetivo: se dispara en tu turno", getPluralString(Res.plurals.queue_pick_many, 1, 1))
        assertEquals("Podés marcar hasta 3 objetivos: se disparan en tu turno", getPluralString(Res.plurals.queue_pick_many, 3, 3))
    }

    @Test
    fun invitationsNameTheGameAndTheButtonsAsTheMenuDoes() = runTest {
        for (language in Language.entries) {
            setPageLanguage(language.tag)
            val room = getString(Res.string.online_share_text, "ABCDEF")
            for (label in listOf(Res.string.app_name, Res.string.play_online, Res.string.online_join)) assertTrue(getString(label) in room, room)
            val tournament = getString(Res.string.tournament_share_text, "Copa", "ABCDEF")
            for (label in listOf(Res.string.app_name, Res.string.tournaments, Res.string.tournaments_join)) assertTrue(getString(label) in tournament, tournament)
        }
    }

    // ------------------------------------------------------------ Elegir el idioma

    @Test
    fun itStartsInEnglishAndTheMenuAndSettingsChangeItAtOnce() = runSkikoComposeUiTest(Size(360f, 640f)) {
        // Como en una pestaña recién abierta de un navegador en español, con los ajustes de antes de poder elegir.
        setPageLanguage("es")
        saved.write(mapOf("sound" to "false", "player_name" to "Ana"), sync = true)
        val settings = Settings(saved)
        assertEquals(listOf(false, "Ana", Language.EN), listOf(settings.current.sound, settings.current.playerName, settings.current.language))
        open()
        waitFor("Naval Battle")
        assertEquals("en", pageLanguage())
        onNodeWithContentDescription("English").assertIsSelected()

        onNodeWithContentDescription("Español").performClick()
        waitFor("Batalla Naval")
        waitFor("Jugar contra la computadora")
        assertEquals("es", pageLanguage())
        assertEquals(Language.ES, Settings(saved).current.language, "queda guardado")

        tap(Res.string.settings)
        waitFor("Idioma")
        option("Español").assertIsSelected()
        option("English").performScrollTo().performClick()
        waitFor("Language")
        assertEquals(Language.EN, Settings(saved).current.language)
        tap(Res.string.back)
        waitFor("Naval Battle")
        onNodeWithContentDescription("English").assertIsSelected()
        onNodeWithContentDescription("Español").assertIsNotSelected()
    }

    @Test
    fun aComputerGameSavedInOneLanguageContinuesInTheOther() = runSkikoComposeUiTest(Size(360f, 640f)) {
        val config = GameConfig.CLASSIC
        for ((language, name, level) in listOf(
            Triple(Language.EN, "Computadora (Fácil)", "Computer (Easy)"),
            Triple(Language.ES, "Computer (Easy)", "Computadora (Fácil)"),
        )) for (campaignGame in listOf(false, true)) {
            settings.update(settings.current.copy(language = language))
            val match = if (campaignGame) Campaign.start(0, "Jugador", name)
            else LocalMatch.startVsComputer(config, listOf("Jugador", name), Difficulty.EASY)
            matches.set(match.placed(fleet(match.config)).getOrNull()!!)
            // Lo que queda guardado es el texto de antes; se vuelve a leer como al abrir la app.
            matches.reload()
            assertEquals(name, matches.match!!.name(Player.TWO))
            if (language == Language.EN && !campaignGame) open()
            waitFor(if (language == Language.EN) "Player against $level" else "Jugador contra $level")
            tap(Res.string.continue_game)
            waitFor(level)
            checkScreen("partida $language", Language.entries.first { it != language })
            tap(Res.string.abandon)
            tapDialog(Res.string.abandon)
            waitFor(getString(Res.string.play_computer))
        }
        assertEquals("", failures.joinToString("\n\n"))
    }

    // ------------------------------------------------------------ Todas las pantallas

    @Test
    fun screensOnAPhone() = walk(360f, 640f)

    @Test
    fun screensOnAPhoneOnItsSide() = walk(640f, 360f)

    @Test
    fun screensOnAComputer() = walk(1280f, 720f, density = .5f) // menos píxeles: el navegador de las pruebas dibuja sin placa de video

    @Test
    fun iPhoneNoticeOnAPhone() = walk(360f, 640f, host = host(AndroidApp.UseBrowser)) { iPhoneNotice(it) }

    @Test
    fun iPhoneNoticeOnAPhoneOnItsSide() = walk(640f, 360f, host = host(AndroidApp.UseBrowser)) { iPhoneNotice(it) }

    @Test
    fun iPhoneNoticeOnAComputer() = walk(1280f, 720f, density = .5f, host = host(AndroidApp.UseBrowser)) { iPhoneNotice(it) }

    private suspend fun SkikoComposeUiTest.iPhoneNotice(check: suspend (String) -> Unit) {
        tap(Res.string.android_app)
        waitFor(getString(Res.string.android_app_use_browser))
        assertEquals(0, onAllNodes(hasText(getString(Res.string.android_app_download))).fetchSemanticsNodes().size)
        check("la app de Android en un iPhone")
    }

    /** Recorre la app una vez y mira cada pantalla en los tres temas y en los dos idiomas. */
    private fun walk(
        width: Float,
        height: Float,
        density: Float = 1f,
        host: Host = this.host,
        screens: suspend SkikoComposeUiTest.(check: suspend (String) -> Unit) -> Unit = { check ->
            menuAndTexts(check)
            localGame(check)
            computer(check)
            onlineGame(check)
            tournament(check)
        },
    ) = runSkikoComposeUiTest(Size(width * density, height * density), Density(density)) {
        settings.update(settings.current.copy(playerName = "Ana"))
        open(host)
        suspend fun check(screen: String) {
            val before = settings.current
            for (theme in ThemeId.entries) for (language in Language.entries) {
                settings.update(before.copy(theme = theme, language = language))
                checkScreen("$screen, $theme, $language, ${width}x$height", Language.entries.first { it != language })
            }
            settings.update(before)
            settle()
        }
        screens(::check)
        assertEquals("", failures.joinToString("\n\n"))
    }

    private suspend fun SkikoComposeUiTest.menuAndTexts(check: suspend (String) -> Unit) {
        val config = GameConfig(salvo = true)
        val match = LocalMatch.startVsComputer(config, listOf("Ana", "?"), Difficulty.EXTREME).placed(fleet(config)).getOrNull()!!
        stats.recordMatch(match.won())
        matches.set(match)
        waitFor(getString(Res.string.continue_game))
        check("menú")
        tap(Res.string.discard_game)
        waitFor(getString(Res.string.discard_game_title))
        check("descartar")
        tapDialog(Res.string.discard_game)
        tap(Res.string.settings)
        check("ajustes")
        tap(Res.string.gallery)
        check("galería")
        tap(Res.string.back)
        tap(Res.string.back)
        tap(Res.string.how_to_play)
        check("reglas")
        tap(Res.string.back)
        tap(Res.string.android_app)
        waitFor(getString(Res.string.android_app_download))
        check("la app de Android")
        tap(Res.string.back)
        tap(Res.string.stats)
        check("estadísticas")
        tap(Res.string.stats_clear)
        check("borrar estadísticas")
        tap(Res.string.cancel)
        tap(Res.string.back)
    }

    private suspend fun SkikoComposeUiTest.localGame(check: suspend (String) -> Unit) {
        tap(Res.string.play_local)
        waitFor(getString(Res.string.start_game))
        check("partida nueva")
        tap(Res.string.start_game)
        waitFor(getString(Res.string.handoff_hidden))
        check("pasar el dispositivo")
        val config = GameConfig(salvo = true, specialShots = true)
        var match = LocalMatch.start(config, listOf("Ana", "Beto"))
        matches.set(match)
        onNodeWithText(getString(Res.string.handoff_hidden)).performClick()
        waitFor(getString(Res.string.place_hint))
        check("colocación")
        tap(Res.string.place_random)
        waitFor(getString(Res.string.place_dock_empty))
        check("flota colocada")
        match = match.reveal().placed(fleet(config)).getOrNull()!!.reveal().placed(fleet(config)).getOrNull()!!.reveal()
        matches.set(match)
        waitFor(getString(Res.string.turn_of, "Ana"))
        check("batalla")
        for (special in listOf(Res.string.special_sonar, Res.string.special_bomb)) {
            val label = getString(special, 1)
            onAllNodes(hasText(label) and hasClickAction())[0].performClick()
            settle()
            check("elegir $label")
            cell("E5").performClick()
            check("$label en E5")
            onAllNodes(hasText(label) and hasClickAction())[0].performClick()
        }
        tap(Res.string.abandon)
        check("abandonar")
        tap(Res.string.cancel)
        cell("A1").performClick()
        check("una marca")
        onAllNodes(hasText(getString(Res.string.fire_salvo, 1, 5)) and hasClickAction())[0].performClick()
        repeat(30) { settle() }
        check("resultado")
        matches.set(match.won())
        waitFor(getString(Res.string.winner, "Ana"))
        repeat(20) { settle() }
        check("final")
        tap(Res.string.menu)
    }

    private suspend fun SkikoComposeUiTest.computer(check: suspend (String) -> Unit) {
        tap(Res.string.play_computer)
        for (level in listOf(Res.string.level_easy, Res.string.level_normal, Res.string.level_hard, Res.string.level_extreme)) {
            tap(level)
            check("nivel ${getString(level)}")
        }
        tap(Res.string.back)
        tap(Res.string.campaign)
        waitFor(getString(Res.string.campaign_hint))
        check("campaña")
        tap(Res.string.campaign_reset)
        check("reiniciar campaña")
        tap(Res.string.cancel)
        tap(Res.string.campaign_play)
        waitFor(getString(Res.string.place_hint))
        check("colocación de la campaña")
        val match = matches.match!!
        matches.set(match.placed(fleet(match.config)).getOrNull()!!.won())
        waitFor(getString(Res.string.campaign_back))
        repeat(20) { settle() }
        check("final de la campaña")
        tap(Res.string.campaign_back)
        tap(Res.string.back)
    }

    /** Una partida en línea entera contra alguien que juega en el otro idioma, sin nombre propio. */
    private suspend fun SkikoComposeUiTest.onlineGame(check: suspend (String) -> Unit) {
        tap(Res.string.play_online)
        waitFor(getString(Res.string.online_not_configured_title))
        check("en línea sin configurar")
        tap(Res.string.back_to_menu)
        onlineSetup = OnlineSetup.Ready(server.backend("ana"), account, null)
        tap(Res.string.play_online)
        waitFor(getString(Res.string.online_sign_in))
        check("iniciar sesión")
        tap(Res.string.online_sign_in)
        waitFor(getString(Res.string.online_sign_out))
        check("en línea")
        tap(Res.string.online_join)
        tap(Res.string.online_join_button)
        waitFor(getString(Res.string.online_join_invalid))
        check("código")
        tap(Res.string.back)
        tap(Res.string.online_create)
        check("crear sala")
        tap(Res.string.online_create_button)
        waitFor(getString(Res.string.online_room_waiting))
        check("sala")

        val game = OnlineGames.game!!
        val beto = server.backend("beto")
        val room = (RoomService(beto).join(game.room.code, null) as JoinResult.Joined).room
        val rivalScope = CoroutineScope(Dispatchers.Default)
        val (rival, _) = onlineSession(RoomTransport(beto, room), room, rivalScope, "Jugador")
        val rivalName = getString(Res.string.player_default)
        until { settle(); game.session.state.value.stage is Stage.Placing && rival.state.value.stage == Stage.Rules }
        check("colocación en línea")
        val config = game.session.state.value.config!!
        game.session.ready(fleet(config))
        waitFor(getString(Res.string.nearby_waiting_rival, rivalName))
        check("espera del rival")
        val fleet = fleet(config)
        rival.startPlacing()
        rival.ready(fleet)
        waitFor(getString(Res.string.nearby_draw_title))
        check("sorteo")
        tap(Res.string.accept)

        // Ana hunde todo mientras Beto barre el tablero, hasta que le toca a [stop] después de [turns] tiros.
        val targets = ArrayDeque(fleet.ships.flatMap { it.cells })
        val sweep = ArrayDeque(config.boardSize.coordinates)
        suspend fun play(stop: Player?, turns: Int = 0) = until(2_000) {
            val ana = game.session.state.value.stage as? Stage.Battle
            val his = rival.state.value.stage as? Stage.Battle
            val turn = ana?.state?.currentPlayer
            mainClock.advanceTimeByFrame()
            when {
                turn == null || ana.pending != null || his?.pending != null || his?.state?.currentPlayer != turn ->
                    stop == null && game.session.state.value.stage is Stage.Over && rival.state.value.stage is Stage.Over
                turn == stop && sweep.size <= 100 - turns -> true
                else -> {
                    if (turn == Player.ONE) game.session.fire(listOf(targets.removeFirst())) else rival.fire(listOf(sweep.removeFirst()))
                    false
                }
            }
        }
        // Las dos esperas: la que frena la partida y la que deja marcar.
        for (turn in Player.entries) {
            play(stop = turn, turns = 2)
            check("batalla en línea, turno de $turn")
            beto.database.goOffline()
            waitFor(getString(Res.string.online_reconnecting_rival, rivalName))
            check("reconexión, turno de $turn")
            beto.database.goOnline()
            until { settle(); listOf(game.session, rival).all { it.state.value.link == Link.CONNECTED } }
        }
        play(stop = null)
        waitFor(getString(Res.string.rematch))
        check("final en línea")
        rival.requestRematch()
        waitFor(getString(Res.string.nearby_rematch_asked, rivalName))
        check("revancha pedida")
        rival.leave()
        waitFor(getString(Res.string.nearby_rival_left_over, rivalName))
        check("el rival salió")
        tap(Res.string.menu)
        rivalScope.cancel()
    }

    private suspend fun SkikoComposeUiTest.tournament(check: suspend (String) -> Unit) {
        tap(Res.string.tournaments)
        waitFor(getString(Res.string.tournaments_create))
        repeat(5) { settle() }
        check("torneos")
        tap(Res.string.tournaments_join)
        tap(Res.string.tournament_join_button)
        check("anotarse")
        tap(Res.string.back)
        tap(Res.string.tournaments_create)
        tap(Res.string.tournament_create_button)
        waitFor(getString(Res.string.tournament_name_missing))
        check("crear torneo")
        onAllNodes(hasSetTextAction())[0].performTextReplacement("T-1")
        tap(Res.string.tournament_create_button)
        waitFor(getString(Res.string.tournament_need_players))
        check("torneo nuevo")
        val ana = TournamentService(server.backend("ana"))
        val code = ana.mine().first { it.name == "T-1" }.code
        val beto = TournamentService(server.backend("beto"))
        val caro = TournamentService(server.backend("caro"))
        beto.join(code, "Jugador")
        caro.join(code, "Player")
        waitFor(getString(Res.string.tournament_enrolled, 3, 8))
        check("inscripción")
        tap(Res.string.tournament_kick)
        check("sacar")
        tap(Res.string.cancel)
        tap(Res.string.tournament_cancel)
        check("cancelar torneo")
        tap(Res.string.cancel)
        tap(Res.string.tournament_start)
        check("empezar torneo")
        tapDialog(Res.string.tournament_start)
        waitFor(getString(Res.string.tournament_standings))
        check("torneo en curso")
        tap(Res.string.tournament_play)
        waitFor(getString(Res.string.tournament_play_title))
        check("espera del torneo")
        tap(Res.string.cancel)
        waitFor(getString(Res.string.tournament_standings))
        val report = MatchReport("ana", 30, 17)
        ana.report(code, "beto", report)
        beto.report(code, "ana", report)
        ana.report(code, "caro", MatchReport("caro", 30, 10))
        waitFor(getString(Res.string.tournament_match_won))
        check("torneo con resultados")
        tap(Res.string.tournament_close)
        check("cerrar torneo")
        tapDialog(Res.string.tournament_close)
        waitFor(getString(Res.string.tournament_standings_final))
        check("torneo cerrado")
        tap(Res.string.back)
        waitFor("T-1")
        check("mis torneos")
        tap(Res.string.back)
    }

    // ------------------------------------------------------------ Ayudas

    private suspend fun SkikoComposeUiTest.open(host: Host = this@LanguageTest.host) {
        setContent { BattleshipApp(host, WebFeedback(settings)) }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    private suspend fun SkikoComposeUiTest.tap(label: StringResource) {
        val text = getString(label)
        waitFor(text)
        val node = onAllNodes((hasText(text) or hasContentDescription(text)) and hasClickAction())[0]
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    /** El botón que confirma un diálogo, que dice lo mismo que el que lo abrió. */
    private suspend fun SkikoComposeUiTest.tapDialog(label: StringResource) {
        settle()
        val same = onAllNodes(hasText(getString(label)) and hasClickAction())
        same[same.fetchSemanticsNodes().lastIndex].performClick()
        settle()
    }

    private fun SkikoComposeUiTest.option(label: String): SemanticsNodeInteraction =
        onAllNodes(hasText(label) and hasClickAction())[0]

    /** Nada en el idioma [other] y nada recortado. */
    private suspend fun SkikoComposeUiTest.checkScreen(where: String, other: Language) {
        // Los textos se leen de archivos: se espera a que estén todos.
        repeat(3) {
            mainClock.advanceTimeByFrame()
            waitForIdle()
            withContext(Dispatchers.Default) { delay(20) }
        }
        val foreign = onlyIn(other)
        val problems = mutableListOf<String>()
        for (node in onAllNodes(SemanticsMatcher("todos") { true }, useUnmergedTree = true).fetchSemanticsNodes()) {
            val said = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                listOfNotNull(node.config.getOrNull(SemanticsProperties.StateDescription), node.config.getOrNull(SemanticsProperties.PaneTitle))
            for (text in said) foreign.firstOrNull { text.hasWords(it) }?.let { problems += "«$text» está en $other («$it»)" }
            problems += cut(node)
        }
        if (problems.isNotEmpty()) failures += "$where:\n" + problems.distinct().joinToString("\n")
    }

    private fun cut(node: SemanticsNode): List<String> {
        // Un campo de texto de un renglón se desliza: lo que no entra no está cortado.
        if (SemanticsProperties.EditableText in node.config) return emptyList()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        val name = layouts.firstOrNull()?.layoutInput?.text?.text ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
        val problems = mutableListOf<String>()
        for (layout in layouts) {
            val text = layout.layoutInput.text.text
            // Se mide cada renglón: `didOverflowWidth` da true también cuando entra justo.
            val wide = (0 until layout.lineCount).any { layout.getLineRight(it) - layout.getLineLeft(it) > layout.size.width + 1 }
            if (layout.didOverflowHeight || wide || (0 until layout.lineCount).any(layout::isLineEllipsized)) problems += "«$text» no entra"
            for (line in 0 until layout.lineCount - 1) {
                val end = layout.getLineEnd(line)
                if (end in 1 until text.length && text[end - 1].isLetter() && text[end].isLetter()) problems += "«$text» parte una palabra"
            }
        }
        if (name == null && SemanticsActions.OnClick !in node.config) return problems
        val area = node.boundsInRoot
        val parents = generateSequence(node.parent) { it.parent }.toList()
        val scrollsDown = parents.any { SemanticsProperties.VerticalScrollAxisRange in it.config }
        val scrollsAside = parents.any { SemanticsProperties.HorizontalScrollAxisRange in it.config }
        // Lo que se puede deslizar hasta verlo no está cortado.
        if (!scrollsDown && area.height < node.size.height - 1) problems += "«$name» cortado a lo alto: $area de ${node.size}"
        if (!scrollsAside && !(scrollsDown && area == Rect.Zero) && area.width < node.size.width - 1) problems += "«$name» cortado a lo ancho: $area de ${node.size}"
        return problems
    }

    private companion object {
        val loaded = mutableMapOf<Language, Map<String, List<String>>>()

        /** Los textos de [language] como quedaron en la app: varios por clave si es un plural o una lista. */
        suspend fun texts(language: Language): Map<String, List<String>> = loaded.getOrPut(language) {
            val folder = if (language == Language.EN) "values" else "values-es"
            listOf("strings", "minimal_strings", "paper_strings").flatMap { file ->
                Res.readBytes("$folder/$file.commonMain.cvr").decodeToString().lines().filter { '|' in it }
            }.associate { line ->
                val (type, key, value) = line.split('|', limit = 3)
                val parts = value.split(',').map { Base64.decode(it.substringAfter(':')).decodeToString() }
                "$type $key" to parts
            }
        }

        val placeholder = Regex("""%\d+\$[ds]""")

        fun placeholders(text: String): List<String> = placeholder.findAll(text).map { it.value }.toSet().sorted()

        val distinctive = mutableMapOf<Language, List<String>>()

        /** Los trozos de texto que solo aparecen en [language]. */
        suspend fun onlyIn(language: Language): List<String> = distinctive.getOrPut(language) {
            val others = texts(Language.entries.first { it != language }).values.flatten()
            texts(language).values.flatten().flatMap { it.split(placeholder) }.map { it.trim() }
                .filter { text -> text.count { it.isLetter() } >= 3 && others.none { it.contains(text, ignoreCase = true) } }
                .distinct()
        }

        fun String.hasWords(words: String): Boolean {
            val at = indexOf(words)
            if (at < 0) return false
            val end = at + words.length
            return getOrNull(at - 1)?.isLetter() != true && getOrNull(end)?.isLetter() != true
        }
    }
}

/** La misma partida, ganada por el primero: hunde todo mientras el otro barre el tablero. */
private fun LocalMatch.won(): LocalMatch {
    var state = (phase as MatchPhase.Battle).state
    while (true) {
        val shooter = state.currentPlayer ?: break
        val shot = state.shotsReceived(shooter.opponent).map { it.target }.toSet()
        val targets = if (shooter == Player.ONE) state.fleet(Player.TWO)!!.ships.flatMap { it.cells } else config.boardSize.coordinates
        state = state.fire(shooter, (targets - shot).take(state.shotsAllowed)).getOrNull()!!.state
    }
    return copy(phase = MatchPhase.Finished(state), curtain = false)
}

private class FakeAccount : OnlineAccount {
    override val account = MutableStateFlow<Account?>(null)
    override suspend fun signIn(): SignInResult =
        SignInResult.SignedIn(Account("ana", "Ana", null).also { account.value = it })
    override suspend fun signOut() { account.value = null }
}

private fun pageLanguage(): String = js("document.documentElement.lang")
