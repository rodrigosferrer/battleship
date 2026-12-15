package com.battleship.game

import com.battleship.engine.BoardSize
import com.battleship.engine.Coordinate
import com.battleship.engine.EngineJson
import com.battleship.engine.EngineResult
import com.battleship.engine.Fleet
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.GameState
import com.battleship.engine.Move
import com.battleship.engine.Player
import com.battleship.engine.SalvoReport
import com.battleship.engine.SpecialShot
import com.battleship.engine.TurnTimer
import com.battleship.engine.ai.ComputerPlayer
import com.battleship.engine.ai.Difficulty
import com.battleship.engine.flatMap
import kotlin.random.Random
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Rival de la computadora: siempre es [Player.TWO]. La [seed] fija su flota y sus tiros, y se
 * guarda con la partida para que, al restaurarla, siga jugando igual.
 */
data class ComputerOpponent(val level: Difficulty, val seed: Long) {
    val player: ComputerPlayer get() = ComputerPlayer(level, seed)
}

/**
 * Partida en un solo dispositivo. Lo que se ve en pantalla sale siempre de [viewer] y de [curtain],
 * nunca de `GameState.currentPlayer`: tras un agua el turno ya pasó al rival, pero la pantalla
 * sigue mostrando los tableros del que tiró hasta que el rival toque la pantalla para pasar el
 * dispositivo.
 */
