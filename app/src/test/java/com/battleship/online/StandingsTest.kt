package com.battleship.online

import com.battleship.engine.GameConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StandingsTest {
    /** [winner] le ganó a [loser]; por defecto los dos con la misma precisión (17/40). */
    private fun win(winner: String, loser: String, winnerHits: Int = 17, winnerShots: Int = 40, loserHits: Int = 17, loserShots: Int = 40) =
        MatchResult(winner, loser, winnerShots, winnerHits, loserShots, loserHits)

    private fun List<Standing>.order() = map { it.uid }
    private fun List<Standing>.positions() = associate { it.uid to it.position }

    @Test
    fun moreWinsGoFirst() {
        val table = standings(
            listOf("ana", "beto", "caro"),
            listOf(win("caro", "ana"), win("caro", "beto"), win("beto", "ana")),
        )
        assertEquals(listOf("caro", "beto", "ana"), table.order())
        assertEquals(listOf(1, 2, 3), table.map { it.position })
        val caro = table.first()
        assertEquals(2, caro.played)
        assertEquals(2, caro.won)
        assertEquals(0, caro.lost)
        assertEquals(80, caro.shots)
        assertEquals(34, caro.hits)
        assertEquals(0.425, caro.accuracy!!, 1e-9)
        assertEquals(Standing("ana", 3, played = 2, won = 0, lost = 2, shots = 80, hits = 34), table.last())
    }

    @Test
    fun twoTiedOnWinsAreSplitByTheirDuel() {
        // Ana y Beto ganan una cada uno; Beto le ganó a Ana, aunque Ana tiene mejor precisión.
        val table = standings(
            listOf("ana", "beto", "caro"),
            listOf(
                win("beto", "ana", winnerHits = 17, winnerShots = 90, loserHits = 16, loserShots = 20),
                win("ana", "caro", winnerHits = 17, winnerShots = 20),
                win("ana", "beto"), // repetido para la misma pareja: no cuenta
            ),
        )
        assertEquals(listOf("beto", "ana", "caro"), table.order())
        assertEquals(mapOf("beto" to 1, "ana" to 2, "caro" to 3), table.positions())
        assertEquals(listOf(1, 1, 0), table.map { it.won })
        assertTrue(table[1].accuracy!! > table[0].accuracy!!)
    }

    @Test
    fun threeWayTieOnWinsResolvedByHeadToHeadWins() {
        // Ana, Beto y Caro tienen 2 victorias; Eva 3 y Dani 1. Entre los tres: Ana 2, Beto 1, Caro 0.
        // La precisión está al revés (Caro la mejor) para ver que el duelo va antes.
        val table = standings(
            listOf("caro", "beto", "ana", "dani", "eva"),
            listOf(
                win("ana", "beto", winnerHits = 17, winnerShots = 90, loserHits = 16, loserShots = 50),
                win("ana", "caro", winnerHits = 17, winnerShots = 90, loserHits = 16, loserShots = 20),
                win("beto", "caro", winnerHits = 17, winnerShots = 50, loserHits = 16, loserShots = 20),
                win("eva", "ana"), win("eva", "beto"), win("eva", "dani"),
                win("caro", "eva", winnerHits = 17, winnerShots = 20),
                win("dani", "ana", loserHits = 5, loserShots = 90),
                win("beto", "dani", winnerHits = 17, winnerShots = 50),
                win("caro", "dani", winnerHits = 17, winnerShots = 20),
            ),
        )
        assertEquals(listOf("eva", "ana", "beto", "caro", "dani"), table.order())
        assertEquals(listOf(1, 2, 3, 4, 5), table.map { it.position })
        assertEquals(listOf(3, 2, 2, 2, 1), table.map { it.won })
        assertTrue(table[3].accuracy!! > table[2].accuracy!! && table[2].accuracy!! > table[1].accuracy!!)
    }

    @Test
    fun accuracyBreaksTheTieWhenTheDuelDoesNot() {
        // Ciclo: Ana le gana a Beto, Beto a Caro, Caro a Ana. Una victoria cada uno también entre ellos.
        val table = standings(
            listOf("ana", "beto", "caro"),
            listOf(
                win("ana", "beto", winnerHits = 17, winnerShots = 50, loserHits = 10, loserShots = 49),
                win("beto", "caro", winnerHits = 17, winnerShots = 30, loserHits = 12, loserShots = 29),
                win("caro", "ana", winnerHits = 17, winnerShots = 60, loserHits = 3, loserShots = 59),
            ),
        )
        // beto 27/79 ≈ 0,342 · caro 29/89 ≈ 0,326 · ana 20/109 ≈ 0,183
        assertEquals(listOf("beto", "caro", "ana"), table.order())
        assertEquals(listOf(1, 2, 3), table.map { it.position })

        // Dos empatados que no jugaron entre sí: también decide la precisión.
        val unplayed = standings(
            listOf("ana", "beto", "caro", "dani"),
            listOf(win("ana", "caro", winnerHits = 17, winnerShots = 60), win("beto", "dani", winnerHits = 17, winnerShots = 30)),
        )
        assertEquals(listOf("beto", "ana"), unplayed.order().take(2))
        assertEquals(listOf(1, 2, 3, 3), unplayed.map { it.position })
    }

    @Test
    fun totalTieSharesThePosition() {
        // El mismo ciclo, todos con la misma precisión: los tres comparten el primer puesto.
        val cycle = standings(
            listOf("ana", "beto", "caro", "dani"),
            listOf(win("ana", "beto"), win("beto", "caro"), win("caro", "ana"), win("ana", "dani"), win("beto", "dani"), win("caro", "dani")),
        )
        assertEquals(listOf("ana", "beto", "caro", "dani"), cycle.order())
        assertEquals(listOf(1, 1, 1, 4), cycle.map { it.position })

        // Misma precisión con números distintos (1/2 y 20/40) también es empate.
        val fractions = standings(
            listOf("ana", "beto", "caro", "dani"),
            listOf(
                win("ana", "caro", winnerHits = 1, winnerShots = 2, loserHits = 0, loserShots = 10),
                win("beto", "dani", winnerHits = 20, winnerShots = 40, loserHits = 0, loserShots = 10),
            ),
        )
        assertEquals(mapOf("ana" to 1, "beto" to 1, "caro" to 3, "dani" to 3), fractions.positions())
    }

    @Test
    fun unplayedMatchesDoNotCount() {
        // Nadie jugó: todos comparten el primer puesto con todo en cero, en el orden de inscripción.
        val empty = standings(listOf("ana", "beto", "caro"), emptyList())
        assertEquals(listOf("ana", "beto", "caro"), empty.order())
        assertEquals(setOf(1), empty.map { it.position }.toSet())
        assertTrue(empty.all { it.played == 0 && it.won == 0 && it.lost == 0 && it.shots == 0 })
        assertNull(empty.first().accuracy)

        // Solo se jugó una de las tres partidas: la de Caro, sin jugar, no le suma nada.
        val one = standings(listOf("ana", "beto", "caro"), listOf(win("ana", "beto")))
        assertEquals(listOf("ana", "beto", "caro"), one.order())
        assertEquals(listOf(1, 1, 0), one.map { it.played })
        assertEquals(listOf(1, 0, 0), one.map { it.won })
        assertEquals(listOf(0, 1, 0), one.map { it.lost })
        assertEquals(listOf(1, 2, 3), one.map { it.position })

        // Resultados de alguien que no está anotado no entran.
        val stranger = standings(listOf("ana", "beto"), listOf(win("zoe", "ana"), win("ana", "ana")))
        assertTrue(stranger.all { it.played == 0 })
    }

    // ------------------------------------------------------------ Del torneo a la tabla

    private val ana = TournamentPlayer("ana", "Ana", 0)
    private val beto = TournamentPlayer("beto", "Beto", 2)
    private val caro = TournamentPlayer("caro", "Caro", 5)

    private fun tournament(state: TournamentState, reports: Map<String, Map<String, MatchReport>> = emptyMap()) =
        Tournament("ABCDEF", "Copa", "ana", state, GameConfig.CLASSIC, 0L, listOf(ana, beto, caro), reports)

    @Test
    fun matchesAreEveryPairOnceTheTournamentStarts() {
        assertTrue(tournament(TournamentState.SIGNUP).matches.isEmpty())
        val matches = tournament(TournamentState.PLAYING).matches
        assertEquals(listOf("ana" to "beto", "ana" to "caro", "beto" to "caro"), matches.map { it.a.uid to it.b.uid })
        assertTrue(matches.all { it.status == MatchStatus.PENDING })
        val eight = (0 until 8).map { TournamentPlayer("p$it", "P$it", it) }
        assertEquals(28, tournament(TournamentState.PLAYING).copy(players = eight).matches.size)
    }

    @Test
    fun onlyAResultBothPlayersAgreeOnCounts() {
        val reports = mapOf(
            // Ana–Beto: los dos dicen que ganó Ana.
            "ana" to mapOf("beto" to MatchReport("ana", 40, 17), "caro" to MatchReport("ana", 30, 17)),
            "beto" to mapOf("ana" to MatchReport("ana", 38, 9), "caro" to MatchReport("beto", 50, 17)),
            // Ana–Caro: falta el informe de Caro. Beto–Caro: cada uno dice que ganó él.
            "caro" to mapOf("beto" to MatchReport("caro", 45, 17)),
        )
        val t = tournament(TournamentState.PLAYING, reports)
        assertEquals(
            listOf(MatchStatus.CONFIRMED, MatchStatus.UNCONFIRMED, MatchStatus.DISPUTED),
            t.matches.map { it.status },
        )
        assertEquals(ana, t.matches[0].winner)
        assertNull(t.matches[1].winner)
        assertNull(t.matches[2].winner)
        assertEquals(MatchResult("ana", "beto", 40, 17, 38, 9), t.matches[0].result)

        val table = t.standings
        assertEquals(listOf("ana", "beto", "caro"), table.map { it.uid })
        assertEquals(Standing("ana", 1, played = 1, won = 1, lost = 0, shots = 40, hits = 17), table[0])
        assertEquals(Standing("beto", 2, played = 1, won = 0, lost = 1, shots = 38, hits = 9), table[1])
        assertEquals(0, table[2].played)
        // En juego todavía no hay campeón; cerrado, el primero.
        assertTrue(t.champions.isEmpty())
        assertEquals(listOf(ana), t.copy(state = TournamentState.CLOSED).champions)
        // Cerrado sin partidas confirmadas: sin campeón.
        assertTrue(tournament(TournamentState.CLOSED).champions.isEmpty())
    }

    @Test
    fun aReportNamingSomeoneOutsideTheMatchIsADispute() {
        val reports = mapOf(
            "ana" to mapOf("beto" to MatchReport("caro", 40, 17)),
            "beto" to mapOf("ana" to MatchReport("caro", 40, 17)),
        )
        assertEquals(MatchStatus.DISPUTED, tournament(TournamentState.PLAYING, reports).matches[0].status)
    }
}
