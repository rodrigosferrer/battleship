package com.battleship.nearby

import com.battleship.engine.BoardView
import com.battleship.engine.CellState
import com.battleship.engine.Coordinate
import com.battleship.engine.EngineJson
import com.battleship.engine.EngineResult
import com.battleship.engine.Fleet
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.GameState
import com.battleship.engine.Player
import com.battleship.engine.Salvo
import com.battleship.engine.SalvoReport
import com.battleship.engine.SpecialShot
import com.battleship.engine.flatMap
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** El anfitrión es el jugador 1 del motor; el invitado, el 2. */
enum class Role(val player: Player) { HOST(Player.ONE), GUEST(Player.TWO) }

data class FoundGame(val endpointId: String, val hostName: String, val token: String)

enum class Link { OFFLINE, CONNECTED, RECONNECTING }

enum class EndReason {
    /** No se pudo reconectar en el plazo: la partida termina sin ganador. */
    CONNECTION_LOST,
    VERSION_MISMATCH,

    /** No se pudo anunciar o buscar partidas. */
    TRANSPORT_FAILED,

    /** El rival se fue antes de que empezara la partida. */
    RIVAL_LEFT,
}

sealed interface Stage {
    data object Idle : Stage

    /** Anfitrión visible, esperando que alguien se una. */
    data object Hosting : Stage

    /** Invitado buscando partidas. [rejected]: el último anfitrión rechazó o falló la conexión. */
    data class Browsing(val games: List<FoundGame>, val rejected: Boolean = false) : Stage

    /** Invitado esperando que el anfitrión responda el pedido. */
    data class Requesting(val hostName: String) : Stage

    /** Ambos ven el mismo código; la conexión sigue cuando los dos aceptan. */
    data class Verifying(val code: String, val rivalName: String, val accepted: Boolean) : Stage

    /** Invitado conectado esperando las reglas del anfitrión. */
    data object AwaitingRules : Stage

    /** Invitado viendo las reglas antes de colocar su flota. */
    data object Rules : Stage

    data class Placing(val layout: FleetLayout) : Stage

    /** Flota confirmada, esperando al rival. */
    data object Ready : Stage

    /**
     * Batalla. [pending] es la salva propia enviada y todavía sin resultado; [lastReport] son los
     * resultados de la última salva propia y [incoming] los de la última salva recibida.
     */
    data class Battle(
        val state: GameState,
        val pending: Salvo? = null,
        val lastReport: SalvoReport? = null,
        val incoming: SalvoReport? = null,
        /** [pending] o el último tiro propio los disparó la app porque se acabó el tiempo. */
        val timedOut: Boolean = false,
    ) : Stage

    /**
     * La partida terminó. [rivalBoard] es null hasta recibir la flota rival; después muestra el
     * tablero rival completo.
     */
    data class Over(
        val state: GameState,
        val lastReport: SalvoReport?,
        val incoming: SalvoReport?,
        val rivalBoard: BoardView? = null,
        val rematchRequested: Boolean = false,
        val rivalWantsRematch: Boolean = false,
        val rivalLeft: Boolean = false,
    ) : Stage

    /** El rival abandonó la partida en curso: ganamos por abandono. */
    data object RivalAbandoned : Stage

    /** [failure]: qué falló y con qué código, cuando [reason] es [EndReason.TRANSPORT_FAILED]. */
    data class Ended(val reason: EndReason, val failure: TransportEvent.Failure? = null) : Stage
}

data class NearbyState(
    val myName: String,
    val role: Role? = null,
    val rivalName: String? = null,
    val config: GameConfig? = null,
    /** Número de partida dentro de esta conexión; aumenta con cada revancha. */
    val game: Int = 0,
    val stage: Stage = Stage.Idle,
    val link: Link = Link.OFFLINE,
    val rivalReady: Boolean = false,
    /**
     * En la sala, pasó [Timing.lobbyHintMs] sin que aparezca ninguna partida (invitado) o ningún
     * rival (anfitrión): la pantalla muestra qué revisar y sigue buscando o esperando.
     */
    val lobbyHint: Boolean = false,
    /**
     * Plazo de la reconexión en curso, en ms, cuando no es el de [Timing.reconnectWindowMs]: al
     * retomar una partida guardada queda solo lo que le falta al plazo que el otro ya empezó a contar.
     */
    val reconnectWindowMs: Long? = null,
    /** Reloj del turno en curso; null sin tiempo por turno, fuera de la batalla o con un tiro en el aire. */
    val clock: TurnClock? = null,
) {
    val me: Player? get() = role?.player
    val names: List<String>
        get() = if (role == Role.GUEST) listOf(rivalName.orEmpty(), myName) else listOf(myName, rivalName.orEmpty())

    fun name(player: Player): String = names[player.ordinal]
}

/**
 * Reloj del turno [turn] (largo del historial): le quedan [leftMs] y corre si [running]. Cambia solo
 * al empezar, pausarse o seguir; la pantalla descuenta por su cuenta mientras corre.
 */
data class TurnClock(val leftMs: Long, val running: Boolean, val turn: Int)