data class LocalMatch(
    val config: GameConfig,
    val names: List<String>,
    val firstPlayer: Player,
    val phase: MatchPhase,
    /** Pantalla para pasar el dispositivo levantada: no se muestra ningún tablero. */
    val curtain: Boolean,
    /**
     * Si no es null, se juega contra la computadora ([Player.TWO]): la persona es siempre
     * [Player.ONE], solo ella coloca y nunca se levanta la pantalla para pasar el dispositivo.
     */
    val computer: ComputerOpponent? = null,
    /** Identificador único de la partida, conservado al guardar/restaurar y renovado en cada revancha. */
    val id: String = newMatchId(),
    /** Si no es null, es la batalla de la campaña (índice en [Campaign.battles]) que se está jugando. */
    val campaignBattle: Int? = null,
) {
    /** Abandonar esta partida ahora cuenta como derrota contra la computadora. */
    val countsAsLossOnAbandon: Boolean
        get() = computer != null && phase is MatchPhase.Battle && !phase.state.isOver

    fun name(player: Player): String = names[player.ordinal]

    /** Jugador cuyos tableros se muestran (o se mostrarán al tocar la pantalla para pasar el dispositivo). */
    val viewer: Player?
        get() = when (phase) {
            is MatchPhase.Placing -> phase.player
            is MatchPhase.Battle -> phase.viewer
            is MatchPhase.Finished -> null
        }

    /** Tras mostrar los resultados de un tiro, el dispositivo tiene que pasar al otro jugador. */
    val needsHandoff: Boolean
        get() = computer == null && phase is MatchPhase.Battle && !phase.state.isOver &&
            phase.state.currentPlayer != phase.viewer

    /** Baja la pantalla para pasar el dispositivo: el jugador correcto la tocó. */
    fun reveal(): LocalMatch = when {
        !curtain -> this
        phase is MatchPhase.Battle -> copy(curtain = false, phase = phase.handedOver())
        else -> copy(curtain = false)
    }

    /** Oculta todo hasta que el jugador que tiene que actuar toque la pantalla. */
    fun hide(): LocalMatch = when {
        computer != null -> finish()
        else -> hideForHandoff()
    }

    private fun hideForHandoff(): LocalMatch = when (phase) {
        is MatchPhase.Finished -> this
        is MatchPhase.Battle ->
            if (phase.state.isOver) finish() else copy(curtain = true, phase = phase.handedOver())
        is MatchPhase.Placing -> copy(curtain = true)
    }

    /** Termina la colocación de [MatchPhase.Placing.player] con [fleet]. */
    fun placed(fleet: Fleet): EngineResult<LocalMatch> {
        val placing = phase as MatchPhase.Placing
        if (computer != null) {
            return GameState.start(config, fleet, computer.player.placeFleet(config), firstPlayer).flatMap { state ->
                EngineResult.Ok(copy(phase = MatchPhase.Battle(state, Player.ONE, null), curtain = false))
            }
        }
        if (placing.player == Player.ONE) {
            return EngineResult.Ok(
                copy(phase = MatchPhase.Placing(Player.TWO, FleetLayout.empty(config), fleet), curtain = true)
            )
        }
        val fleetOne = placing.fleetOne ?: return EngineResult.Ok(this)
        return GameState.start(config, fleetOne, fleet, firstPlayer).flatMap { state ->
            EngineResult.Ok(copy(phase = MatchPhase.Battle(state, firstPlayer, null), curtain = true))
        }
    }

    /** Dispara desde la pantalla del jugador que la está viendo. */
    fun fire(shots: List<Coordinate>): EngineResult<LocalMatch> = play { state, viewer -> state.fire(viewer, shots) }

    /** Usa un tiro especial desde la pantalla del jugador que la está viendo. */
    fun fire(special: SpecialShot): EngineResult<LocalMatch> = play { state, viewer -> state.fire(viewer, special) }

    private fun play(move: (GameState, Player) -> EngineResult<Move>): EngineResult<LocalMatch> {
        val battle = phase as? MatchPhase.Battle ?: return EngineResult.Ok(this)
        return move(battle.state, battle.viewer).flatMap { move ->
            EngineResult.Ok(copy(phase = MatchPhase.Battle(move.state, battle.viewer, move.report)))
        }
    }

    /** Pasa a la pantalla de fin si la partida terminó. */
    fun finish(): LocalMatch {
        val battle = phase as? MatchPhase.Battle ?: return this
        if (!battle.state.isOver) return this
        return copy(phase = MatchPhase.Finished(battle.state), curtain = false)
    }

    /**
     * Juega el turno de la computadora si le toca y el historial todavía tiene [expectedHistory]
     * salvas; si no, devuelve la misma partida. Así, llamarlo de nuevo con el mismo valor (al
     * restaurar, al girar o desde una corrutina repetida) nunca dispara dos veces.
     */
    fun computerTurn(expectedHistory: Int): EngineResult<LocalMatch> {
        val opponent = computer ?: return EngineResult.Ok(this)
        val battle = phase as? MatchPhase.Battle ?: return EngineResult.Ok(this)
        val state = battle.state
        if (state.currentPlayer != Player.TWO || state.history.size != expectedHistory) return EngineResult.Ok(this)
        return opponent.player.chooseTurn(state, Player.TWO).flatMap { salvo -> state.resolve(salvo) }
            .flatMap { move -> EngineResult.Ok(copy(phase = MatchPhase.Battle(move.state, Player.ONE, move.report))) }
    }

    /**
     * Misma configuración y nombres; empieza el que no empezó la partida anterior. Contra la
     * computadora mantiene el nivel con otra semilla, para que su flota cambie.
     */
    fun rematch(seed: Long = Random.nextLong()): LocalMatch = when (computer) {
        null -> start(config, names, firstPlayer.opponent)
        else -> startVsComputer(config, names, computer.level, firstPlayer.opponent, seed)
    }

    companion object {
        /** Partida contra la computadora: [names] son la persona y la computadora, en ese orden. */
        fun startVsComputer(
            config: GameConfig,
            names: List<String>,
            level: Difficulty,
            firstPlayer: Player = Player.ONE,
            seed: Long = Random.nextLong(),
        ) = LocalMatch(
            config = config,
            names = names,
            firstPlayer = firstPlayer,
            phase = MatchPhase.Placing(Player.ONE, FleetLayout.empty(config), null),
            curtain = false,
            computer = ComputerOpponent(level, seed),
        )

        fun start(config: GameConfig, names: List<String>, firstPlayer: Player = Player.ONE) = LocalMatch(
            config = config,
            names = names,
            firstPlayer = firstPlayer,
            phase = MatchPhase.Placing(Player.ONE, FleetLayout.empty(config), null),
            curtain = true,
        )
    }
}

sealed interface MatchPhase {
    /** [player] coloca su flota; [fleetOne] es la del jugador 1 si ya la confirmó. */
    data class Placing(val player: Player, val layout: FleetLayout, val fleetOne: Fleet?) : MatchPhase

    /**
     * Batalla vista por [viewer]. [lastReport] son los resultados recién disparados por [viewer]
     * que todavía se están mostrando; no se guardan.
     */
    data class Battle(val state: GameState, val viewer: Player, val lastReport: SalvoReport?) : MatchPhase {
        internal fun handedOver(): Battle = copy(viewer = state.currentPlayer ?: viewer, lastReport = null)
    }

    data class Finished(val state: GameState) : MatchPhase
}

/**
 * Guarda una partida en curso como pares clave-valor de texto. Al restaurarla la pantalla para
 * pasar el dispositivo queda levantada para el jugador que tiene que actuar, salvo contra la
 * computadora, que no la usa. Las partidas terminadas no se guardan.
 */
