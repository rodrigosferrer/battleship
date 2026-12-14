package com.battleship.engine.ai

import com.battleship.engine.BoardSize
import com.battleship.engine.Coordinate
import com.battleship.engine.GameConfig
import com.battleship.engine.Special
import com.battleship.engine.SpecialShot
import kotlin.random.Random

/** Cómo busca barcos nuevos. */
enum class Search(val id: String) {
    /** Al azar entre las celdas sin disparar. */
    RANDOM("azar"),

    /** Damero según el barco más chico que le queda al rival: celdas con (fila+columna) mod largo fijo. */
    PARITY("damero"),

    /** El barrido de la persona: rectángulos de saltos 3+1 en espiral, corridos 2 en diagonal. */
    SWEEP("barrido"),

    /** Densidad de probabilidad: la celda que más colocaciones posibles cubren. */
    DENSITY("densidad"),

    /** Densidad, pero primero en un damero del barco más largo que queda (tiros separados). */
    DENSITY_SPACED("densidad-espaciada"),
}

/** Cómo sigue un barco tocado. */
enum class Chase(val id: String) {
    NONE("sin-persecucion"),

    /** Alrededor del impacto; con dos impactos alineados sigue la línea. */
    ADJACENT("vecinas"),

    /** Por densidad de las colocaciones que cubren los impactos. */
    DENSITY("densidad"),
}

/** Cuándo se ocupa de hundir lo tocado. */
enum class SinkTiming(val id: String) {
    IMMEDIATE("enseguida"),

    /** Sigue buscando hasta haber encontrado al menos tres barcos, después hunde los tocados. */
    AFTER_THREE("tras-tres"),
}

/** Con salvas, cómo reparte los tiros de la ronda entre perseguir y buscar. */
enum class SalvoSplit(val id: String) {
    /** Todos a perseguir hasta cubrir los candidatos; el resto a buscar. */
    ALL_CHASE("todo-perseguir"),

    /** Como mucho la mitad (redondeando hacia arriba) a perseguir; el resto a buscar. */
    HALF("mitad"),

    /** El conjunto de celdas que más probabilidad total suma. Solo con búsqueda y persecución por densidad. */
    MAX_PROB("max-prob"),
}

/** Una estrategia candidata: búsqueda × persecución × momento de hundir × reparto de la salva. */
data class StrategySpec(
    val search: Search,
    val chase: Chase = Chase.NONE,
    val timing: SinkTiming = SinkTiming.IMMEDIATE,
    val split: SalvoSplit = SalvoSplit.ALL_CHASE,
) {
    val id: String get() = listOf(search.id, chase.id, timing.id, split.id).joinToString("/")

    override fun toString(): String = id

    /** La misma estrategia sin las partes que no aplican a [config] (momento sin persecución, reparto sin salvas). */
    fun normalizedFor(config: GameConfig): StrategySpec = StrategySpec(
        search,
        chase,
        if (chase == Chase.NONE) SinkTiming.IMMEDIATE else timing,
        if (!config.salvo || chase == Chase.NONE) SalvoSplit.ALL_CHASE else split,
    )

    companion object {
        /** Lee «busqueda/persecucion/momento/reparto»; las partes finales se pueden omitir. */
        fun parse(id: String): StrategySpec? {
            val parts = id.trim().split("/")
            val search = Search.entries.firstOrNull { it.id == parts[0] } ?: return null
            val chase = parts.getOrNull(1)?.let { p -> Chase.entries.firstOrNull { it.id == p } ?: return null } ?: Chase.NONE
            val timing = parts.getOrNull(2)?.let { p -> SinkTiming.entries.firstOrNull { it.id == p } ?: return null } ?: SinkTiming.IMMEDIATE
            val split = parts.getOrNull(3)?.let { p -> SalvoSplit.entries.firstOrNull { it.id == p } ?: return null } ?: SalvoSplit.ALL_CHASE
            return StrategySpec(search, chase, timing, split)
        }

        /** Todas las estrategias candidatas que tienen sentido en [config]. */
        fun candidates(config: GameConfig): List<StrategySpec> = buildList {
            for (search in Search.entries) {
                add(StrategySpec(search))
                for (chase in listOf(Chase.ADJACENT, Chase.DENSITY)) for (timing in SinkTiming.entries) {
                    if (!config.salvo) {
                        add(StrategySpec(search, chase, timing))
                    } else {
                        add(StrategySpec(search, chase, timing, SalvoSplit.ALL_CHASE))
                        add(StrategySpec(search, chase, timing, SalvoSplit.HALF))
                        if (chase == Chase.DENSITY && search.isDensity) add(StrategySpec(search, chase, timing, SalvoSplit.MAX_PROB))
                    }
                }
            }
        }
    }
}

