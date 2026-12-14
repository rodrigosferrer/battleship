package com.battleship.engine.ai

import com.battleship.engine.BoardSize
import com.battleship.engine.Coordinate
import com.battleship.engine.EngineResult
import com.battleship.engine.Fleet
import com.battleship.engine.FleetLayout
import com.battleship.engine.GameConfig
import com.battleship.engine.GameState
import com.battleship.engine.Player
import com.battleship.engine.ScanRecord
import com.battleship.engine.Special
import com.battleship.engine.ShipPlacement
import com.battleship.engine.ShotRecord
import com.battleship.engine.ShotResult
import java.io.File
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.random.Random

/** Tiros y rondas que tardó una estrategia en hundir toda la flota. */
data class SoloGame(val shots: Int, val rounds: Int)

data class Summary(val mean: Double, val median: Double, val p90: Int) {
    companion object {
        fun of(values: List<Int>): Summary {
            val sorted = values.sorted()
            val n = sorted.size
            val median = if (n % 2 == 1) sorted[n / 2].toDouble() else (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
            val p90 = sorted[((n * 9 + 9) / 10 - 1).coerceIn(0, n - 1)]
            return Summary(values.average(), median, p90)
        }
    }
}

data class SoloStats(val spec: StrategySpec, val games: Int, val shots: Summary, val rounds: Summary)

/** Victorias de cada lado en una serie de duelos; cada lado empieza la mitad de las partidas. */
data class DuelStats(val a: StrategySpec, val b: StrategySpec, val games: Int, val winsA: Int) {
    val winsB: Int get() = games - winsA
    val percentA: Double get() = winsA * 100.0 / games
}

/** Lo que se observa de cada turno de un duelo, para las pruebas. */
fun interface TurnObserver {
    fun onTurn(before: GameState, shooter: Player, shots: List<Coordinate>)
}

/**
 * Simulador de estrategias. Partidas en solitario: una estrategia contra una flota al azar hasta
 * hundirla. Duelos: dos estrategias disparándose entre sí sobre un [GameState] real, con cada
 * salva validada por [GameState.validateSalvo].
 */
object Simulator {
    private fun mixSeed(vararg parts: Long): Long = parts.fold(0x5DEECE66DL) { acc, p -> Brain.mix(acc xor p, 7) }

    /** La flota número [game] de la serie [seed] para [config]: la misma para todas las estrategias. */
    fun fleet(config: GameConfig, seed: Long, game: Int): Fleet {
        val layout = FleetLayout.random(config, Random(mixSeed(seed, game.toLong(), configCode(config).toLong(), 1)))
        return (layout.toFleet() as EngineResult.Ok).value
    }

    private fun configCode(c: GameConfig): Int =
        (if (c.repeatTurnOnHit) 4 else 0) + (if (c.shipsCanTouch) 2 else 0) + (if (c.salvo) 1 else 0)

