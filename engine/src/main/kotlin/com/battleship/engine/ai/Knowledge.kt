package com.battleship.engine.ai

import com.battleship.engine.BOARD_SIZE
import com.battleship.engine.Coordinate
import com.battleship.engine.GameConfig
import com.battleship.engine.GameState
import com.battleship.engine.Player
import com.battleship.engine.PlacementRules
import com.battleship.engine.ShipPlacement
import com.battleship.engine.ShipType
import com.battleship.engine.ShotRecord

internal const val CELLS = BOARD_SIZE * BOARD_SIZE

internal fun indexOf(c: Coordinate): Int = c.row * BOARD_SIZE + c.column
internal fun cellAt(i: Int): Coordinate = Coordinate(i / BOARD_SIZE, i % BOARD_SIZE)
internal fun rowOf(i: Int): Int = i / BOARD_SIZE
internal fun colOf(i: Int): Int = i % BOARD_SIZE

/**
 * Lo que un jugador sabe del tablero rival: sus tiros con resultado, los barcos rivales hundidos,
 * la configuración y cuántos tiros le toca disparar. Es todo lo que usa la computadora; nunca
 * mira la flota rival, así que funciona igual cuando esa flota es desconocida.
 */
class Knowledge internal constructor(
    val config: GameConfig,
    val shotsAllowed: Int,
    /** Celdas ya disparadas. */
    internal val shot: BooleanArray,
    /** Impactos que todavía no pertenecen a un barco hundido. */
    internal val hit: BooleanArray,
    /** Celdas donde ningún barco que queda puede estar: agua o barco hundido. */
    internal val blocked: BooleanArray,
    /**
     * Celdas sin disparar que son agua seguro porque los barcos no se pueden tocar: las vecinas
     * de los hundidos y las diagonales de los impactos sin resolver. Vacío si se pueden tocar.
     */
    internal val excluded: BooleanArray,
    /** Barcos rivales que siguen a flote (puede haber dos del mismo largo). */
    val remaining: List<ShipType>,
    val sunk: List<ShipPlacement>,
) {
    val minLength: Int = remaining.minOfOrNull { it.length } ?: 0
    val maxLength: Int = remaining.maxOfOrNull { it.length } ?: 0

    internal val unresolvedHits: IntArray = (0 until CELLS).filter { hit[it] }.toIntArray()

    /** Grupos de impactos sin resolver conectados en horizontal o vertical. */
    internal val clusters: List<IntArray> by lazy { buildClusters() }

    /** Barcos ya encontrados: hundidos más grupos de impactos, sin pasar de los que había. */
    internal val foundShips: Int get() = sunk.size + minOf(clusters.size, remaining.size)

    /** Celda disponible para pensar en un barco: no es agua, ni hundido, ni zona prohibida. */
    internal fun open(i: Int): Boolean = !blocked[i] && !excluded[i]

    /** Algún barco de largo [length] cabe pasando por [i] sin pisar agua, hundidos ni zonas prohibidas. */
    internal fun fits(i: Int, length: Int): Boolean {
        if (length <= 0) return false
        for (p in Placements.containing(length, i)) {
            if (p.all { open(it) }) return true
        }
        return false
    }

    private fun buildClusters(): List<IntArray> {
        val seen = BooleanArray(CELLS)
        val result = mutableListOf<IntArray>()
        for (start in unresolvedHits) {
            if (seen[start]) continue
            val group = mutableListOf<Int>()
            val stack = ArrayDeque<Int>().apply { add(start) }
            seen[start] = true
            while (stack.isNotEmpty()) {
                val i = stack.removeLast()
                group += i
                for (n in orthogonal(i)) if (hit[n] && !seen[n]) { seen[n] = true; stack.add(n) }
            }
            result += group.sorted().toIntArray()
        }
        return result
    }

    companion object {
        /** Lo que [me] sabe en [state] sobre el tablero de su rival. */
        fun of(state: GameState, me: Player): Knowledge =
            of(state.config, state.shotsReceived(me.opponent), state.sunkShips(me.opponent), state.shotsAllowed)

        fun of(config: GameConfig, records: List<ShotRecord>, sunk: List<ShipPlacement>, shotsAllowed: Int): Knowledge {
            val shot = BooleanArray(CELLS)
            val hit = BooleanArray(CELLS)
            val blocked = BooleanArray(CELLS)
            for (r in records) {
                val i = indexOf(r.target)
                shot[i] = true
                if (r.isHit) hit[i] = true else blocked[i] = true
            }
            for (ship in sunk) for (c in ship.cells) {
                val i = indexOf(c)
                hit[i] = false
                blocked[i] = true
            }
            val excluded = BooleanArray(CELLS)
            if (!config.shipsCanTouch) {
                for (ship in sunk) for (c in PlacementRules.contactZone(ship)) excluded[indexOf(c)] = true
                for (i in 0 until CELLS) if (hit[i]) for (d in diagonal(i)) excluded[d] = true
                for (i in 0 until CELLS) if (shot[i]) excluded[i] = false
            }
            val remaining = ShipType.entries.toMutableList().apply { for (s in sunk) remove(s.type) }
            return Knowledge(config, shotsAllowed, shot, hit, blocked, excluded, remaining, sunk)
        }
    }
}

internal fun orthogonal(i: Int): List<Int> = buildList {
    val r = rowOf(i)
    val c = colOf(i)
    if (r > 0) add(i - BOARD_SIZE)
    if (r < BOARD_SIZE - 1) add(i + BOARD_SIZE)
    if (c > 0) add(i - 1)
    if (c < BOARD_SIZE - 1) add(i + 1)
}

internal fun diagonal(i: Int): List<Int> = buildList {
    val r = rowOf(i)
    val c = colOf(i)
    for (dr in listOf(-1, 1)) for (dc in listOf(-1, 1)) {
        val nr = r + dr
        val nc = c + dc
        if (nr in 0 until BOARD_SIZE && nc in 0 until BOARD_SIZE) add(nr * BOARD_SIZE + nc)
    }
}

/** Todas las colocaciones posibles de un barco por largo, precalculadas como índices de celda. */
internal object Placements {
    private val byLength: Array<Array<IntArray>> = Array(6) { length ->
        if (length < 2) emptyArray() else buildList {
            for (r in 0 until BOARD_SIZE) for (c in 0..BOARD_SIZE - length) {
                add(IntArray(length) { r * BOARD_SIZE + c + it })
            }
            for (r in 0..BOARD_SIZE - length) for (c in 0 until BOARD_SIZE) {
                add(IntArray(length) { (r + it) * BOARD_SIZE + c })
            }
        }.toTypedArray()
    }

    /** Vecinas (diagonales incluidas) de cada colocación, sin sus propias celdas. */
    private val halos: Array<Array<IntArray>> = Array(6) { length ->
        byLength[length].map { p ->
            val own = p.toSet()
            p.flatMap { cellAt(it).neighbors() }.map { indexOf(it) }.filter { it !in own }.distinct().toIntArray()
        }.toTypedArray()
    }

    private val byCell: Array<Array<List<IntArray>>> = Array(6) { length ->
        Array(CELLS) { i -> byLength[length].filter { i in it } }
    }

    fun of(length: Int): Array<IntArray> = byLength[length]
    fun halo(length: Int, index: Int): IntArray = halos[length][index]
    fun containing(length: Int, cell: Int): List<IntArray> = byCell[length][cell]
}
