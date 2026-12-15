package com.battleship.engine.ai

import com.battleship.engine.Coordinate
import com.battleship.engine.EngineResult
import com.battleship.engine.Fleet
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.GameError
import com.battleship.engine.GameState
import com.battleship.engine.flatMap
import com.battleship.engine.Player
import com.battleship.engine.Salvo
import com.battleship.engine.synchronized
import kotlin.random.Random

/** Niveles de la computadora. Cada uno usa una estrategia, que puede depender de la configuración. */
enum class Difficulty {
    EASY, NORMAL, HARD, EXTREME;

    /** Estrategia de este nivel para [config]. */
    fun strategy(config: GameConfig): StrategySpec = when (this) {
        EASY -> StrategySpec(Search.RANDOM)
        NORMAL -> StrategySpec(Search.RANDOM, Chase.ADJACENT)
        // Barrido de la persona: le saca más ventaja a Normal que el damero (sobre todo con repetir + salvas).
        HARD -> StrategySpec(Search.SWEEP, Chase.ADJACENT)
        EXTREME -> extreme(config)
    }.normalizedFor(config)

    /**
     * Extremo usa la mejor estrategia de las simulaciones en cada combinación (docs/simulaciones.md,
     * elegida por la persona). Sin salvas, densidad hundiendo enseguida; con salvas cambia el
     * momento y el reparto. Excepción: con repetir turno + barcos pegados + salvas, la mejor en
     * solitario (tras-tres/max-prob) perdía el duelo contra Difícil, así que la persona eligió
     * enseguida/max-prob, que sí le gana.
     */
    private fun extreme(config: GameConfig): StrategySpec = when {
        !config.salvo -> StrategySpec(Search.DENSITY, Chase.DENSITY)
        !config.shipsCanTouch -> StrategySpec(Search.DENSITY, Chase.DENSITY, SinkTiming.IMMEDIATE, SalvoSplit.HALF)
        !config.repeatTurnOnHit -> StrategySpec(Search.DENSITY, Chase.DENSITY, SinkTiming.AFTER_THREE, SalvoSplit.ALL_CHASE)
        else -> StrategySpec(Search.DENSITY, Chase.DENSITY, SinkTiming.IMMEDIATE, SalvoSplit.MAX_PROB)
    }
}

/**
 * Rival de la computadora. Es la costura con la app: para un estado de partida y el jugador que
 * representa la computadora, [chooseShots] devuelve los tiros de ese turno.
 *
 * Solo usa lo que un jugador puede ver (lo descubierto del tablero rival, los barcos rivales
 * hundidos, la configuración y [GameState.shotsAllowed]); nunca lee la flota rival, que puede ser
 * null.
 *
 * [seed] fija todo el azar de la partida: el patrón de búsqueda (giro, espejo, desfase del
 * damero) y los desempates de cada turno. Con la misma semilla y el mismo estado elige siempre
 * los mismos tiros. La app debe guardar la semilla junto con la partida para que, al restaurarla,
 * la computadora siga con el mismo patrón; sin semilla explícita se sortea una.
 */
class ComputerPlayer(val level: Difficulty, val seed: Long = Random.nextLong()) {
    private val brains = mutableMapOf<GameConfig, Brain>()

    /** Exactamente [GameState.shotsAllowed] celdas distintas y sin disparar, válidas para [GameState.validateSalvo]. */
    fun chooseShots(state: GameState, me: Player): EngineResult<List<Coordinate>> {
        val current = state.currentPlayer ?: return EngineResult.Err(GameError.GameAlreadyOver)
        if (current != me) return EngineResult.Err(GameError.NotYourTurn(me, current))
        return EngineResult.Ok(brain(state.config).choose(Knowledge.of(state, me), state.history.size))
    }

    /**
     * El turno completo, ya validado: un tiro especial si la computadora decide usarlo (solo con
     * «tiros especiales» encendida) o los tiros de [chooseShots].
     */
    fun chooseTurn(state: GameState, me: Player): EngineResult<Salvo> {
        val special = state.currentPlayer?.takeIf { it == me }?.let {
            brain(state.config).special(Knowledge.of(state, me), state.history.size)
        }
        if (special != null) return state.validateSpecial(me, special)
        return chooseShots(state, me).flatMap { state.validateSalvo(me, it) }
    }

    private fun brain(config: GameConfig): Brain =
        synchronized(brains) { brains.getOrPut(config) { Brain(level.strategy(config), seed, config.boardSize) } }

    /** Flota de la computadora: una colocación válida al azar, la misma que usa el botón de colocar al azar. */
    fun placeFleet(config: GameConfig): Fleet =
        (FleetLayout.random(config, Random(seed)).toFleet() as EngineResult.Ok).value
}