    /**
     * Una partida en solitario: la estrategia dispara sin que nadie le conteste, así que con
     * salvas tira siempre cinco (o lo que quede sin disparar). «Repetir turno» no cambia nada acá.
     * Con tiros especiales, la bomba cuenta sus celdas como tiros y el sonar ocupa una ronda sin tiros.
     */
    fun playSolo(spec: StrategySpec, config: GameConfig, fleet: Fleet, seed: Long): SoloGame {
        val brain = Brain(spec.normalizedFor(config), seed, config.boardSize)
        val records = ArrayList<ShotRecord>()
        val sunk = ArrayList<ShipPlacement>()
        val shot = HashSet<Coordinate>()
        val hits = HashSet<Coordinate>()
        val scans = ArrayList<ScanRecord>()
        val left = if (config.specialShots) Special.entries.toMutableList() else mutableListOf()
        var rounds = 0
        val fleetSize = config.boardSize.fleet.size
        while (sunk.size < fleetSize) {
            val allowed = minOf(if (config.salvo) fleetSize else 1, config.boardSize.area - records.size)
            val knowledge = Knowledge.of(config, records, sunk, allowed, scans, left.toList())
            val special = brain.special(knowledge, rounds)
            val targets = special?.cells(config.boardSize)?.filter { it !in shot }
            check(special == null || (special.kind in left && targets!!.isNotEmpty())) { "$spec eligió un especial inválido: $special" }
            if (special != null) left -= special.kind
            if (special?.kind == Special.SONAR) {
                scans += targets!!.map { ScanRecord(it, fleet.shipAt(it) != null) }
                rounds++
                continue
            }
            val shots = targets ?: brain.choose(knowledge, rounds)
            check(special != null || (shots.size == allowed && shots.toSet().size == allowed && shots.none { it in shot })) {
                "$spec eligió tiros inválidos: $shots"
            }
            for (target in shots) {
                shot += target
                val ship = fleet.shipAt(target)
                val result = when {
                    ship == null -> ShotResult.Miss
                    else -> {
                        hits += target
                        if (ship.cells.all { it in hits }) ShotResult.Sunk(ship).also { sunk += ship } else ShotResult.Hit
                    }
                }
                records += ShotRecord(target, result)
            }
            rounds++
        }
        return SoloGame(records.size, rounds)
    }

    fun solo(spec: StrategySpec, config: GameConfig, games: Int, seed: Long, fleets: List<Fleet>? = null): SoloStats {
        val results = (0 until games).map { g ->
            playSolo(spec, config, fleets?.get(g) ?: fleet(config, seed, g), mixSeed(seed, g.toLong(), 2))
        }
        return SoloStats(spec.normalizedFor(config), games, Summary.of(results.map { it.shots }), Summary.of(results.map { it.rounds }))
    }

    /**
     * Un duelo: [a] es el jugador uno y [b] el dos, cada uno con una flota al azar. Lanza un error
     * si alguna estrategia elige una salva que [GameState.validateSalvo] rechaza. Devuelve el ganador.
     */
    fun playDuel(
        a: StrategySpec,
        b: StrategySpec,
        config: GameConfig,
        seed: Long,
        aStarts: Boolean,
        observer: TurnObserver? = null,
    ): Player {
        val random = Random(seed)
        val fleetOne = (FleetLayout.random(config, random).toFleet() as EngineResult.Ok).value
        val fleetTwo = (FleetLayout.random(config, random).toFleet() as EngineResult.Ok).value
        val brains = mapOf(
            Player.ONE to Brain(a.normalizedFor(config), mixSeed(seed, 11), config.boardSize),
            Player.TWO to Brain(b.normalizedFor(config), mixSeed(seed, 22), config.boardSize),
        )
        var state = (GameState.start(config, fleetOne, fleetTwo, if (aStarts) Player.ONE else Player.TWO) as EngineResult.Ok).value
        while (!state.isOver) {
            val shooter = state.currentPlayer!!
            val brain = brains.getValue(shooter)
            val knowledge = Knowledge.of(state, shooter)
            val salvo = when (val special = brain.special(knowledge, state.history.size)) {
                null -> state.validateSalvo(shooter, brain.choose(knowledge, state.history.size))
                else -> state.validateSpecial(shooter, special)
            }
            val valid = salvo.getOrNull() ?: error("${brain.spec}: salva rechazada ${salvo.errorOrNull()}")
            observer?.onTurn(state, shooter, valid.shots)
            state = (state.resolve(valid) as EngineResult.Ok).value.state
        }
        return state.winner!!
    }

