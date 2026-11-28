package com.battleship.game

import com.battleship.engine.Coordinate
import com.battleship.engine.EngineJson
import com.battleship.engine.EngineResult
import com.battleship.engine.Fleet
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.GameState
import com.battleship.engine.Player
import com.battleship.engine.SalvoReport
import com.battleship.engine.flatMap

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
) {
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
        get() = phase is MatchPhase.Battle && !phase.state.isOver && phase.state.currentPlayer != phase.viewer

    /** Baja la pantalla para pasar el dispositivo: el jugador correcto la tocó. */
    fun reveal(): LocalMatch = when {
        !curtain -> this
        phase is MatchPhase.Battle -> copy(curtain = false, phase = phase.handedOver())
        else -> copy(curtain = false)
    }

    /** Oculta todo hasta que el jugador que tiene que actuar toque la pantalla. */
    fun hide(): LocalMatch = when (phase) {
        is MatchPhase.Finished -> this
        is MatchPhase.Battle ->
            if (phase.state.isOver) finish() else copy(curtain = true, phase = phase.handedOver())
        is MatchPhase.Placing -> copy(curtain = true)
    }

    /** Termina la colocación de [MatchPhase.Placing.player] con [fleet]. */
    fun placed(fleet: Fleet): EngineResult<LocalMatch> {
        val placing = phase as MatchPhase.Placing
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
    fun fire(shots: List<Coordinate>): EngineResult<LocalMatch> {
        val battle = phase as? MatchPhase.Battle ?: return EngineResult.Ok(this)
        return battle.state.fire(battle.viewer, shots).flatMap { move ->
            EngineResult.Ok(copy(phase = MatchPhase.Battle(move.state, battle.viewer, move.report)))
        }
    }

    /** Pasa a la pantalla de fin si la partida terminó. */
    fun finish(): LocalMatch {
        val battle = phase as? MatchPhase.Battle ?: return this
        if (!battle.state.isOver) return this
        return copy(phase = MatchPhase.Finished(battle.state), curtain = false)
    }

    /** Misma configuración y nombres; empieza el que no empezó la partida anterior. */
    fun rematch(): LocalMatch = start(config, names, firstPlayer.opponent)

    companion object {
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
 * pasar el dispositivo queda levantada para el jugador que tiene que actuar. Las partidas terminadas
 * no se guardan.
 */
object LocalMatchCodec {
    private const val VERSION = "1"

    fun encode(match: LocalMatch): Map<String, String>? {
        val base = mapOf(
            "version" to VERSION,
            "name_one" to match.names[0],
            "name_two" to match.names[1],
            "repeat_turn" to match.config.repeatTurnOnHit.toString(),
            "ships_touch" to match.config.shipsCanTouch.toString(),
            "salvo" to match.config.salvo.toString(),
            "first_player" to match.firstPlayer.name,
        )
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
        )
        val first = player(values["first_player"]) ?: return null
        val phase = when (values["phase"]) {
            "placing" -> {
                val player = player(values["placing_player"]) ?: return null
                val fleetOne = values["fleet_one"]?.let { EngineJson.decodeFleet(it, config).getOrNull() ?: return null }
                if (player == Player.TWO && fleetOne == null) return null
                val layout = values["layout"]?.let { EngineJson.decodeLayout(it).getOrNull() }
                    ?.takeIf { it.config == config } ?: FleetLayout.empty(config)
                MatchPhase.Placing(player, layout, fleetOne)
            }
            "battle" -> {
                val state = EngineJson.decodeState(values["state"] ?: return null).getOrNull() ?: return null
                if (state.config != config || state.isOver) return null
                MatchPhase.Battle(state, state.currentPlayer ?: return null, null)
            }
            else -> return null
        }
        return LocalMatch(config, names, first, phase, curtain = true)
    }

    private fun player(value: String?): Player? = Player.entries.firstOrNull { it.name == value }
}
