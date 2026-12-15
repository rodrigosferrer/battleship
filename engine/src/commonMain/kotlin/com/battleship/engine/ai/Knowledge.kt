package com.battleship.engine.ai

import com.battleship.engine.BoardSize
import com.battleship.engine.Coordinate
import com.battleship.engine.GameConfig
import com.battleship.engine.GameState
import com.battleship.engine.Player
import com.battleship.engine.PlacementRules
import com.battleship.engine.ScanRecord
import com.battleship.engine.ShipPlacement
import com.battleship.engine.ShipType
import com.battleship.engine.ShotRecord
import com.battleship.engine.Special

/** Celdas de un tablero de [size] como índices por filas, y sus vecinas. Una instancia por tamaño: [of]. */
internal class Grid private constructor(val size: BoardSize) {
    val side: Int = size.cells
    val cells: Int = size.area

    fun indexOf(c: Coordinate): Int = c.row * side + c.column
    fun cellAt(i: Int): Coordinate = Coordinate(i / side, i % side)
    fun rowOf(i: Int): Int = i / side
    fun colOf(i: Int): Int = i % side

    fun orthogonal(i: Int): List<Int> = buildList {
        val r = rowOf(i)
        val c = colOf(i)
        if (r > 0) add(i - side)
        if (r < side - 1) add(i + side)
        if (c > 0) add(i - 1)
        if (c < side - 1) add(i + 1)
    }

    fun diagonal(i: Int): List<Int> = buildList {
        val r = rowOf(i)
        val c = colOf(i)
        for (dr in listOf(-1, 1)) for (dc in listOf(-1, 1)) {
            val nr = r + dr
            val nc = c + dc
            if (nr in 0 until side && nc in 0 until side) add(nr * side + nc)
        }
    }

    /** Colocaciones posibles de los barcos de este tablero. */
    val placements: Placements by lazy { Placements(this) }

    companion object {
        private val grids = BoardSize.entries.associateWith { Grid(it) }

        fun of(size: BoardSize): Grid = grids.getValue(size)
    }
}

/**
 * Lo que un jugador sabe del tablero rival: sus tiros con resultado, lo que barrió su sonar, los
 * barcos rivales hundidos, la configuración, cuántos tiros le toca disparar y qué tiros especiales
 * le quedan. Es todo lo que usa la computadora; nunca
 * mira la flota rival, así que funciona igual cuando esa flota es desconocida.
 */