    /**
     * Las partidas van de a pares con las mismas flotas, semillas y jugador inicial, pero con los
     * lados intercambiados: así la suerte de las flotas y la ventaja de empezar se reparten igual.
     */
    fun duel(a: StrategySpec, b: StrategySpec, config: GameConfig, games: Int, seed: Long): DuelStats {
        val wins = (0 until games).count { g ->
            val pairSeed = mixSeed(seed, (g / 2).toLong(), 3)
            if (g % 2 == 0) playDuel(a, b, config, pairSeed, aStarts = true) == Player.ONE
            else playDuel(b, a, config, pairSeed, aStarts = true) == Player.TWO
        }
        return DuelStats(a.normalizedFor(config), b.normalizedFor(config), games, wins)
    }
}

// ---------------------------------------------------------------------------------------------
// Línea de comandos: ./gradlew :engine:simulate --args="..."
// ---------------------------------------------------------------------------------------------

private const val USAGE = """
Uso: ./gradlew :engine:simulate --args="<modo> [opciones]"

  solo   --strategy <id>[,<id>…] [--config <variantes>] [--size <tamaño>] [--games 1000] [--seed 1]
  duel   --a <id> --b <id>       [--config <variantes>] [--size <tamaño>] [--games 500]  [--seed 1]
  levels [--size <tamaño>] [--config especiales] [--games 1000] [--duels 500] [--seed 1]
  table  [--out docs/simulaciones.md] [--games 1000] [--duels 500] [--seed 1]

Estrategia: busqueda/persecucion/momento/reparto, por ejemplo densidad/densidad/enseguida/max-prob,
o un nivel: nivel:facil, nivel:normal, nivel:dificil, nivel:extremo.
  búsqueda:    azar, damero, barrido, densidad, densidad-espaciada
  persecución: sin-persecucion, vecinas, densidad
  momento:     enseguida, tras-tres
  reparto:     todo-perseguir, mitad, max-prob (solo con salvas)
Variantes: clasicas, o una combinación con + de repetir, pegados, salvas, especiales (ej.
repetir+salvas), o todas. Tamaño: chico (8×8), clasico (10×10, por defecto) o grande (12×12).
«levels» muestra solo los niveles en las ocho combinaciones, en solitario y en duelos; con
--config especiales, con tiros especiales.
"""

fun main(args: Array<String>) {
    Locale.setDefault(Locale.ROOT)
    val mode = args.firstOrNull() ?: run { println(USAGE); return }
    val options = args.drop(1).chunked(2).associate { it[0].removePrefix("--") to it.getOrElse(1) { "" } }
    val seed = options["seed"]?.toLong() ?: 1L
    val size = parseSize(options["size"] ?: "clasico")
    val configs = parseConfigs(options["config"] ?: "clasicas").map { it.copy(boardSize = size) }
    when (mode) {
        "solo" -> {
            val games = options["games"]?.toInt() ?: 1000
            val ids = (options["strategy"] ?: error("falta --strategy")).split(",")
            for (config in configs) {
                println("## ${configLabel(config)} — $games partidas en solitario, semilla $seed")
                println(soloHeader(config))
                for (id in ids) println(soloRow(Simulator.solo(parseStrategy(id, config), config, games, seed), config))
            }
        }
        "duel" -> {
            val games = options["games"]?.toInt() ?: 500
            for (config in configs) {
                val a = parseStrategy(options["a"] ?: error("falta --a"), config)
                val b = parseStrategy(options["b"] ?: error("falta --b"), config)
                val d = Simulator.duel(a, b, config, games, seed)
                println("${configLabel(config)}: ${d.a} ${d.winsA} – ${d.winsB} ${d.b} (${pct(d.percentA)} para ${d.a})")
            }
        }
        "levels" -> {
            val table = Table(options["games"]?.toInt() ?: 1000, options["duels"]?.toInt() ?: 500, seed)
            println(table.levels(size, configs.first().specialShots))
        }
        "table" -> {
            val out = File(options["out"] ?: "docs/simulaciones.md")
            val text = Table(options["games"]?.toInt() ?: 1000, options["duels"]?.toInt() ?: 500, seed).render()
            out.parentFile?.mkdirs()
            out.writeText(text)
            println("Tabla escrita en ${out.path}")
        }
        else -> println(USAGE)
    }
}

private fun parseConfigs(text: String): List<GameConfig> = when (text) {
    "todas" -> GameConfig.ALL
    "clasicas" -> listOf(GameConfig.CLASSIC)
    else -> {
        val parts = text.split("+").map { it.trim() }
        parts.forEach { require(it in setOf("repetir", "pegados", "salvas", "especiales")) { "variante desconocida: $it" } }
        listOf(
            GameConfig(
                repeatTurnOnHit = "repetir" in parts,
                shipsCanTouch = "pegados" in parts,
                salvo = "salvas" in parts,
                specialShots = "especiales" in parts,
            ),
        )
    }
}

private val SIZE_IDS = mapOf("chico" to BoardSize.SMALL, "clasico" to BoardSize.CLASSIC, "grande" to BoardSize.LARGE)

private fun parseSize(text: String): BoardSize = SIZE_IDS[text] ?: error("tamaño desconocido: $text")

internal fun sizeLabel(size: BoardSize): String = when (size) {
    BoardSize.SMALL -> "Chico 8×8"
    BoardSize.CLASSIC -> "Clásico 10×10"
    BoardSize.LARGE -> "Grande 12×12"
}

private val LEVEL_IDS = mapOf("facil" to Difficulty.EASY, "normal" to Difficulty.NORMAL, "dificil" to Difficulty.HARD, "extremo" to Difficulty.EXTREME)

private fun parseStrategy(id: String, config: GameConfig): StrategySpec =
    if (id.startsWith("nivel:")) (LEVEL_IDS[id.removePrefix("nivel:")] ?: error("nivel desconocido: $id")).strategy(config)
    else StrategySpec.parse(id) ?: error("estrategia desconocida: $id")

internal fun configLabel(c: GameConfig): String = listOfNotNull(
    "repetir turno".takeIf { c.repeatTurnOnHit },
    "barcos pegados".takeIf { c.shipsCanTouch },
    "salvas".takeIf { c.salvo },
    "tiros especiales".takeIf { c.specialShots },
).joinToString(" + ").ifEmpty { "clásicas" }

private val Difficulty.label: String
    get() = when (this) {
        Difficulty.EASY -> "Fácil"
        Difficulty.NORMAL -> "Normal"
        Difficulty.HARD -> "Difícil"
        Difficulty.EXTREME -> "Extremo"
    }

private fun f1(x: Double) = String.format("%.1f", x)
private fun pct(x: Double) = String.format("%.1f %%", x)

private fun levelHeader(config: GameConfig): String =
    soloHeader(config).replaceFirst("| Estrategia |", "| Nivel | Estrategia |").replaceFirst("|---|", "|---|---|")

private fun soloHeader(config: GameConfig): String =
    if (config.salvo) "| Estrategia | Rondas prom. | Rondas mediana | Rondas p90 | Tiros prom. | Tiros mediana | Tiros p90 |\n|---|---:|---:|---:|---:|---:|---:|"
    else "| Estrategia | Tiros prom. | Tiros mediana | Tiros p90 |\n|---|---:|---:|---:|"

private fun soloRow(s: SoloStats, config: GameConfig, mark: String = ""): String =
    if (config.salvo) "| `${s.spec}`$mark | ${f1(s.rounds.mean)} | ${f1(s.rounds.median)} | ${s.rounds.p90} | ${f1(s.shots.mean)} | ${f1(s.shots.median)} | ${s.shots.p90} |"
    else "| `${s.spec}`$mark | ${f1(s.shots.mean)} | ${f1(s.shots.median)} | ${s.shots.p90} |"

/** Clave para ordenar: con salvas importan las rondas; sin salvas, los tiros. */
private fun SoloStats.key(config: GameConfig): Double =
    if (config.salvo) rounds.mean * 1000 + shots.mean else shots.mean

private class Table(val games: Int, val duels: Int, val seed: Long) {
    private val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors()) { Thread(it).apply { isDaemon = true } }

