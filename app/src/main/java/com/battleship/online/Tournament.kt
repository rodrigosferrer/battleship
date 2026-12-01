package com.battleship.online

import com.battleship.engine.GameConfig

/** Estado de un torneo: se anotan, se juega y, cuando el organizador lo cierra, queda como historial. */
enum class TournamentState(val wire: String) {
    SIGNUP("signup"),
    PLAYING("playing"),
    CLOSED("closed");

    companion object {
        fun fromWire(value: String?): TournamentState? = entries.firstOrNull { it.wire == value }
    }
}

/** Un anotado. [slot] es su lugar entre los 8 del torneo (0 a 7) y da el orden de inscripción. */
data class TournamentPlayer(val uid: String, val name: String, val slot: Int)

/**
 * El informe que un jugador escribe de una partida suya: quién ganó ([winner], un uid) y sus
 * propios tiros y aciertos. Nadie escribe el informe de otro.
 */
data class MatchReport(val winner: String, val shots: Int, val hits: Int)

enum class MatchStatus {
    /** Nadie informó: todavía no se jugó. */
    PENDING,

    /** Falta el informe de uno de los dos: «por confirmar». No suma. */
    UNCONFIRMED,

    /** Los dos informes dicen ganadores distintos. No suma. */
    DISPUTED,

    /** Los dos informes dicen el mismo ganador: vale y entra en la tabla. */
    CONFIRMED,
}

/** La partida entre [a] y [b] (una por pareja) con el informe de cada uno, si ya lo escribió. */
data class TournamentMatch(
    val a: TournamentPlayer,
    val b: TournamentPlayer,
    val reportA: MatchReport?,
    val reportB: MatchReport?,
) {
    val status: MatchStatus
        get() = when {
            reportA == null && reportB == null -> MatchStatus.PENDING
            reportA == null || reportB == null -> MatchStatus.UNCONFIRMED
            reportA.winner == reportB.winner && (reportA.winner == a.uid || reportA.winner == b.uid) -> MatchStatus.CONFIRMED
            else -> MatchStatus.DISPUTED
        }

    /** El ganador, solo si la partida está confirmada. */
    val winner: TournamentPlayer?
        get() = if (status != MatchStatus.CONFIRMED) null else if (reportA?.winner == a.uid) a else b

    /** El resultado para la tabla, solo si la partida está confirmada. */
    val result: MatchResult?
        get() {
            val won = winner ?: return null
            val (winnerReport, loserReport) = if (won == a) reportA!! to reportB!! else reportB!! to reportA!!
            val loser = if (won == a) b else a
            return MatchResult(won.uid, loser.uid, winnerReport.shots, winnerReport.hits, loserReport.shots, loserReport.hits)
        }

    fun includes(uid: String): Boolean = a.uid == uid || b.uid == uid

    fun rivalOf(uid: String): TournamentPlayer = if (a.uid == uid) b else a
}

/**
 * Un torneo como lo ve uno de sus anotados. Kotlin puro: [TournamentService] lo arma con lo que
 * hay en la base.
 *
 * Las partidas no se guardan: son todas las parejas de [players] (con n jugadores, n·(n−1)/2), que
 * quedan fijas al empezar porque desde ahí nadie se anota ni sale. [reports] tiene, por jugador y
 * por rival, el informe que ese jugador escribió de su partida contra ese rival.
 */
data class Tournament(
    val code: String,
    val name: String,
    val ownerUid: String,
    val state: TournamentState,
    val config: GameConfig,
    val createdAt: Long,
    /** En orden de lugar (el organizador primero). */
    val players: List<TournamentPlayer>,
    val reports: Map<String, Map<String, MatchReport>> = emptyMap(),
    /** Los anotados con el torneo abierto en este momento. */
    val online: Set<String> = emptySet(),
) {
    fun player(uid: String): TournamentPlayer? = players.firstOrNull { it.uid == uid }

    /** Una partida por pareja; vacío mientras dura la inscripción. */
    val matches: List<TournamentMatch>
        get() = if (state == TournamentState.SIGNUP) emptyList() else buildList {
            for (i in players.indices) for (j in i + 1 until players.size) {
                val a = players[i]
                val b = players[j]
                add(TournamentMatch(a, b, reports[a.uid]?.get(b.uid), reports[b.uid]?.get(a.uid)))
            }
        }

    /** La tabla de posiciones, con las partidas confirmadas. */
    val standings: List<Standing>
        get() = standings(players.map { it.uid }, matches.mapNotNull { it.result })

    /**
     * Los que terminaron primeros en un torneo cerrado (más de uno si comparten el puesto). Vacío si
     * el torneo no está cerrado o no se confirmó ninguna partida.
     */
    val champions: List<TournamentPlayer>
        get() {
            if (state != TournamentState.CLOSED) return emptyList()
            val table = standings
            if (table.none { it.played > 0 }) return emptyList()
            return table.filter { it.position == 1 }.mapNotNull { player(it.uid) }
        }

    companion object {
        const val MIN_PLAYERS = 3
        const val MAX_PLAYERS = 8
        const val MAX_NAME_LENGTH = 40

        /** Tope de tiros de un informe: no se puede tirar más que las celdas del tablero. */
        const val MAX_SHOTS = 100
    }
}
