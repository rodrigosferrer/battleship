package com.battleship

import com.battleship.engine.BoardSize
import com.battleship.engine.Coordinate
import com.battleship.engine.EngineJson
import com.battleship.engine.EngineResult
import com.battleship.engine.Fleet
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.GameState
import com.battleship.engine.Orientation
import com.battleship.engine.Player
import com.battleship.engine.Salvo
import com.battleship.engine.SalvoReport
import com.battleship.engine.ScanRecord
import com.battleship.engine.ShipPlacement
import com.battleship.engine.ShipType
import com.battleship.engine.ShotRecord
import com.battleship.engine.ShotResult
import com.battleship.engine.Special
import com.battleship.engine.SpecialShot
import com.battleship.engine.TurnTimer
import com.battleship.engine.ai.Difficulty
import com.battleship.game.ComputerOpponent
import com.battleship.game.ComputerStats
import com.battleship.game.ComputerStatsCodec
import com.battleship.game.LevelStats
import com.battleship.game.LocalMatch
import com.battleship.game.LocalMatchCodec
import com.battleship.game.MatchPhase
import com.battleship.game.MemoryStorage
import com.battleship.game.RulesStore
import com.battleship.nearby.Decoded
import com.battleship.nearby.Envelope
import com.battleship.nearby.Outgoing
import com.battleship.nearby.PROTOCOL_VERSION
import com.battleship.nearby.Role
import com.battleship.nearby.SavedStage
import com.battleship.nearby.SessionSnapshot
import com.battleship.nearby.SnapshotCodec
import com.battleship.nearby.Wire
import com.battleship.nearby.WireCodec
import com.battleship.online.OnlineMatchCodec
import com.battleship.online.QueuedReport
import com.battleship.online.SavedOnlineMatch
import com.battleship.online.TournamentLink
import com.battleship.online.TournamentMatchStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.ExperimentalSerializationApi

/**
 * Ejemplos fijos del texto que viaja entre dispositivos y del que queda guardado. [GoldenFormats]
 * salió de la app de Android anterior a la web: las dos plataformas tienen que escribir exactamente
 * ese texto y leerlo, así cada una lee lo de la otra y lo que guardó la versión anterior.
 */
@OptIn(ExperimentalSerializationApi::class)
class GoldenFormatsTest {

    private val allOn = GameConfig(
        repeatTurnOnHit = true,
        shipsCanTouch = true,
        salvo = true,
        hideUnfoundShips = true,
        boardSize = BoardSize.SMALL,
        specialShots = true,
        turnTimer = TurnTimer.SECONDS_30,
    )

    private val configs = listOf(
        GameConfig(),
        GameConfig(repeatTurnOnHit = true),
        GameConfig(shipsCanTouch = true),
        GameConfig(salvo = true),
        GameConfig(hideUnfoundShips = true),
        GameConfig(boardSize = BoardSize.SMALL),
        GameConfig(boardSize = BoardSize.LARGE),
        GameConfig(specialShots = true),
        GameConfig(turnTimer = TurnTimer.SECONDS_30),
        GameConfig(turnTimer = TurnTimer.SECONDS_60),
        allOn,
    )

    private fun ships(config: GameConfig) = config.boardSize.fleet.mapIndexed { i, type ->
        ShipPlacement(type, Coordinate(i * 2, 0), Orientation.HORIZONTAL)
    }

    private fun fleet(config: GameConfig) = (Fleet.create(config, ships(config)) as EngineResult.Ok).value

    private val destroyer = ShipPlacement(ShipType.DESTROYER, Coordinate(6, 0), Orientation.VERTICAL)
    private val bomb = SpecialShot(Special.BOMB, Coordinate(0, 7))
    private val sonar = SpecialShot(Special.SONAR, Coordinate(3, 3))

    /** Un informe con los tres resultados. */
    private val report = SalvoReport(
        Player.ONE,
        listOf(
            ShotRecord(Coordinate(0, 0), ShotResult.Miss),
            ShotRecord(Coordinate(6, 0), ShotResult.Hit),
            ShotRecord(Coordinate(7, 0), ShotResult.Sunk(destroyer)),
        ),
    )
    private val scan = SalvoReport(
        Player.TWO,
        emptyList(),
        sonar,
        listOf(ScanRecord(Coordinate(2, 2), true), ScanRecord(Coordinate(2, 3), false)),
    )

