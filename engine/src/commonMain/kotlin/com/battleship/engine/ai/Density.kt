package com.battleship.engine.ai

/**
 * Densidad de probabilidad: para cada celda sin disparar, cuántas colocaciones posibles de los
 * barcos que quedan la cubren. Una colocación es posible si no pisa agua, hundidos ni celdas
 * prohibidas y, cuando los barcos no se pueden tocar, si no queda pegada a un impacto sin
 * cubrirlo (ese impacto sería de otro barco que la tocaría).
 *
 * - [search]: colocaciones que no cubren impactos (dónde buscar barcos nuevos).
 * - [target]: colocaciones que cubren impactos, con más peso cuantos más cubren (dónde seguir
 *   un barco tocado).
 * - [searchProb] y [prob]: estimación de la probabilidad de que cada celda sea barco, para
 *   elegir el conjunto de tiros de una salva que más probabilidad suma.
 */
internal class DensityMaps(
    val search: DoubleArray,
    val target: DoubleArray,
    val searchProb: DoubleArray,
    val prob: DoubleArray,
)

internal object Density {
    /** Peso extra por cada impacto que cubre una colocación. */
    private const val HIT_WEIGHT = 25.0

    /** [assumed] son celdas elegidas en esta misma salva, que se suponen agua para no amontonar tiros. */
    fun maps(k: Knowledge, assumed: BooleanArray? = null): DensityMaps {
        val cells = k.grid.cells
        val search = DoubleArray(cells)
        val target = DoubleArray(cells)
        val searchProb = DoubleArray(cells)
        val prob = DoubleArray(cells)
        val noTouch = !k.config.shipsCanTouch
        val remaining = k.remaining.size
        val hitShips = minOf(k.clusters.size, remaining)
        val searchShare = if (remaining == 0) 0.0 else (remaining - hitShips).toDouble() / remaining
        val targetShare = if (remaining == 0) 0.0 else hitShips.toDouble() / remaining
        val typeSearch = DoubleArray(cells)
        val typeTarget = DoubleArray(cells)
        for (type in k.remaining) {
            val length = type.length
            typeSearch.fill(0.0)
            typeTarget.fill(0.0)
            var searchTotal = 0.0
            var targetTotal = 0.0
            val placements = k.grid.placements.of(length)
            placementLoop@ for (pi in placements.indices) {
                val p = placements[pi]
                var hits = 0
                for (i in p) {
                    if (!k.open(i)) continue@placementLoop
                    if (assumed != null && assumed[i]) continue@placementLoop
                    if (k.hit[i]) hits++
                }
                if (noTouch && k.unresolvedHits.isNotEmpty()) {
                    for (h in k.grid.placements.halo(length, pi)) if (k.hit[h]) continue@placementLoop
                }
                if (hits == 0) {
                    searchTotal += 1.0
                    for (i in p) typeSearch[i] += 1.0
                } else {
                    var w = 1.0
                    repeat(hits - 1) { w *= HIT_WEIGHT }
                    targetTotal += w
                    for (i in p) if (!k.hit[i]) typeTarget[i] += w
                }
            }
            for (i in 0 until cells) {
                if (k.shot[i]) continue
                search[i] += typeSearch[i]
                target[i] += typeTarget[i]
                val s = if (searchTotal > 0) typeSearch[i] / searchTotal * searchShare else 0.0
                val t = if (targetTotal > 0) typeTarget[i] / targetTotal * targetShare else 0.0
                searchProb[i] += if (searchTotal > 0) typeSearch[i] / searchTotal else 0.0
                prob[i] += s + t
            }
        }
        if (assumed != null) for (i in 0 until cells) if (assumed[i]) {
            search[i] = 0.0; target[i] = 0.0; searchProb[i] = 0.0; prob[i] = 0.0
        }
        return DensityMaps(search, target, searchProb, prob)
    }
}
