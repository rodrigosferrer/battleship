package com.battleship.online

/**
 * Una partida de torneo ya confirmada: quién ganó, quién perdió y los tiros y aciertos de cada uno.
 * Solo las partidas confirmadas llegan acá; las pendientes y las «por confirmar» no suman.
 */
data class MatchResult(
    val winner: String,
    val loser: String,
    val winnerShots: Int,
    val winnerHits: Int,
    val loserShots: Int,
    val loserHits: Int,
)

/**
 * La fila de un jugador en la tabla. [position] empieza en 1 y se repite entre los que comparten el
 * puesto; el siguiente saltea los puestos compartidos (1, 1, 3).
 */
data class Standing(
    val uid: String,
    val position: Int,
    val played: Int,
    val won: Int,
    val lost: Int,
    val shots: Int,
    val hits: Int,
) {
    /** Aciertos sobre tiros en sus partidas jugadas, de 0 a 1; null si todavía no tiró. */
    val accuracy: Double? get() = if (shots > 0) hits.toDouble() / shots else null
}

/**
 * Tabla de posiciones de una liga de todos contra todos. Kotlin puro.
 *
 * Orden:
 * 1. más victorias;
 * 2. entre los que empatan en victorias, más victorias en las partidas jugadas entre ellos (con dos
 *    empatados, el que le ganó al otro);
 * 3. si siguen empatados, mejor precisión del torneo (aciertos/tiros de sus partidas jugadas);
 * 4. si siguen empatados, comparten el puesto.
 *
 * El paso 2 se aplica una sola vez sobre todo el grupo empatado en victorias: los que quedan
 * igualados después pasan directo a la precisión, sin volver a mirar el duelo entre ellos.
 *
 * [players] da el orden de los que comparten puesto (el de inscripción). Los resultados de alguien
 * que no está en [players] o repetidos para una misma pareja se ignoran (vale el primero).
 */
fun standings(players: List<String>, results: List<MatchResult>): List<Standing> {
    val known = players.toSet()
    val seen = mutableSetOf<Set<String>>()
    val valid = results.filter {
        it.winner != it.loser && it.winner in known && it.loser in known && seen.add(setOf(it.winner, it.loser))
    }

    class Tally(var won: Int = 0, var lost: Int = 0, var shots: Int = 0, var hits: Int = 0)

    val tallies = players.associateWith { Tally() }
    for (result in valid) {
        tallies.getValue(result.winner).apply {
            won++
            shots += result.winnerShots
            hits += result.winnerHits
        }
        tallies.getValue(result.loser).apply {
            lost++
            shots += result.loserShots
            hits += result.loserHits
        }
    }

    /** Compara precisiones como fracciones, sin decimales: sin tiros vale 0. */
    fun accuracyOrder(a: Tally, b: Tally): Int {
        val left = if (a.shots > 0) a.hits.toLong() * maxOf(b.shots, 1) else 0L
        val right = if (b.shots > 0) b.hits.toLong() * maxOf(a.shots, 1) else 0L
        return left.compareTo(right)
    }

    val rows = mutableListOf<Standing>()
    val byWins = players.groupBy { tallies.getValue(it).won }.toSortedMap(compareByDescending { it })
    for ((_, tied) in byWins) {
        val group = tied.toSet()
        val duel = tied.associateWith { uid -> valid.count { it.winner == uid && it.loser in group } }
        val ordered = tied.sortedWith { a, b ->
            val byDuel = duel.getValue(b).compareTo(duel.getValue(a))
            if (byDuel != 0) byDuel else accuracyOrder(tallies.getValue(b), tallies.getValue(a))
        }
        var position = rows.size + 1
        ordered.forEachIndexed { index, uid ->
            val tally = tallies.getValue(uid)
            if (index > 0) {
                val previous = ordered[index - 1]
                val same = duel.getValue(previous) == duel.getValue(uid) &&
                    accuracyOrder(tallies.getValue(previous), tally) == 0
                if (!same) position = rows.size + 1
            }
            rows += Standing(uid, position, tally.won + tally.lost, tally.won, tally.lost, tally.shots, tally.hits)
        }
    }
    return rows
}