    private val bodies: List<Wire> = listOf(
        Wire.Hello("Ana \"Ñandú\" 🚢", "token-1", 7),
        Wire.Heartbeat,
        Wire.Ready(1),
        Wire.Start(1, Player.TWO),
        Wire.Shot(1, 4, Coordinate(2, 9)),
        Wire.Salvo(1, 4, listOf(Coordinate(0, 0), Coordinate(7, 7))),
        Wire.Salvo(1, 5, bomb.cells(BoardSize.SMALL), bomb),
        Wire.Salvo(1, 6, emptyList(), sonar),
        Wire.Result(1, 4, report),
        Wire.Result(1, 6, scan),
        Wire.GameOver(1, ships(GameConfig())),
        Wire.Rematch(2),
        Wire.Abandon(2),
    ) + configs.map { Wire.Config(it) }

    private val messages = bodies.mapIndexed { i, body ->
        Envelope(PROTOCOL_VERSION, if (body is Wire.Hello || body == Wire.Heartbeat) 0 else i.toLong(), i + 5_000_000_000, body)
    }

    private fun battle(config: GameConfig): GameState {
        val start = (GameState.start(config, fleet(config), fleet(config), Player.ONE) as EngineResult.Ok).value
        return (start.fire(Player.ONE, Coordinate(7, 7).let { last ->
            List(start.shotsAllowed) { Coordinate(last.row, last.column - it) }
        }) as EngineResult.Ok).value.state
    }

    private fun snapshot(config: GameConfig?, stage: SavedStage, role: Role = Role.HOST, fleet: Boolean = true) = SessionSnapshot(
        role = role,
        myName = "Ana",
        rivalName = "Beto",
        config = config,
        game = 2,
        rivalReady = true,
        token = "token-1",
        fleet = config?.takeIf { fleet }?.let(::ships),
        rivalFleet = config?.takeIf { stage is SavedStage.Over }?.let(::ships),
        sentSeq = 9,
        received = 8,
        outbox = listOf(Outgoing(9, Wire.Ready(2))),
        stage = stage,
    )

    private val snapshots: List<SessionSnapshot> by lazy {
        val state = EngineJson.encodeState(battle(allOn))
        listOf(
            snapshot(null, SavedStage.AwaitingRules, Role.GUEST),
            snapshot(allOn, SavedStage.Rules, Role.GUEST, fleet = false),
            snapshot(allOn, SavedStage.Placing((FleetLayout.empty(allOn).place(ships(allOn)[0]) as EngineResult.Ok).value), fleet = false),
            snapshot(allOn, SavedStage.Ready),
            snapshot(allOn, SavedStage.Battle(state, Salvo(Player.ONE, listOf(Coordinate(1, 1)), bomb), report, scan, 12_345)),
            snapshot(GameConfig(), SavedStage.Battle(EngineJson.encodeState(battle(GameConfig())))),
            snapshot(allOn, SavedStage.Over(state, report, scan, rematchRequested = true, rivalWantsRematch = true)),
        )
    }

    private val online by lazy {
        SavedOnlineMatch("ABCDEF", Role.HOST, "uid-host", "uid-guest", allOn, snapshots[4], 1_790_000_000_000)
    }

    private val localMatches by lazy {
        val placing = FleetLayout.empty(GameConfig()).place(ships(GameConfig())[0]) as EngineResult.Ok
        val small = GameConfig(boardSize = BoardSize.SMALL)
        listOf(
            LocalMatch(GameConfig(), listOf("Ana", "Beto"), Player.TWO, MatchPhase.Placing(Player.TWO, placing.value, fleet(GameConfig())), true, id = "id-1"),
            LocalMatch(allOn, listOf("Ana", "Beto"), Player.ONE, MatchPhase.Battle(battle(allOn), Player.TWO, null), true, id = "id-2"),
            LocalMatch(
                small, listOf("Ana", "Computadora"), Player.ONE, MatchPhase.Battle(battle(small), Player.ONE, null), false,
                ComputerOpponent(Difficulty.EASY, -9_007_199_254_740_993), "id-3", campaignBattle = 0,
            ),
        )
    }

    private val stats = ComputerStats(
        mapOf(Difficulty.EASY to LevelStats(3, 1, 120, 51, 28, 2, 3), Difficulty.EXTREME to LevelStats(losses = 1)),
        setOf("id-1", "id-2"),
    )