/** Lo menos que le queda a un turno al seguir después de una pausa. */
const val TURN_RESUME_MIN_MS = 10_000L

/** Tiempos de la sesión; los tests usan tiempo virtual. */
data class Timing(
    val reconnectWindowMs: Long = 60_000,
    val heartbeatMs: Long = 3_000,
    /** Sin recibir nada durante este tiempo, la conexión se da por perdida. */
    val silenceMs: Long = 12_000,
    val retryMs: Long = 2_000,
    /** Margen para que salga el último mensaje antes de cortar. */
    val farewellMs: Long = 800,
    /** Tiempo en la sala sin encontrar a nadie antes de mostrar la pista de qué revisar. */
    val lobbyHintMs: Long = 20_000,
    /**
     * Espera antes de que corra el reloj del turno: lo que tardan en verse los resultados y el
     * efecto del tiro anterior (FINISH_DELAY_MS de la pantalla), y en el primer turno el sorteo.
     */
    val turnLeadMs: Long = 2_600,
    val drawLeadMs: Long = 3_500,
)

/**
 * Partida en dos dispositivos sobre un [Transport]. Cada dispositivo conoce solo su flota: los tiros
 * viajan como mensajes, el que los recibe los resuelve con el motor y devuelve el resultado.
 *
 * Debajo de la partida hay un enlace confiable: cada mensaje numerado se guarda hasta que el otro
 * lado confirma haberlo recibido, se reenvía al reconectar y se descarta si llega repetido. Así
 * un corte a mitad de partida no pierde ni duplica jugadas.
 *
 * Todos los métodos públicos y los eventos del transporte se procesan en el hilo de [scope]
 * (el principal en la app, el del test en los tests).
 */