class Knowledge internal constructor(
    val config: GameConfig,
    internal val grid: Grid,
    val shotsAllowed: Int,
    /** Celdas ya disparadas. */
    internal val shot: BooleanArray,
    /** Impactos que todavía no pertenecen a un barco hundido. */
    internal val hit: BooleanArray,
    /** Celdas donde ningún barco que queda puede estar: agua o barco hundido. */
    internal val blocked: BooleanArray,
    /**
     * Celdas sin disparar que son agua seguro: las que el sonar vio sin barco y, si los barcos no
     * se pueden tocar, las vecinas de los hundidos y las diagonales de los impactos sin resolver.
     */
    internal val excluded: BooleanArray,
    /** Barcos rivales que siguen a flote (puede haber dos del mismo largo). */
    val remaining: List<ShipType>,
    val sunk: List<ShipPlacement>,
    /** Celdas sin disparar donde el sonar vio parte de un barco. */
    internal val detected: BooleanArray = BooleanArray(grid.cells),
    val specialsLeft: List<Special> = emptyList(),
) {
    val minLength: Int = remaining.minOfOrNull { it.length } ?: 0
    val maxLength: Int = remaining.maxOfOrNull { it.length } ?: 0

    internal val unresolvedHits: IntArray = (0 until grid.cells).filter { hit[it] }.toIntArray()

    /** Grupos de impactos sin resolver conectados en horizontal o vertical. */
    internal val clusters: List<IntArray> by lazy { buildClusters() }

    /** Barcos ya encontrados: hundidos más grupos de impactos, sin pasar de los que había. */
    internal val foundShips: Int get() = sunk.size + minOf(clusters.size, remaining.size)

    /** Celda disponible para pensar en un barco: no es agua, ni hundido, ni zona prohibida. */
    internal fun open(i: Int): Boolean = !blocked[i] && !excluded[i]

    /** Algún barco de largo [length] cabe pasando por [i] sin pisar agua, hundidos ni zonas prohibidas. */
    internal fun fits(i: Int, length: Int): Boolean {
        if (length <= 0) return false
        for (p in grid.placements.containing(length, i)) {
            if (p.all { open(it) }) return true
        }
        return false
    }

    private fun buildClusters(): List<IntArray> {
        val seen = BooleanArray(grid.cells)
        val result = mutableListOf<IntArray>()
        for (start in unresolvedHits) {
            if (seen[start]) continue
            val group = mutableListOf<Int>()
            val stack = ArrayDeque<Int>().apply { add(start) }
            seen[start] = true
            while (stack.isNotEmpty()) {
                val i = stack.removeLast()
                group += i
                for (n in grid.orthogonal(i)) if (hit[n] && !seen[n]) { seen[n] = true; stack.add(n) }
            }
            result += group.sorted().toIntArray()
        }
        return result
    }

    companion object {
        /** Lo que [me] sabe en [state] sobre el tablero de su rival. */
        fun of(state: GameState, me: Player): Knowledge = of(
            state.config, state.shotsReceived(me.opponent), state.sunkShips(me.opponent), state.shotsAllowed,
            state.scansReceived(me.opponent), state.specialsLeft(me),
        )

        fun of(
            config: GameConfig,
            records: List<ShotRecord>,
            sunk: List<ShipPlacement>,
            shotsAllowed: Int,
            scans: List<ScanRecord> = emptyList(),
            specialsLeft: List<Special> = emptyList(),
        ): Knowledge {
            val grid = Grid.of(config.boardSize)
            val shot = BooleanArray(grid.cells)
            val hit = BooleanArray(grid.cells)
            val blocked = BooleanArray(grid.cells)
            for (r in records) {
                val i = grid.indexOf(r.target)
                shot[i] = true
                if (r.isHit) hit[i] = true else blocked[i] = true
            }
            for (ship in sunk) for (c in ship.cells) {
                val i = grid.indexOf(c)
                hit[i] = false
                blocked[i] = true
            }
            val excluded = BooleanArray(grid.cells)
            if (!config.shipsCanTouch) {
                for (ship in sunk) for (c in PlacementRules.contactZone(ship, config.boardSize)) excluded[grid.indexOf(c)] = true
                for (i in 0 until grid.cells) if (hit[i]) for (d in grid.diagonal(i)) excluded[d] = true
                for (i in 0 until grid.cells) if (shot[i]) excluded[i] = false
            }
            val detected = BooleanArray(grid.cells)
            for (scan in scans) {
                val i = grid.indexOf(scan.target)
                if (shot[i]) continue
                if (scan.ship) detected[i] = true else { blocked[i] = true; excluded[i] = true }
            }
            val remaining = config.boardSize.fleet.toMutableList().apply { for (s in sunk) remove(s.type) }
            return Knowledge(config, grid, shotsAllowed, shot, hit, blocked, excluded, remaining, sunk, detected, specialsLeft)
        }
    }
}

/** Todas las colocaciones posibles de un barco por largo en [grid], precalculadas como índices de celda. */
internal class Placements(grid: Grid) {
    private val side = grid.side

    private val byLength: Array<Array<IntArray>> = Array(6) { length ->
        if (length < 2) emptyArray() else buildList {
            for (r in 0 until side) for (c in 0..side - length) {
                add(IntArray(length) { r * side + c + it })
            }
            for (r in 0..side - length) for (c in 0 until side) {
                add(IntArray(length) { (r + it) * side + c })
            }
        }.toTypedArray()
    }

    /** Vecinas (diagonales incluidas) de cada colocación, sin sus propias celdas. */
    private val halos: Array<Array<IntArray>> = Array(6) { length ->
        byLength[length].map { p ->
            val own = p.toSet()
            p.flatMap { grid.cellAt(it).neighbors(grid.size) }.map { grid.indexOf(it) }.filter { it !in own }.distinct().toIntArray()
        }.toTypedArray()
    }

    private val byCell: Array<Array<List<IntArray>>> = Array(6) { length ->
        Array(grid.cells) { i -> byLength[length].filter { i in it } }
    }

    fun of(length: Int): Array<IntArray> = byLength[length]
    fun halo(length: Int, index: Int): IntArray = halos[length][index]
    fun containing(length: Int, cell: Int): List<IntArray> = byCell[length][cell]
}