    private val played = TournamentLink("TORNEO", "ABCDEF", "uid-1", "uid-2", "Beto", battle = true, shots = 12, hits = 5, reported = true)
    private val queued = QueuedReport("TORNEO", "ABCDEF", "uid-1", "uid-2", "uid-1", 40, 17)

    private fun lines(values: Map<String, String>) = values.entries.joinToString("\n") { "${it.key}=${it.value}" }

    private fun values(lines: String) = lines.trim().lines().associate { it.substringBefore('=') to it.substringAfter('=') }

    @Test
    fun everyMessageIsWrittenAndReadTheSame() {
        assertEquals(GoldenFormats.MESSAGES.trim(), messages.joinToString("\n", transform = WireCodec::encode))
        assertEquals(messages.map { Decoded.Ok(it) }, GoldenFormats.MESSAGES.trim().lines().map { WireCodec.decode(it) })
    }

    @Test
    fun theExamplesCoverEveryMessageAndEveryRule() {
        for (type in Wire.serializer().descriptor.getElementDescriptor(1).let { d -> List(d.elementsCount, d::getElementName) }) {
            assertTrue("\"type\":\"$type\"" in GoldenFormats.MESSAGES, type)
        }
        for (rule in GameConfig.serializer().descriptor.let { d -> List(d.elementsCount, d::getElementName) }) {
            assertTrue(GoldenFormats.CONFIGS.lines().any { it.startsWith("{\"$rule\":") && "," !in it }, rule)
        }
    }

    @Test
    fun everyRuleIsWrittenAndReadTheSame() {
        assertEquals(GoldenFormats.CONFIGS.trim(), configs.joinToString("\n", transform = RulesStore::encode))
        assertEquals(configs, GoldenFormats.CONFIGS.trim().lines().map { RulesStore.decode(it) })
    }

    @Test
    fun anotherProtocolVersionIsNotAMalformedMessage() {
        for (text in GoldenFormats.MESSAGES.trim().lines()) {
            assertEquals(Decoded.VersionMismatch(3), WireCodec.decode(text.replace("\"v\":$PROTOCOL_VERSION", "\"v\":3")))
        }
        assertEquals(Decoded.VersionMismatch(99), WireCodec.decode("""{"v":99,"body":{"type":"de_otra_version"}}"""))
        assertEquals(Decoded.Malformed, WireCodec.decode("""{"v":$PROTOCOL_VERSION,"body":{"type":"de_otra_version"}}"""))
        assertEquals(Decoded.Malformed, WireCodec.decode("roto"))
    }

    @Test
    fun savedSessionsAreWrittenAndReadTheSame() {
        assertEquals(GoldenFormats.SNAPSHOTS.trim(), snapshots.joinToString("\n", transform = SnapshotCodec::encode))
        assertEquals(snapshots, GoldenFormats.SNAPSHOTS.trim().lines().map { SnapshotCodec.decode(it) })
    }

    @Test
    fun savedOnlineMatchIsWrittenAndReadTheSame() {
        assertEquals(GoldenFormats.ONLINE.trim(), OnlineMatchCodec.encode(online))
        assertEquals(online, OnlineMatchCodec.decode(GoldenFormats.ONLINE.trim()))
    }

    @Test
    fun savedLocalMatchesAreWrittenAndReadTheSame() {
        assertEquals(GoldenFormats.LOCAL.trim(), localMatches.joinToString("\n\n") { lines(LocalMatchCodec.encode(it)!!) })
        assertEquals(localMatches, GoldenFormats.LOCAL.trim().split("\n\n").map { LocalMatchCodec.decode(values(it)) })
    }

    @Test
    fun savedStatisticsAreWrittenAndReadTheSame() {
        assertEquals(GoldenFormats.STATS.trim(), ComputerStatsCodec.encode(stats))
        assertEquals(stats, ComputerStatsCodec.decode(GoldenFormats.STATS.trim()))
    }

    @Test
    fun savedTournamentMatchIsWrittenAndReadTheSame() {
        val written = MemoryStorage()
        TournamentMatchStore(written).apply {
            begin(played.copy(reported = false, shots = queued.shots, hits = queued.hits))
            finish(queued.winner)
        }
        assertEquals(GoldenFormats.TOURNAMENT.trim(), lines(written.values))
        val read = TournamentMatchStore(MemoryStorage(values(GoldenFormats.TOURNAMENT).toMutableMap()))
        assertEquals(played.copy(shots = queued.shots, hits = queued.hits), read.link)
        assertEquals(listOf(queued), read.queue)
    }
}