    private fun <T> parallel(tasks: List<() -> T>): List<T> = pool.invokeAll(tasks.map { Callable(it) }).map { it.get() }

    fun render(): String = try {
        build() + BoardSize.entries.joinToString("") { levels(it) } + BoardSize.entries.joinToString("") { levels(it, specials = true) }
    } finally { pool.shutdown() }

    /**
     * Los cuatro niveles en las ocho combinaciones de un tamaño: tiros promedio en solitario (cada
     * nivel debe necesitar menos que el anterior) y duelos entre niveles vecinos. Con [specials],
     * las mismas combinaciones con tiros especiales.
     */
    fun levels(size: BoardSize, specials: Boolean = false): String {
        val configs = GameConfig.ALL.map { it.copy(boardSize = size, specialShots = specials) }
        val solo = configs.associateWith { config ->
            val fleets = (0 until games).map { g -> Simulator.fleet(config, seed, g) }
            parallel(Difficulty.entries.map { level -> { Simulator.solo(level.strategy(config), config, games, seed, fleets) } })
        }
        val pairs = listOf(Difficulty.NORMAL to Difficulty.EASY, Difficulty.HARD to Difficulty.NORMAL, Difficulty.EXTREME to Difficulty.HARD)
        val duelsOf = configs.associateWith { config ->
            parallel(pairs.map { (hi, lo) -> { Simulator.duel(hi.strategy(config), lo.strategy(config), config, duels, seed) } })
        }
        val sb = StringBuilder()
        sb.appendLine("## Niveles en el tablero ${sizeLabel(size)}${if (specials) " con tiros especiales" else ""}")
        sb.appendLine()
        if (specials) {
            sb.appendLine("Cada jugador tiene un sonar y una bomba en cruz. Cada celda de la bomba cuenta como un tiro; el sonar ocupa el turno sin tiros. Fácil los usa en momentos al azar; los demás, la bomba para perseguir y el sonar para buscar cuando el turno vale pocos tiros.")
            sb.appendLine()
        }
        sb.appendLine("Flota: ${size.fleet.joinToString(", ") { "${it.name.lowercase()} (${it.length})" }}. Tiros promedio para hundir toda la flota en solitario ($games partidas, las mismas flotas para los cuatro niveles) y porcentaje de victorias del nivel más alto en duelos entre niveles vecinos ($duels partidas). ✅ si los tiros promedio bajan de nivel en nivel.")
        sb.appendLine()
        sb.appendLine("| Variantes | Fácil | Normal | Difícil | Extremo | Orden | Normal vs Fácil | Difícil vs Normal | Extremo vs Difícil |")
        sb.appendLine("|---|---:|---:|---:|---:|:-:|---:|---:|---:|")
        for (config in configs) {
            val means = solo.getValue(config).map { it.shots.mean }
            val ok = means.zipWithNext().all { (a, b) -> b < a }
            val duelCells = duelsOf.getValue(config).joinToString(" | ") { d -> pct(d.percentA) + if (d.winsA * 2 > d.games) "" else " ⚠️" }
            sb.appendLine("| ${configLabel(config.copy(specialShots = false))} | ${means.joinToString(" | ") { f1(it) }} | ${if (ok) "✅" else "⚠️"} | $duelCells |")
        }
        sb.appendLine()
        sb.appendLine("| Variantes | Fácil | Normal | Difícil | Extremo |")
        sb.appendLine("|---|---|---|---|---|")
        for (config in configs) sb.appendLine("| ${configLabel(config.copy(specialShots = false))} | ${Difficulty.entries.joinToString(" | ") { "`${it.strategy(config)}`" }} |")
        sb.appendLine()
        return sb.toString()
    }