internal val Search.isDensity: Boolean get() = this == Search.DENSITY || this == Search.DENSITY_SPACED

/**
 * Juega una estrategia durante una partida. Todo lo que varía de una partida a otra (giro o
 * espejo del barrido, desfase de los dameros) sale de [seed]; el desempate de cada turno sale de
 * [seed] y el número de turno. Así, con la misma semilla y el mismo estado elige siempre los
 * mismos tiros, y no guarda nada entre turnos.
 */
internal class Brain(val spec: StrategySpec, val seed: Long, size: BoardSize) {
    private val grid = Grid.of(size)
    private val perGame = Random(seed)
    private val symmetry = perGame.nextInt(8)
    private val mirror = perGame.nextBoolean()
    private val offsets = IntArray(6) { if (it < 2) 0 else perGame.nextInt(it) }
    private val sweep: IntArray by lazy { sweepOrder(symmetry, grid) }

    /** El azar puro es la única estrategia que no descarta las vecinas de los hundidos. */
    private val usesExclusion = !(spec.search == Search.RANDOM && spec.chase == Chase.NONE)

    fun choose(k: Knowledge, turn: Int): List<Coordinate> {
        val rng = Random(mix(seed, turn))
        val n = k.shotsAllowed
        val chosen = BooleanArray(grid.cells)
        val out = ArrayList<Int>(n)
        fun take(i: Int) { chosen[i] = true; out += i }

        // Lo que vio el sonar es barco seguro: primero eso, en cualquier nivel.
        for (i in (0 until grid.cells).filter { k.detected[it] }.shuffled(rng)) { if (out.size >= n) break; take(i) }

        val hasHits = k.unresolvedHits.isNotEmpty()
        val chaseNow = spec.chase != Chase.NONE && hasHits && (
            spec.timing == SinkTiming.IMMEDIATE || k.foundShips >= 3 || k.clusters.size >= k.remaining.size
            )

        if (spec.split == SalvoSplit.MAX_PROB && k.config.salvo) {
            while (out.size < n) {
                val maps = Density.maps(k, chosen)
                val pick = (if (chaseNow) bestOf(maps.prob, k, chosen, rng) else null)
                    ?: searchPick(k, chosen, rng)
                    ?: (if (hasHits) bestOf(maps.prob, k, chosen, rng) else null)
                    ?: break
                take(pick)
            }
        } else {
            val quota = when {
                !chaseNow -> 0
                k.config.salvo && spec.split == SalvoSplit.HALF -> (n + 1) / 2
                else -> n
            }
            while (out.size < quota) take(chasePick(k, chosen, rng) ?: break)
            while (out.size < n) take(searchPick(k, chosen, rng) ?: break)
            if (spec.chase != Chase.NONE && hasHits) while (out.size < n) take(chasePick(k, chosen, rng) ?: break)
        }
        // Relleno garantizado: celdas sin disparar fuera de las prohibidas, y si no alcanza, cualquiera.
        if (out.size < n) {
            val free = (0 until grid.cells).filter { !k.shot[it] && !chosen[it] && !k.excluded[it] }.shuffled(rng)
            for (i in free) { if (out.size >= n) break; take(i) }
        }
        if (out.size < n) {
            val free = (0 until grid.cells).filter { !k.shot[it] && !chosen[it] }.shuffled(rng)
            for (i in free) { if (out.size >= n) break; take(i) }
        }
        return out.map { grid.cellAt(it) }
    }

