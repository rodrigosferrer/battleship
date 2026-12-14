package com.battleship.engine

import kotlin.random.Random
import org.junit.Assert.fail

fun c(label: String): Coordinate = Coordinate.parse(label, BoardSize.LARGE) ?: error("celda inválida $label")

fun <T> EngineResult<T>.ok(): T = when (this) {
    is EngineResult.Ok -> value
    is EngineResult.Err -> { fail("se esperaba Ok y llegó $error"); error("unreachable") }
}

fun EngineResult<*>.err(): GameError = errorOrNull() ?: run { fail("se esperaba un error y llegó $this"); error("unreachable") }

fun ship(type: ShipType, origin: String, orientation: Orientation = Orientation.HORIZONTAL) =
    ShipPlacement(type, c(origin), orientation)

/**
 * Flota válida en cualquier configuración, todos los barcos horizontales desde la columna A:
 * portaaviones A1–E1, acorazado A3–D3, crucero A5–C5, submarino A7–C7, destructor A9–B9.
 * Las columnas F–J quedan siempre vacías.
 */
val STANDARD_SHIPS = listOf(
    ship(ShipType.CARRIER, "A1"),
    ship(ShipType.BATTLESHIP, "A3"),
    ship(ShipType.CRUISER, "A5"),
    ship(ShipType.SUBMARINE, "A7"),
    ship(ShipType.DESTROYER, "A9"),
)

fun standardFleet(config: GameConfig = GameConfig.CLASSIC): Fleet = Fleet.create(config, STANDARD_SHIPS).ok()

/** Las 17 celdas de la flota estándar, barco por barco. */
val STANDARD_SHIP_CELLS: List<Coordinate> = STANDARD_SHIPS.flatMap { it.cells }

/** Celdas de agua de la flota estándar (columnas F–J), por columnas. */
val STANDARD_WATER: List<Coordinate> = (9 downTo 5).flatMap { col -> (0 until BoardSize.CLASSIC.cells).map { Coordinate(it, col) } }

fun localGame(config: GameConfig = GameConfig.CLASSIC, first: Player = Player.ONE): GameState =
    GameState.start(config, standardFleet(config), standardFleet(config), first).ok()

/** Elige tiros válidos al azar para el jugador de turno. */
fun randomSalvo(state: GameState, random: Random): Salvo {
    val shooter = state.currentPlayer!!
    val shot = state.shotsReceived(shooter.opponent).map { it.target }.toSet()
    val free = Coordinate.all.filter { it !in shot }.shuffled(random)
    return Salvo(shooter, free.take(state.shotsAllowed))
}

/** Juega una partida local al azar hasta el final y devuelve cada estado y cada salva. */
fun randomGame(config: GameConfig, seed: Int): Pair<List<GameState>, List<Salvo>> {
    val random = Random(seed)
    var state = GameState.start(
        config,
        FleetLayout.random(config, random).toFleet().ok(),
        FleetLayout.random(config, random).toFleet().ok(),
        if (random.nextBoolean()) Player.ONE else Player.TWO,
    ).ok()
    val states = mutableListOf(state)
    val salvos = mutableListOf<Salvo>()
    while (!state.isOver) {
        val salvo = randomSalvo(state, random)
        state = state.resolve(salvo).ok().state
        salvos += salvo
        states += state
    }
    return states to salvos
}