    private fun build(): String {
        val started = System.currentTimeMillis()
        // En solitario «repetir turno» no cambia nada: se simula una vez por (pegados, salvas) y se usa en las dos.
        val soloConfigs = GameConfig.ALL.filter { !it.repeatTurnOnHit }
        val fleets = soloConfigs.associateWith { config -> parallel((0 until games).map { g -> { Simulator.fleet(config, seed, g) } }) }
        val solo: Map<GameConfig, List<SoloStats>> = soloConfigs.associateWith { config ->
            parallel(StrategySpec.candidates(config).map { spec -> { Simulator.solo(spec, config, games, seed, fleets.getValue(config)) } })
                .sortedBy { it.key(config) }
        }
        fun soloFor(config: GameConfig) = solo.getValue(config.copy(repeatTurnOnHit = false))
        fun statsOf(config: GameConfig, spec: StrategySpec) = soloFor(config).first { it.spec == spec.normalizedFor(config) }

        val sb = StringBuilder()
        sb.appendLine("# Simulaciones de estrategias de la computadora")
        sb.appendLine()
        sb.appendLine("Generado con `./gradlew :engine:simulate --args=\"table --out docs/simulaciones.md --games $games --duels $duels --seed $seed\"`.")
        sb.appendLine("Con la misma semilla el resultado es idéntico. Para probar otra semilla o más partidas, cambiar `--seed` o `--games`.")
        sb.appendLine()
        sb.appendLine("## Cómo leer la tabla")
        sb.appendLine()
        sb.appendLine("Cada estrategia es `búsqueda/persecución/momento/reparto`:")
        sb.appendLine()
        sb.appendLine("- **Búsqueda**: `azar`; `damero` según el barco más chico que queda; `barrido` (el método de la persona: rectángulos de saltos 3+1 en espiral corridos 2 en diagonal, saltando huecos donde no cabe el barco más chico); `densidad` de probabilidad; `densidad-espaciada` (densidad, pero primero en un damero del barco más largo que queda).")
        sb.appendLine("- **Persecución**: `sin-persecucion`; `vecinas` (alrededor del impacto, siguiendo la línea con dos impactos alineados); `densidad` (colocaciones que cubren los impactos).")
        sb.appendLine("- **Momento**: `enseguida` hunde lo tocado apenas lo encuentra; `tras-tres` sigue buscando hasta haber encontrado tres barcos.")
        sb.appendLine("- **Reparto** (solo con salvas y persecución): `todo-perseguir`, `mitad` (como mucho la mitad de la salva a perseguir) o `max-prob` (las celdas que más probabilidad suman; solo con búsqueda y persecución por densidad).")
        sb.appendLine()
        sb.appendLine("Sin persecución, el momento y el reparto no aplican; sin salvas, el reparto no aplica. «Partidas en solitario»: una estrategia contra una flota al azar, $games partidas, todas las estrategias contra las mismas flotas; con salvas tira siempre 5 por ronda porque nadie le hunde barcos. «Repetir turno» no cambia el resultado en solitario (solo cambia de quién es el turno), por eso las tablas en solitario con y sin esa variante son las mismas; se diferencia en los duelos. Duelos: $duels partidas, de a pares con las mismas flotas y los lados intercambiados, así cada lado empieza la mitad y juega con cada flota.")
        sb.appendLine()

        // Propuesta de Extremo por combinación: mejor en solitario; donde cuenta el ritmo, liga de duelos entre las tres mejores.
        val leagues = GameConfig.ALL.filter { it.salvo || it.repeatTurnOnHit }.associateWith { config ->
            val top = soloFor(config).take(3).map { it.spec }
            val pairs = top.indices.flatMap { i -> (i + 1 until top.size).map { j -> top[i] to top[j] } }
            parallel(pairs.map { (a, b) -> { Simulator.duel(a, b, config, duels, seed) } })
        }
        val proposal = GameConfig.ALL.associateWith { config ->
            val league = leagues[config]
            if (league == null) soloFor(config).first().spec
            else {
                val wins = mutableMapOf<StrategySpec, Int>()
                for (d in league) { wins.merge(d.a, d.winsA, Int::plus); wins.merge(d.b, d.winsB, Int::plus) }
                val order = soloFor(config).map { it.spec }
                wins.entries.maxWith(compareBy<Map.Entry<StrategySpec, Int>> { it.value }.thenBy { -order.indexOf(it.key) }).key
            }
        }

        val levelDuels = GameConfig.ALL.associateWith { config ->
            val pairs = listOf(Difficulty.NORMAL to Difficulty.EASY, Difficulty.HARD to Difficulty.NORMAL, Difficulty.EXTREME to Difficulty.HARD)
            parallel(pairs.map { (hi, lo) -> { hi to Simulator.duel(hi.strategy(config), lo.strategy(config), config, duels, seed) } })
        }

        val bestVsHard = GameConfig.ALL.zip(parallel(GameConfig.ALL.map { config ->
            { Simulator.duel(proposal.getValue(config), Difficulty.HARD.strategy(config), config, duels, seed) }
        })).toMap()

        sb.appendLine("## Resumen: niveles")
        sb.appendLine()
        sb.appendLine("Estrategia asignada a cada nivel en el código (`Difficulty.strategy`). La última columna es solo una referencia: la que menos tiros necesita en solitario en cada combinación, que no siempre es la que mejor duela.")
        sb.appendLine()
        sb.appendLine("| Variantes | Fácil | Normal | Difícil | Extremo | Referencia: mejor en solitario |")
        sb.appendLine("|---|---|---|---|---|---|")
        for (config in GameConfig.ALL) {
            val levels = Difficulty.entries.joinToString(" | ") { "`${it.strategy(config)}`" }
            sb.appendLine("| ${configLabel(config)} | $levels | `${proposal.getValue(config)}` |")
        }
        sb.appendLine()
        sb.appendLine("### Tiros promedio por nivel, reglas clásicas ($games partidas en solitario)")
        sb.appendLine()
        sb.appendLine(levelHeader(GameConfig.CLASSIC))
        val classicMeans = Difficulty.entries.map { level ->
            val s = statsOf(GameConfig.CLASSIC, level.strategy(GameConfig.CLASSIC))
            sb.appendLine(soloRow(s, GameConfig.CLASSIC).replaceFirst("| ", "| ${level.label} | "))
            s.shots.mean
        }
        val monotone = classicMeans.zipWithNext().all { (a, b) -> b < a }
        sb.appendLine()
        sb.appendLine(if (monotone) "Los tiros promedio bajan de nivel en nivel. ✅" else "⚠️ Los tiros promedio **no** bajan de nivel en nivel.")
        sb.appendLine()
        sb.appendLine("### Duelos entre niveles vecinos ($duels partidas)")
        sb.appendLine()
        sb.appendLine("| Variantes | Normal vs Fácil | Difícil vs Normal | Extremo vs Difícil | Referencia: mejor en solitario vs Difícil |")
        sb.appendLine("|---|---:|---:|---:|---:|")
        fun mark(d: DuelStats) = pct(d.percentA) + if (d.winsA * 2 > d.games) "" else " ⚠️"
        for (config in GameConfig.ALL) {
            val cells = levelDuels.getValue(config).joinToString(" | ") { (_, d) -> mark(d) }
            sb.appendLine("| ${configLabel(config)} | $cells | ${pct(bestVsHard.getValue(config).percentA)} |")
        }
        sb.appendLine()
        sb.appendLine("Porcentaje de victorias del nivel más alto. ⚠️ marca los duelos entre niveles que no superan el 50 %. La columna de referencia no es un nivel y no lleva marca.")
        sb.appendLine()

        for (config in GameConfig.ALL) {
            val rows = soloFor(config)
            val best = rows.first().spec
            sb.appendLine("## ${configLabel(config)}")
            sb.appendLine()
            sb.appendLine("### Todas las estrategias en solitario")
            sb.appendLine()
            sb.appendLine("Ordenadas ${if (config.salvo) "por rondas promedio" else "por tiros promedio"}. ★ la mejor.")
            sb.appendLine()
            sb.appendLine(soloHeader(config))
            for (s in rows) sb.appendLine(soloRow(s, config, if (s.spec == best) " ★" else ""))
            sb.appendLine()

            sb.appendLine("### Hundir enseguida o seguir buscando hasta encontrar tres barcos")
            sb.appendLine()
            val unit = if (config.salvo) "rondas" else "tiros"
            sb.appendLine("| Búsqueda / persecución${if (config.salvo) " / reparto" else ""} | Enseguida ($unit) | Tras tres ($unit) | Diferencia |")
            sb.appendLine("|---|---:|---:|---:|")
            val byNoTiming = rows.filter { it.spec.chase != Chase.NONE }.groupBy { it.spec.copy(timing = SinkTiming.IMMEDIATE) }
            for ((base, group) in byNoTiming.entries.sortedBy { e -> e.value.minOf { it.key(config) } }) {
                val now = group.firstOrNull { it.spec.timing == SinkTiming.IMMEDIATE } ?: continue
                val later = group.firstOrNull { it.spec.timing == SinkTiming.AFTER_THREE } ?: continue
                val a = if (config.salvo) now.rounds.mean else now.shots.mean
                val b = if (config.salvo) later.rounds.mean else later.shots.mean
                val name = listOfNotNull(base.search.id, base.chase.id, base.split.id.takeIf { config.salvo }).joinToString(" / ")
                sb.appendLine("| $name | ${f1(a)} | ${f1(b)} | ${if (b - a >= 0) "+" else ""}${f1(b - a)} |")
            }
            sb.appendLine()

            if (config.salvo) {
                sb.appendLine("### Reparto de la salva entre perseguir y buscar")
                sb.appendLine()
                sb.appendLine("Rondas promedio. `max-prob` solo existe con búsqueda y persecución por densidad (—: no aplica).")
                sb.appendLine()
                sb.appendLine("| Búsqueda / persecución / momento | Todo a perseguir | Mitad | Máx. probabilidad |")
                sb.appendLine("|---|---:|---:|---:|")
                val bySplit = rows.filter { it.spec.chase != Chase.NONE }.groupBy { it.spec.copy(split = SalvoSplit.ALL_CHASE) }
                for ((base, group) in bySplit.entries.sortedBy { e -> e.value.minOf { it.key(config) } }) {
                    fun cell(split: SalvoSplit) = group.firstOrNull { it.spec.split == split }?.let { f1(it.rounds.mean) } ?: "—"
                    sb.appendLine("| ${base.search.id} / ${base.chase.id} / ${base.timing.id} | ${cell(SalvoSplit.ALL_CHASE)} | ${cell(SalvoSplit.HALF)} | ${cell(SalvoSplit.MAX_PROB)} |")
                }
                sb.appendLine()
            }

            leagues[config]?.let { league ->
                sb.appendLine("### Duelos entre las tres mejores en solitario ($duels partidas)")
                sb.appendLine()
                sb.appendLine("| A | B | Victorias A | Victorias B | % A |")
                sb.appendLine("|---|---|---:|---:|---:|")
                for (d in league) sb.appendLine("| `${d.a}` | `${d.b}` | ${d.winsA} | ${d.winsB} | ${pct(d.percentA)} |")
                sb.appendLine()
                sb.appendLine("Mejor en la liga: `${proposal.getValue(config)}`.")
                sb.appendLine()
            }

            sb.appendLine("### Niveles")
            sb.appendLine()
            sb.appendLine(levelHeader(config))
            for (level in Difficulty.entries) {
                sb.appendLine(soloRow(statsOf(config, level.strategy(config)), config).replaceFirst("| ", "| ${level.label} | "))
            }
            sb.appendLine()
            sb.appendLine("| Duelo ($duels partidas) | Victorias del nivel alto |")
            sb.appendLine("|---|---:|")
            for ((hi, d) in levelDuels.getValue(config)) {
                val lo = Difficulty.entries[hi.ordinal - 1]
                sb.appendLine("| ${hi.label} vs ${lo.label} | ${d.winsA} de ${d.games} (${pct(d.percentA)}) |")
            }
            sb.appendLine()
        }
        val seconds = (System.currentTimeMillis() - started) / 1000
        System.err.println("Tabla generada en $seconds s")
        return sb.toString()
    }
}