    /**
     * El tiro especial de este turno, o null para disparar normal. Fácil lo usa en momentos al
     * azar y en cualquier lugar. Los demás: la bomba para perseguir, centrada donde más celdas
     * prometedoras alcanza, si cubre más celdas que la salva; el sonar para buscar, solo cuando el
     * turno vale pocos tiros, centrado donde su búsqueda espera más barcos.
     */
    fun special(k: Knowledge, turn: Int): SpecialShot? {
        if (k.specialsLeft.isEmpty()) return null
        val rng = Random(mix(seed xor SPECIAL_SALT, turn))
        val open = (0 until grid.cells).filter { !k.shot[it] }
        if (!usesExclusion) {
            if (rng.nextInt(EASY_SPECIAL_ODDS) != 0) return null
            val centre = open.randomOrNull(rng) ?: return null
            return SpecialShot(k.specialsLeft.random(rng), grid.cellAt(centre))
        }
        val none = BooleanArray(grid.cells)
        fun targets(kind: Special, centre: Int) =
            SpecialShot(kind, grid.cellAt(centre)).cells(grid.size).map { grid.indexOf(it) }.filter { !k.shot[it] }
        fun best(kind: Special, value: (Int) -> Double): Pair<Int, Double>? = (0 until grid.cells)
            .map { c -> c to targets(kind, c).sumOf { if (k.excluded[it]) 0.0 else value(it) } }
            .filter { it.second > 0.0 }
            .shuffled(rng).maxByOrNull { it.second }

        val chasing = k.unresolvedHits.isNotEmpty() || k.detected.any { it }
        if (chasing && Special.BOMB in k.specialsLeft) {
            val value: (Int) -> Double = when (spec.chase) {
                // Relativo a la celda más prometedora, para que valga como en «vecinas»: 1 la mejor.
                Chase.DENSITY -> Density.maps(k).target.let { map ->
                    val top = map.max().takeIf { it > 0.0 } ?: 1.0
                    { i -> if (k.detected[i]) 1.0 else map[i] / top }
                }
                else -> adjacentCandidates(k, none, rng).toSet().let { near -> { i -> if (k.detected[i] || i in near) 1.0 else 0.0 } }
            }
            val (centre, score) = best(Special.BOMB, value) ?: return null
            if (score >= BOMB_MIN_SCORE && targets(Special.BOMB, centre).size > k.shotsAllowed) return SpecialShot(Special.BOMB, grid.cellAt(centre))
        }
        if (!chasing && Special.SONAR in k.specialsLeft && k.shotsAllowed <= SONAR_MAX_SHOTS) {
            val value: (Int) -> Double = when {
                spec.search.isDensity -> Density.maps(k).search.let { map -> { i -> map[i] } }
                else -> { i -> if (k.fits(i, k.minLength)) 1.0 else 0.0 }
            }
            val (centre, _) = best(Special.SONAR, value) ?: return null
            return SpecialShot(Special.SONAR, grid.cellAt(centre))
        }
        return null
    }

    private fun eligible(k: Knowledge, chosen: BooleanArray, i: Int): Boolean =
        !k.shot[i] && !chosen[i] && (!usesExclusion || !k.excluded[i])

    private fun lattice(i: Int, length: Int): Boolean {
        val c = if (mirror) grid.side - 1 - grid.colOf(i) else grid.colOf(i)
        return (grid.rowOf(i) + c) % length == offsets[length]
    }

    private fun searchPick(k: Knowledge, chosen: BooleanArray, rng: Random): Int? = when (spec.search) {
        Search.RANDOM -> (0 until grid.cells).filter { eligible(k, chosen, it) }.randomOrNull(rng)

        Search.PARITY -> {
            val open = (0 until grid.cells).filter { eligible(k, chosen, it) && k.fits(it, k.minLength) }
            open.filter { lattice(it, k.minLength) }.randomOrNull(rng) ?: open.randomOrNull(rng)
        }

        Search.SWEEP -> sweep.firstOrNull { eligible(k, chosen, it) && k.fits(it, k.minLength) }

        Search.DENSITY -> bestOf(Density.maps(k, chosen).search, k, chosen, rng)

        Search.DENSITY_SPACED -> {
            val map = Density.maps(k, chosen).search
            bestOf(map, k, chosen, rng) { lattice(it, k.maxLength) }
                ?: bestOf(map, k, chosen, rng) { lattice(it, k.minLength) }
                ?: bestOf(map, k, chosen, rng)
        }
    }

    private fun chasePick(k: Knowledge, chosen: BooleanArray, rng: Random): Int? = when (spec.chase) {
        Chase.NONE -> null
        Chase.DENSITY -> bestOf(Density.maps(k, chosen).target, k, chosen, rng)
        Chase.ADJACENT -> adjacentCandidates(k, chosen, rng).firstOrNull()
    }

    /**
     * Candidatas alrededor de los impactos, en orden de prioridad: los extremos de las líneas de
     * dos o más impactos, después las vecinas de impactos sueltos o de grupos que no forman línea,
     * y por último las vecinas perpendiculares de las líneas (cuando los barcos se pueden tocar,
     * dos impactos alineados pueden ser de barcos distintos).
     */
    private fun adjacentCandidates(k: Knowledge, chosen: BooleanArray, rng: Random): List<Int> {
        val ends = mutableListOf<Int>()
        val around = mutableListOf<Int>()
        val sides = mutableListOf<Int>()
        for (cluster in k.clusters) {
            val rows = cluster.map { grid.rowOf(it) }.toSet()
            val cols = cluster.map { grid.colOf(it) }.toSet()
            val linear = cluster.size >= 2 && (rows.size == 1 || cols.size == 1)
            if (linear) {
                val first = cluster.first()
                val last = cluster.last()
                if (rows.size == 1) {
                    if (grid.colOf(first) > 0) ends += first - 1
                    if (grid.colOf(last) < grid.side - 1) ends += last + 1
                } else {
                    if (grid.rowOf(first) > 0) ends += first - grid.side
                    if (grid.rowOf(last) < grid.side - 1) ends += last + grid.side
                }
                for (h in cluster) sides += grid.orthogonal(h)
            } else {
                for (h in cluster) around += grid.orthogonal(h)
            }
        }
        return listOf(ends, around, sides).flatMap { tier ->
            tier.distinct().filter { eligible(k, chosen, it) && !k.hit[it] }.shuffled(rng)
        }
    }