class NearbySession(
    private val transport: Transport,
    private val scope: CoroutineScope,
    myName: String,
    private val random: Random = Random.Default,
    private val timing: Timing = Timing(),
    private val protocolVersion: Int = PROTOCOL_VERSION,
) {
    private val _state = MutableStateFlow(NearbyState(myName = myName))
    val state: StateFlow<NearbyState> = _state.asStateFlow()
    private var s: NearbyState
        get() = _state.value
        set(value) { _state.value = value }

    private val events = Channel<TransportEvent>(Channel.UNLIMITED)
    private var token: String = ""
    private var peerId: String? = null
    private var pendingId: String? = null
    private var established = false
    private var closed = false
    private var leaving = false
    /** En segundo plano ([pauseLobby]). */
    private var paused = false

    /** Bluetooth, Wi‑Fi o ubicación apagados ([radiosReady]). */
    private var radiosOff = false
    private val lobbyActive: Boolean get() = !paused && !radiosOff

    private var fleet: Fleet? = null
    private var rivalFleet: Fleet? = null

    // Enlace confiable.
    private var sentSeq = 0L
    private var received = 0L
    private val outbox = ArrayDeque<Pair<Long, Wire>>()
    private val early = sortedMapOf<Long, Wire>()

    private var heartbeat: Job? = null
    private var watchdog: Job? = null
    private var deadline: Job? = null
    private var lobbyTimer: Job? = null

    // Reloj del turno.
    private var clock: Job? = null
    /** Lo que le queda al turno en curso; null sin tiempo por turno o sin turno que contar. */
    private var clockLeftMs: Long? = null
    /** Celdas marcadas o elegidas ([aim]): las primeras que se disparan si se acaba el tiempo. */
    private var marks: List<Coordinate> = emptyList()

    /** Lo que se transmite al terminar el paso en curso, después de guardar ([flush]). */
    private val transmit = ArrayList<Pair<String, String>>()

    /**
     * Recibe la [snapshot] antes de que salga cualquier mensaje y después de cada cambio, para
     * guardarla (null: no hay nada que retomar). Lo que se le dice al otro (mensajes y confirmaciones)
     * queda guardado, junto con el estado que lo produjo, antes de salir: si el proceso muere, al
     * retomar no se pierde ni se repite nada.
     */
    var onCheckpoint: ((SessionSnapshot?) -> Unit)? = null
    private var checkpointKey: Any? = Unit

    private val consumer: Job = scope.launch {
        for (event in events) {
            handle(event)
            flush()
        }
    }

    init {
        transport.setListener { events.trySend(it) }
    }

    private val myInfo: EndpointInfo get() = EndpointInfo(s.myName, token)

    // ---------------------------------------------------------------- Sala

    /** Crea la partida con [config] y queda visible para los dispositivos cercanos. */
    fun host(config: GameConfig) {
        if (closed || s.stage != Stage.Idle) return
        token = newToken()
        s = s.copy(role = Role.HOST, config = config, stage = Stage.Hosting)
        if (lobbyActive) startLobby()
    }

    /** Empieza a buscar partidas cercanas. */
    fun browse() {
        if (closed) return
        if (s.stage != Stage.Idle && s.stage !is Stage.Browsing) return
        s = s.copy(role = Role.GUEST, stage = Stage.Browsing(emptyList()))
        if (lobbyActive) startLobby()
    }

    fun join(game: FoundGame) {
        val browsing = s.stage as? Stage.Browsing ?: return
        if (browsing.games.none { it.endpointId == game.endpointId }) return
        token = game.token
        pendingId = game.endpointId
        stopLobbyTimer()
        s = s.copy(stage = Stage.Requesting(game.hostName))
        transport.requestConnection(game.endpointId, myInfo)
    }

    /** Acepta la conexión tras ver el código. Se conecta cuando el otro también acepta. */
    fun acceptConnection() {
        val verifying = s.stage as? Stage.Verifying ?: return
        val id = pendingId ?: return
        if (verifying.accepted) return
        s = s.copy(stage = verifying.copy(accepted = true))
        transport.acceptConnection(id)
    }

    fun rejectConnection() {
        if (s.stage !is Stage.Verifying) return
        pendingId?.let(transport::rejectConnection)
        pendingId = null
        backToLobby(rejected = false)
    }

    /**
     * Al pasar a segundo plano en la sala se deja de anunciar y de buscar; [resumeLobby] lo
     * retoma al volver.
     */
    fun pauseLobby() = gate { paused = true }

    fun resumeLobby() = gate { paused = false }

    /**
     * La pantalla avisa si Bluetooth, Wi‑Fi o (hasta Android 12) la ubicación están apagados. Con
     * alguno apagado la sala no anuncia ni busca, para que Nearby no falle de entrada; al
     * encenderlos sigue sola.
     */
    fun radiosReady(ready: Boolean) = gate { radiosOff = !ready }

    private fun gate(change: () -> Unit) {
        if (closed) return
        val before = lobbyActive
        change()
        val after = lobbyActive
        if (before == after) return
        if (after) startLobby() else stopLobby()
    }

    /** Anuncia o busca según la etapa de la sala, y arranca el plazo de la pista. */
    private fun startLobby() {
        when (val stage = s.stage) {
            Stage.Hosting -> transport.startAdvertising(myInfo)
            is Stage.Browsing -> {
                s = s.copy(stage = stage.copy(games = emptyList()))
                transport.startDiscovery()
            }
            else -> return
        }
        startLobbyTimer()
    }

    private fun stopLobby() {
        when (s.stage) {
            Stage.Hosting -> transport.stopAdvertising()
            is Stage.Browsing -> transport.stopDiscovery()
            else -> return
        }
        stopLobbyTimer()
    }

    private fun startLobbyTimer() {
        stopLobbyTimer()
        lobbyTimer = scope.launch {
            delay(timing.lobbyHintMs)
            val waiting = when (val stage = s.stage) {
                Stage.Hosting -> true
                is Stage.Browsing -> stage.games.isEmpty()
                else -> false
            }
            if (waiting && lobbyActive) s = s.copy(lobbyHint = true)
        }
    }

    private fun stopLobbyTimer() {
        lobbyTimer?.cancel()
        lobbyTimer = null
        if (s.lobbyHint) s = s.copy(lobbyHint = false)
    }

    // ---------------------------------------------------------------- Partida

    /** El invitado ya vio las reglas y pasa a colocar su flota. */
    fun startPlacing() {
        val config = s.config ?: return
        if (s.stage == Stage.Rules) s = s.copy(stage = Stage.Placing(FleetLayout.empty(config)))
        flush()
    }

    fun updateLayout(layout: FleetLayout) {
        val placing = s.stage as? Stage.Placing ?: return
        if (layout.config == s.config) s = s.copy(stage = placing.copy(layout = layout))
        flush()
    }

    /** Confirma la flota («Listo»). */
    fun ready(ships: Fleet) {
        val config = s.config ?: return
        if (s.stage !is Stage.Placing) return
        val valid = Fleet.create(config, ships.ships).getOrNull() ?: return
        fleet = valid
        s = s.copy(stage = Stage.Ready)
        send(Wire.Ready(s.game))
        maybeStart()
        flush()
    }

    /** Dispara en el turno propio. Se ignora fuera de turno, sin conexión o con un tiro pendiente. */
    fun fire(shots: List<Coordinate>) = shoot(shots, timedOut = false)

    /** Usa un tiro especial en el turno propio, con las mismas condiciones que [fire]. */
    fun fireSpecial(special: SpecialShot) = shoot(emptyList(), timedOut = false, special)

    /** Las celdas marcadas o elegidas en el tablero rival, en orden; se disparan primero si se acaba el tiempo. */
    fun aim(cells: List<Coordinate>) {
        marks = cells
    }

    private fun shoot(shots: List<Coordinate>, timedOut: Boolean, special: SpecialShot? = null) {
        val battle = s.stage as? Stage.Battle ?: return
        val me = s.me ?: return
        if (s.link != Link.CONNECTED || battle.pending != null) return
        val valid = if (special == null) battle.state.validateSalvo(me, shots) else battle.state.validateSpecial(me, special)
        val salvo = valid.getOrNull() ?: return
        val turn = battle.state.history.size
        stopClock()
        s = s.copy(stage = battle.copy(pending = salvo, lastReport = null, timedOut = timedOut))
        send(
            if (battle.state.config.salvo || salvo.special != null) Wire.Salvo(s.game, turn, salvo.shots, salvo.special)
            else Wire.Shot(s.game, turn, salvo.shots.single())
        )
        flush()
    }

    fun requestRematch() {
        val over = s.stage as? Stage.Over ?: return
        if (over.rematchRequested || over.rivalLeft || over.rivalBoard == null) return
        s = s.copy(stage = over.copy(rematchRequested = true))
        send(Wire.Rematch(s.game))
        maybeRematch()
        flush()
    }

    /**
     * Sale del modo: si hay un rival conectado le avisa (abandono durante la partida, o que no
     * habrá revancha al final) y cierra la conexión. Se puede llamar varias veces.
     */
    fun leave() {
        if (closed || leaving) return
        val inGame = when (val stage = s.stage) {
            Stage.AwaitingRules, Stage.Rules, is Stage.Placing, Stage.Ready, is Stage.Battle -> true
            is Stage.Over -> !stage.rivalLeft
            else -> false
        }
        if (established && inGame) {
            leaving = true
            send(Wire.Abandon(s.game))
            scope.launch {
                delay(timing.farewellMs)
                shutdown()
                flush()
            }
        } else shutdown()
        flush()
    }

    // ---------------------------------------------------------------- Eventos

    private fun handle(event: TransportEvent) {
        if (closed) return
        when (event) {
            is TransportEvent.EndpointFound -> onFound(event)
            is TransportEvent.EndpointLost -> {
                val browsing = s.stage as? Stage.Browsing ?: return
                if (browsing.games.none { it.endpointId == event.endpointId }) return
                val games = browsing.games.filter { it.endpointId != event.endpointId }
                s = s.copy(stage = browsing.copy(games = games))
                // Sin partidas otra vez: vuelve a correr el plazo de la pista.
                if (games.isEmpty() && lobbyActive) startLobbyTimer()
            }
            is TransportEvent.ConnectionInitiated -> onInitiated(event)
            is TransportEvent.Connected -> onConnected(event.endpointId)
            is TransportEvent.ConnectionFailed -> onConnectionFailed(event.endpointId)
            is TransportEvent.Disconnected -> if (event.endpointId == peerId) onLinkDown()
            is TransportEvent.Received -> if (event.endpointId == peerId) onText(event.text)
            is TransportEvent.Failure -> if (!established) end(EndReason.TRANSPORT_FAILED, failure = event)
        }
    }

    private fun onFound(event: TransportEvent.EndpointFound) {
        if (s.link == Link.RECONNECTING) {
            if (s.role == Role.GUEST && event.info.token == token && pendingId == null) {
                pendingId = event.endpointId
                transport.requestConnection(event.endpointId, myInfo)
            }
            return
        }
        val browsing = s.stage as? Stage.Browsing ?: return
        val found = FoundGame(event.endpointId, event.info.name, event.info.token)
        stopLobbyTimer()
        s = s.copy(stage = browsing.copy(games = browsing.games.filter { it.endpointId != event.endpointId } + found))
    }

    private fun onInitiated(event: TransportEvent.ConnectionInitiated) {
        if (s.link == Link.RECONNECTING) {
            // La misma partida volviendo: se acepta sin mostrar el código otra vez.
            if (event.info.token == token) {
                pendingId = event.endpointId
                transport.acceptConnection(event.endpointId)
            } else transport.rejectConnection(event.endpointId)
            return
        }
        val waiting = s.stage == Stage.Hosting || s.stage is Stage.Requesting && event.endpointId == pendingId
        if (!waiting || established || event.info.token != token) {
            transport.rejectConnection(event.endpointId)
            return
        }
        pendingId = event.endpointId
        stopLobbyTimer()
        s = s.copy(rivalName = event.info.name, stage = Stage.Verifying(event.code, event.info.name, accepted = false))
    }

    private fun onConnected(endpointId: String) {
        if (endpointId != pendingId) return
        pendingId = null
        peerId = endpointId
        transport.stopAdvertising()
        transport.stopDiscovery()
        val first = !established
        established = true
        deadline?.cancel()
        s = s.copy(link = Link.CONNECTED, reconnectWindowMs = null)
        sendRaw(Wire.Hello(s.myName, token, received), seq = 0)
        startHeartbeat()
        if (!first) resumeClock()
        if (first) {
            if (s.role == Role.HOST) {
                val config = s.config ?: return
                s = s.copy(stage = Stage.Placing(FleetLayout.empty(config)))
                send(Wire.Config(config))
            } else s = s.copy(stage = Stage.AwaitingRules)
        }
    }

    private fun onConnectionFailed(endpointId: String) {
        if (endpointId != pendingId) return
        pendingId = null
        if (s.link == Link.RECONNECTING) {
            if (s.role == Role.GUEST) scope.launch {
                delay(timing.retryMs)
                if (s.link == Link.RECONNECTING && pendingId == null) {
                    transport.stopDiscovery()
                    transport.startDiscovery()
                }
            }
            return
        }
        if (!established) backToLobby(rejected = true)
    }

    /** Se perdió la conexión: se pausa la partida y se intenta reconectar durante un minuto. */
    private fun onLinkDown() {
        peerId?.let(transport::disconnect)
        peerId = null
        stopTimers()
        pauseClock()
        if (!established) {
            backToLobby(rejected = true)
            return
        }
        val finished = leaving || when (val stage = s.stage) {
            Stage.RivalAbandoned, is Stage.Ended -> true
            is Stage.Over -> stage.rivalLeft
            else -> false
        }
        if (finished) {
            s = s.copy(link = Link.OFFLINE)
            return
        }
        startReconnect(timing.reconnectWindowMs)
    }

    /** Pausa la partida y espera al otro durante [windowMs]: anuncia (anfitrión) o busca (invitado). */
    private fun startReconnect(windowMs: Long) {
        pendingId = null
        if (windowMs <= 0) {
            end(EndReason.CONNECTION_LOST)
            return
        }
        val window = windowMs.takeIf { it != timing.reconnectWindowMs }
        s = s.copy(link = Link.RECONNECTING, reconnectWindowMs = window)
        if (s.role == Role.HOST) transport.startAdvertising(myInfo) else transport.startDiscovery()
        deadline = scope.launch {
            delay(windowMs)
            if (s.link == Link.RECONNECTING) end(EndReason.CONNECTION_LOST)
            flush()
        }
    }

    private fun onText(text: String) {
        when (val decoded = WireCodec.decode(text, protocolVersion)) {
            Decoded.Malformed -> return
            is Decoded.VersionMismatch -> {
                end(EndReason.VERSION_MISMATCH, farewell = true)
                return
            }
            is Decoded.Ok -> {
                restartWatchdog()
                val envelope = decoded.envelope
                while (outbox.isNotEmpty() && outbox.first().first <= envelope.ack) outbox.removeFirst()
                if (envelope.seq == 0L) {
                    onControl(envelope.body)
                    return
                }
                if (envelope.seq <= received) return // repetido
                early[envelope.seq] = envelope.body
                while (true) {
                    val next = early.remove(received + 1) ?: break
                    received++
                    onMessage(next)
                    if (closed) return
                }
            }
        }
    }

    private fun onControl(body: Wire) {
        if (body !is Wire.Hello) return
        if (s.rivalName == null) s = s.copy(rivalName = body.name)
        // Reenvía lo que el otro lado no llegó a recibir antes del corte.
        for ((seq, wire) in outbox) if (seq > body.received) sendRaw(wire, seq)
    }

    private fun onMessage(message: Wire) {
        when (message) {
            is Wire.Hello, Wire.Heartbeat -> Unit
            is Wire.Config -> if (s.role == Role.GUEST && s.stage == Stage.AwaitingRules) {
                s = s.copy(config = message.config, stage = Stage.Rules)
            }
            is Wire.Ready -> if (message.game == s.game) {
                s = s.copy(rivalReady = true)
                maybeStart()
            }
            is Wire.Start -> if (s.role == Role.GUEST && message.game == s.game && s.stage == Stage.Ready) {
                startBattle(message.firstPlayer)
            }
            is Wire.Shot -> onShots(message.game, message.turn, listOf(message.target))
            is Wire.Salvo -> onShots(message.game, message.turn, message.targets, message.special)
            is Wire.Result -> onResult(message)
            is Wire.GameOver -> onRivalFleet(message)
            is Wire.Rematch -> {
                val over = s.stage as? Stage.Over ?: return
                if (message.game != s.game) return
                s = s.copy(stage = over.copy(rivalWantsRematch = true))
                maybeRematch()
            }
            is Wire.Abandon -> onRivalLeft(message.game)
        }
    }

    // ---------------------------------------------------------------- Juego

    private fun maybeStart() {
        if (s.role != Role.HOST || s.stage != Stage.Ready || !s.rivalReady) return
        val first = if (random.nextBoolean()) Player.ONE else Player.TWO
        send(Wire.Start(s.game, first))
        startBattle(first)
    }

    private fun startBattle(first: Player) {
        val config = s.config ?: return
        val own = fleet ?: return
        val start = if (s.role == Role.HOST) GameState.start(config, own, null, first)
        else GameState.start(config, null, own, first)
        val state = start.getOrNull() ?: return
        s = s.copy(stage = Stage.Battle(state))
        startClock(timing.drawLeadMs)
    }

    /** Tiros del rival: se resuelven sobre la flota propia y se devuelve el resultado. */
    private fun onShots(game: Int, turn: Int, targets: List<Coordinate>, special: SpecialShot? = null) {
        val battle = s.stage as? Stage.Battle ?: return
        val rival = s.me?.opponent ?: return
        if (game != s.game || turn != battle.state.history.size) return
        val move = battle.state.resolve(Salvo(rival, targets, special)).getOrNull() ?: return
        send(Wire.Result(s.game, turn, move.report))
        if (move.state.isOver) finish(move.state, battle.lastReport, move.report)
        else {
            s = s.copy(stage = battle.copy(state = move.state, incoming = move.report))
            startClock(timing.turnLeadMs)
        }
    }

    private fun onResult(message: Wire.Result) {
        val battle = s.stage as? Stage.Battle ?: return
        val pending = battle.pending ?: return
        if (message.game != s.game || message.turn != battle.state.history.size) return
        if (message.report.salvo != pending) return
        val next = battle.state.applyReport(message.report).getOrNull() ?: return
        if (next.isOver) finish(next, message.report, battle.incoming)
        else {
            s = s.copy(stage = battle.copy(state = next, pending = null, lastReport = message.report))
            startClock(timing.turnLeadMs)
        }
    }

    private fun finish(state: GameState, lastReport: SalvoReport?, incoming: SalvoReport?) {
        val own = fleet ?: return
        stopClock()
        send(Wire.GameOver(s.game, own.ships))
        s = s.copy(stage = Stage.Over(state, lastReport, incoming, rivalBoard = rivalFleet?.let { reveal(state, it) }))
    }

    private fun onRivalFleet(message: Wire.GameOver) {
        if (message.game != s.game) return
        val config = s.config ?: return
        val received = Fleet.create(config, message.fleet).getOrNull() ?: return
        rivalFleet = received
        val over = s.stage as? Stage.Over ?: return
        s = s.copy(stage = over.copy(rivalBoard = reveal(over.state, received)))
    }

    /**
     * Tablero rival completo. Se repite el historial con las dos flotas para comprobar que los
     * resultados informados coinciden con la flota revelada; si no coinciden, se muestra solo lo
     * descubierto durante la partida.
     */
    private fun reveal(state: GameState, rival: Fleet): BoardView {
        val me = s.me ?: return state.targetBoard(Player.ONE)
        val own = fleet ?: return state.targetBoard(me)
        val (one, two) = if (me == Player.ONE) own to rival else rival to own
        val replayed = state.history.fold(GameState.start(state.config, one, two, state.firstPlayer)) { acc, report ->
            acc.flatMap { it.applyReport(report) }
        }
        return when (replayed) {
            is EngineResult.Ok -> replayed.value.ownBoard(me.opponent).getOrNull() ?: state.targetBoard(me)
            is EngineResult.Err -> state.targetBoard(me)
        }
    }

    private fun maybeRematch() {
        val over = s.stage as? Stage.Over ?: return
        val config = s.config ?: return
        if (!over.rematchRequested || !over.rivalWantsRematch) return
        fleet = null
        rivalFleet = null
        s = s.copy(game = s.game + 1, rivalReady = false, stage = Stage.Placing(FleetLayout.empty(config)))
    }

    private fun onRivalLeft(game: Int) {
        if (game != s.game) return
        when (val stage = s.stage) {
            is Stage.Over -> s = s.copy(stage = stage.copy(rivalLeft = true))
            Stage.AwaitingRules, Stage.Rules -> s = s.copy(stage = Stage.Ended(EndReason.RIVAL_LEFT))
            is Stage.Placing, Stage.Ready, is Stage.Battle -> s = s.copy(stage = Stage.RivalAbandoned)
            else -> return
        }
        stopClock()
        scope.launch {
            delay(timing.farewellMs)
            shutdown()
            flush()
        }
    }

    // ---------------------------------------------------------------- Enlace

    private fun send(message: Wire) {
        val seq = ++sentSeq
        outbox.addLast(seq to message)
        sendRaw(message, seq)
    }

    private fun sendRaw(message: Wire, seq: Long) {
        val id = peerId ?: return
        if (s.link != Link.CONNECTED) return
        transmit += id to WireCodec.encode(Envelope(protocolVersion, seq, received, message))
    }

    /**
     * Fin de cada paso (evento del transporte, acción de la persona o temporizador): primero se
     * guarda el estado ([onCheckpoint]) y recién después sale lo que el paso quiso enviar. Guardar
     * al enviar no alcanzaría: varios pasos envían antes de cambiar la etapa.
     */
    private fun flush() {
        onCheckpoint?.let { sink ->
            val key = listOf(s, fleet, rivalFleet, sentSeq, received, outbox.toList(), established, leaving, closed)
            if (key != checkpointKey) {
                checkpointKey = key
                sink(snapshot())
            }
        }
        if (transmit.isEmpty()) return
        val batch = transmit.toList()
        transmit.clear()
        for ((id, text) in batch) transport.send(id, text)
    }

    /** Lo necesario para retomar la partida en otro proceso; null si no hay nada que retomar. */
    fun snapshot(): SessionSnapshot? {
        if (!established || leaving || closed) return null
        val role = s.role ?: return null
        val saved = when (val stage = s.stage) {
            Stage.AwaitingRules -> SavedStage.AwaitingRules
            Stage.Rules -> SavedStage.Rules
            is Stage.Placing -> SavedStage.Placing(stage.layout)
            Stage.Ready -> SavedStage.Ready
            is Stage.Battle -> SavedStage.Battle(EngineJson.encodeState(stage.state), stage.pending, stage.lastReport, stage.incoming, clockLeftMs)
            is Stage.Over -> if (stage.rivalLeft) return null else SavedStage.Over(
                EngineJson.encodeState(stage.state), stage.lastReport, stage.incoming, stage.rematchRequested, stage.rivalWantsRematch,
            )
            else -> return null
        }
        return SessionSnapshot(
            role = role,
            myName = s.myName,
            rivalName = s.rivalName,
            config = s.config,
            game = s.game,
            rivalReady = s.rivalReady,
            token = token,
            fleet = fleet?.ships,
            rivalFleet = rivalFleet?.ships,
            sentSeq = sentSeq,
            received = received,
            outbox = outbox.map { (seq, body) -> Outgoing(seq, body) },
            stage = saved,
        )
    }

    /** Vuelve a la partida de [snapshot] y espera al otro durante [remainingMs] (ver [resume]). */
    private fun restore(snapshot: SessionSnapshot, remainingMs: Long) {
        val config = snapshot.config
        token = snapshot.token
        fleet = config?.let { c -> snapshot.fleet?.let { Fleet.create(c, it).getOrNull() } }
        rivalFleet = config?.let { c -> snapshot.rivalFleet?.let { Fleet.create(c, it).getOrNull() } }
        sentSeq = snapshot.sentSeq
        received = snapshot.received
        outbox.clear()
        for (o in snapshot.outbox) outbox.addLast(o.seq to o.body)
        established = true
        s = s.copy(role = snapshot.role, rivalName = snapshot.rivalName, config = config, game = snapshot.game, rivalReady = snapshot.rivalReady)
        val stage = when (val saved = snapshot.stage) {
            SavedStage.AwaitingRules -> Stage.AwaitingRules
            SavedStage.Rules -> Stage.Rules
            is SavedStage.Placing -> Stage.Placing(saved.layout)
            SavedStage.Ready -> Stage.Ready
            is SavedStage.Battle -> Stage.Battle(
                config?.let { SnapshotCodec.restoreState(saved.state, it) } ?: return end(EndReason.CONNECTION_LOST),
                saved.pending, saved.lastReport, saved.incoming,
            ).also { battle ->
                // Queda en pausa con lo que le quedaba; sigue al reconectar ([resumeClock]).
                clockLeftMs = saved.turnLeftMs
                saved.turnLeftMs?.let { s = s.copy(clock = TurnClock(it, running = false, battle.state.history.size)) }
            }
            is SavedStage.Over -> {
                val state = config?.let { SnapshotCodec.restoreState(saved.state, it) } ?: return end(EndReason.CONNECTION_LOST)
                Stage.Over(
                    state, saved.lastReport, saved.incoming,
                    rivalBoard = rivalFleet?.let { reveal(state, it) },
                    rematchRequested = saved.rematchRequested,
                    rivalWantsRematch = saved.rivalWantsRematch,
                )
            }
        }
        s = s.copy(stage = stage)
        // Ya está guardada así: no hace falta volver a escribirla.
        checkpointKey = listOf(s, fleet, rivalFleet, sentSeq, received, outbox.toList(), established, leaving, closed)
        startReconnect(remainingMs)
    }

    private fun startHeartbeat() {
        heartbeat?.cancel()
        heartbeat = scope.launch {
            while (isActive) {
                delay(timing.heartbeatMs)
                sendRaw(Wire.Heartbeat, seq = 0)
                flush()
            }
        }
        restartWatchdog()
    }

    private fun restartWatchdog() {
        watchdog?.cancel()
        if (s.link != Link.CONNECTED) return
        watchdog = scope.launch {
            delay(timing.silenceMs)
            if (s.link == Link.CONNECTED) onLinkDown()
            flush()
        }
    }

    private fun stopTimers() {
        heartbeat?.cancel()
        watchdog?.cancel()
        heartbeat = null
        watchdog = null
    }

    // ---------------------------------------------------------------- Reloj del turno

    /**
     * Turno nuevo (también el que se repite tras acertar): el reloj vuelve al tiempo entero y empieza
     * a correr después de [lead]. Corre en los dos dispositivos; solo el que tiene el turno dispara
     * cuando se acaba ([timeUp]), el otro solo lo muestra.
     */
    private fun startClock(lead: Long) {
        val seconds = s.config?.turnTimer?.seconds ?: 0
        if (seconds == 0) return
        stopClock()
        clockLeftMs = seconds * 1000L
        runClock(lead)
    }

    private fun runClock(lead: Long) {
        val turn = (s.stage as? Stage.Battle)?.state?.history?.size ?: return
        val start = clockLeftMs ?: return
        s = s.copy(clock = TurnClock(start, running = false, turn))
        clock = scope.launch {
            delay(lead)
            s = s.copy(clock = TurnClock(clockLeftMs ?: return@launch, running = true, turn))
            flush()
            while (true) {
                val left = clockLeftMs ?: return@launch
                if (left <= 0) break
                delay(minOf(1_000, left))
                clockLeftMs = left - minOf(1_000, left)
            }
            timeUp()
            flush()
        }
    }

    /** Conexión perdida (o la app en línea en segundo plano): el reloj se detiene con lo que le queda. */
    private fun pauseClock() {
        clock?.cancel()
        clock = null
        val left = clockLeftMs ?: return
        s.clock?.let { s = s.copy(clock = it.copy(leftMs = left, running = false)) }
    }

    /** Al reconectar el turno sigue con lo que le quedaba, nunca menos de [TURN_RESUME_MIN_MS]. */
    private fun resumeClock() {
        val left = clockLeftMs ?: return
        val battle = s.stage as? Stage.Battle ?: return
        if (battle.pending != null) return
        clockLeftMs = maxOf(left, TURN_RESUME_MIN_MS)
        runClock(0)
    }

    private fun stopClock() {
        clock?.cancel()
        clock = null
        clockLeftMs = null
        if (s.clock != null) s = s.copy(clock = null)
    }

    /**
     * Se acabó el tiempo: si el turno es de este dispositivo, dispara por la persona las celdas que
     * había marcado o elegido y, hasta completar los tiros del turno, celdas al azar sin disparar.
     * Nunca usa un tiro especial. El dispositivo que espera nunca dispara por el otro.
     */
    private fun timeUp() {
        val battle = s.stage as? Stage.Battle ?: return
        val me = s.me ?: return
        if (battle.state.currentPlayer != me || battle.pending != null || s.link != Link.CONNECTED) return
        val board = battle.state.targetBoard(me)
        // Las celdas libres salen del tablero mismo (rows ya viene cortado por su lado), no de un 10×10 fijo.
        val open = board.rows.flatMapIndexed { r, row ->
            // Las que barrió el sonar tampoco se dispararon todavía.
            row.mapIndexedNotNull { c, cell -> if (cell == CellState.Water || cell is CellState.Scanned) Coordinate(r, c) else null }
        }
        val allowed = battle.state.shotsAllowed
        val chosen = marks.distinct().filter { it in open }.take(allowed)
        val filler = (open - chosen.toSet()).shuffled(random).take(allowed - chosen.size)
        // No debería pasar: shotsAllowed nunca supera las celdas libres y las marcas se filtran. Si igual
        // el motor rechaza la salva, se prueba una al azar entre las libres y, si tampoco, queda en el log.
        val salvo = (chosen + filler).takeIf { battle.state.validateSalvo(me, it) is EngineResult.Ok }
            ?: open.shuffled(random).take(allowed)
        if (battle.state.validateSalvo(me, salvo) !is EngineResult.Ok) {
            runCatching { NearbyLog.w("Se acabó el tiempo y no hay salva válida: libres $open, permitidos $allowed") }
        }
        shoot(salvo, timedOut = true)
    }

    private fun backToLobby(rejected: Boolean) {
        pendingId = null
        when (s.role) {
            Role.HOST -> {
                s = s.copy(rivalName = null, stage = Stage.Hosting)
                if (lobbyActive) startLobbyTimer()
            }
            Role.GUEST -> {
                s = s.copy(rivalName = null, stage = Stage.Browsing(emptyList(), rejected))
                transport.stopDiscovery()
                if (lobbyActive) {
                    transport.startDiscovery()
                    startLobbyTimer()
                }
            }
            null -> s = s.copy(stage = Stage.Idle)
        }
    }

    private fun end(reason: EndReason, farewell: Boolean = false, failure: TransportEvent.Failure? = null) {
        s = s.copy(stage = Stage.Ended(reason, failure), link = Link.OFFLINE, lobbyHint = false)
        if (farewell) {
            // Deja salir el saludo propio para que el otro lado también vea el aviso.
            leaving = true
            scope.launch {
                delay(timing.farewellMs)
                shutdown()
                flush()
            }
        } else shutdown()
    }

    private fun shutdown() {
        if (closed) return
        closed = true
        stopTimers()
        clock?.cancel()
        deadline?.cancel()
        lobbyTimer?.cancel()
        transport.stopAll()
        transport.setListener(null)
        if (s.link != Link.OFFLINE) s = s.copy(link = Link.OFFLINE)
        events.close()
        consumer.cancel()
    }

    private fun newToken(): String = (1..8).map { "0123456789abcdefghijklmnopqrstuvwxyz"[random.nextInt(36)] }.joinToString("")

    companion object {
        /**
         * Retoma en este proceso la partida de [snapshot] (guardada por otro que murió): queda en
         * reconexión, anunciando o buscando al otro en el mismo transporte de siempre, durante
         * [remainingMs]; al reconectar se reenvía lo que el otro no confirmó.
         */
        fun resume(
            transport: Transport,
            scope: CoroutineScope,
            snapshot: SessionSnapshot,
            remainingMs: Long,
            random: Random = Random.Default,
            timing: Timing = Timing(),
            protocolVersion: Int = PROTOCOL_VERSION,
        ): NearbySession = NearbySession(transport, scope, snapshot.myName, random, timing, protocolVersion).also {
            it.restore(snapshot, remainingMs)
            it.flush()
        }
    }
}