object LocalMatchCodec {
    private const val VERSION = "1"

    fun encode(match: LocalMatch): Map<String, String>? {
        val base = mapOf(
            "version" to VERSION,
            "id" to match.id,
            "name_one" to match.names[0],
            "name_two" to match.names[1],
            "repeat_turn" to match.config.repeatTurnOnHit.toString(),
            "ships_touch" to match.config.shipsCanTouch.toString(),
            "salvo" to match.config.salvo.toString(),
            "hide_unfound" to match.config.hideUnfoundShips.toString(),
            "board_size" to match.config.boardSize.name,
            "special_shots" to match.config.specialShots.toString(),
            "turn_timer" to match.config.turnTimer.name,
            "first_player" to match.firstPlayer.name,
        ) + (match.computer?.let { c ->
            mapOf("opponent" to "computer", "level" to c.level.name, "seed" to c.seed.toString())
        } ?: emptyMap()) + (match.campaignBattle?.let { mapOf("campaign" to it.toString()) } ?: emptyMap())
        return when (val phase = match.phase) {
            is MatchPhase.Placing -> base + buildMap {
                put("phase", "placing")
                put("placing_player", phase.player.name)
                put("layout", EngineJson.encodeLayout(phase.layout))
                phase.fleetOne?.let { put("fleet_one", EngineJson.encodeFleet(it)) }
            }
            is MatchPhase.Battle -> base + mapOf("phase" to "battle", "state" to EngineJson.encodeState(phase.state))
            is MatchPhase.Finished -> null
        }
    }

    fun decode(values: Map<String, String>): LocalMatch? {
        if (values["version"] != VERSION) return null
        val names = listOf(values["name_one"] ?: return null, values["name_two"] ?: return null)
        val config = GameConfig(
            repeatTurnOnHit = values["repeat_turn"].toBoolean(),
            shipsCanTouch = values["ships_touch"].toBoolean(),
            salvo = values["salvo"].toBoolean(),
            // Clave nueva sin cambiar VERSION: una partida guardada sin ella queda con la regla apagada.
            hideUnfoundShips = values["hide_unfound"].toBoolean(),
            // Igual que arriba: sin la clave, o con un valor que no se entiende, queda el valor por defecto.
            boardSize = BoardSize.entries.firstOrNull { it.name == values["board_size"] } ?: BoardSize.CLASSIC,
            specialShots = values["special_shots"].toBoolean(),
            turnTimer = TurnTimer.entries.firstOrNull { it.name == values["turn_timer"] } ?: TurnTimer.OFF,
        )
        val first = player(values["first_player"]) ?: return null
        val computer = when (values["opponent"]) {
            null -> null
            "computer" -> ComputerOpponent(
                Difficulty.entries.firstOrNull { it.name == values["level"] } ?: return null,
                values["seed"]?.toLongOrNull() ?: return null,
            )
            else -> return null
        }
        val phase = when (values["phase"]) {
            "placing" -> {
                val player = player(values["placing_player"]) ?: return null
                val fleetOne = values["fleet_one"]?.let { EngineJson.decodeFleet(it, config).getOrNull() ?: return null }
                if (player == Player.TWO && (fleetOne == null || computer != null)) return null
                val layout = values["layout"]?.let { EngineJson.decodeLayout(it).getOrNull() }
                    ?.takeIf { it.config == config } ?: FleetLayout.empty(config)
                MatchPhase.Placing(player, layout, fleetOne)
            }
            "battle" -> {
                val state = EngineJson.decodeState(values["state"] ?: return null).getOrNull() ?: return null
                if (state.config != config || state.isOver) return null
                val viewer = if (computer != null) Player.ONE else state.currentPlayer ?: return null
                MatchPhase.Battle(state, viewer, null)
            }
            else -> return null
        }
        val id = values["id"]?.takeIf { it.isNotBlank() } ?: newMatchId()
        // Clave nueva sin cambiar VERSION: sin ella la partida no es de la campaña.
        val campaign = values["campaign"]?.let { text ->
            text.toIntOrNull()?.takeIf { computer != null && it in Campaign.battles.indices } ?: return null
        }
        return LocalMatch(config, names, first, phase, curtain = computer == null, computer = computer, id = id, campaignBattle = campaign)
    }

    private fun player(value: String?): Player? = Player.entries.firstOrNull { it.name == value }
}

@OptIn(ExperimentalUuidApi::class)
internal fun newMatchId(): String = Uuid.random().toString()