    companion object {
        /** Celdas con valor ≥ este factor del máximo se consideran casi igual de probables. */
        const val TIE_TOLERANCE = 0.9

        /** Fácil usa un tiro especial en uno de cada tantos turnos, al azar. */
        const val EASY_SPECIAL_ODDS = 8

        /** La bomba vale la pena si sus celdas suman al menos esto de barco esperado. */
        const val BOMB_MIN_SCORE = 2.0

        /** El sonar ocupa el turno: solo se usa si el turno vale como mucho estos tiros. */
        const val SONAR_MAX_SHOTS = 2

        private const val SPECIAL_SALT = 0x5E7C1A15L

        fun mix(seed: Long, turn: Int): Long {
            var z = seed + (turn + 1) * -0x61c8864680b583ebL
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
            return z xor (z ushr 31)
        }
    }

    private inline fun bestOf(
        map: DoubleArray,
        k: Knowledge,
        chosen: BooleanArray,
        rng: Random,
        filter: (Int) -> Boolean = { true },
    ): Int? {
        var max = 0.0
        for (i in 0 until grid.cells) if (map[i] > max && eligible(k, chosen, i) && filter(i)) max = map[i]
        if (max <= 0.0) return null
        val threshold = max * TIE_TOLERANCE
        val near = (0 until grid.cells).filter { map[it] >= threshold && eligible(k, chosen, it) && filter(it) }
        return near[rng.nextInt(near.size)]
    }
}

/**
 * Orden del barrido de la persona, para un color del damero y después el otro. Sin simetría
 * (0) empieza en D3 y dibuja el rectángulo D3, G4, F7, C6 (saltos de 3 en una dirección y 1 en
 * la ortogonal, en espiral); después corre el rectángulo 2 casillas en diagonal (F1, I2, H5, E4)
 * y así con las cinco franjas del color. Luego completa cada franja empezando por las celdas
 * más centrales. [symmetry] (0–7) gira o espeja todo el recorrido. En otros tamaños los
 * rectángulos se anclan dentro del tablero de [grid] con la misma retícula.
 */
internal fun sweepOrder(symmetry: Int, grid: Grid): IntArray {
    val n = grid.side
    val order = mutableListOf<Int>()
    val seen = BooleanArray(grid.cells)
    fun add(r: Int, c: Int) {
        if (r !in 0 until n || c !in 0 until n) return
        val i = r * n + c
        if (!seen[i]) { seen[i] = true; order += i }
    }
    // Retícula generada por v1 = (fila +1, columna +3) y v2 = (fila +3, columna −1).
    fun inLattice(dr: Int, dc: Int) = Math.floorMod(dr + 3 * dc, 10) == 0 && Math.floorMod(3 * dr - dc, 10) == 0
    for ((startR, startC) in listOf(2 to 3, 2 to 4)) {
        val anchors = (0 until 5).map { j ->
            val tr = startR - 2 * j
            val tc = startC + 2 * j
            // Ancla de la franja j: el punto de su retícula donde entra el rectángulo, más cerca del objetivo.
            (0..n - 5).flatMap { r -> (1..n - 4).map { c -> r to c } }
                .filter { (r, c) -> inLattice(r - tr, c - tc) }
                .minBy { (r, c) -> (r - tr) * (r - tr) + (c - tc) * (c - tc) }
        }
        for ((r, c) in anchors) {
            add(r, c); add(r + 1, c + 3); add(r + 4, c + 2); add(r + 3, c - 1)
        }
        for (anchor in anchors) {
            val centre = (n - 1) / 2.0
            (0 until grid.cells)
                .filter { inLattice(grid.rowOf(it) - anchor.first, grid.colOf(it) - anchor.second) }
                .sortedBy { val dr = grid.rowOf(it) - centre; val dc = grid.colOf(it) - centre; dr * dr + dc * dc }
                .forEach { add(grid.rowOf(it), grid.colOf(it)) }
        }
    }
    for (i in 0 until grid.cells) add(grid.rowOf(i), grid.colOf(i))
    return order.map { transform(it, symmetry, grid) }.toIntArray()
}

private fun transform(i: Int, symmetry: Int, grid: Grid): Int {
    var r = grid.rowOf(i)
    var c = grid.colOf(i)
    val m = grid.side - 1
    if (symmetry and 1 != 0) c = m - c
    if (symmetry and 2 != 0) r = m - r
    if (symmetry and 4 != 0) { val t = r; r = c; c = t }
    return r * grid.side + c
}
