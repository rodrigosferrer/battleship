package com.battleship.online

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.battleship.nearby.Link
import com.battleship.nearby.NearbyState
import com.battleship.nearby.Stage
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * La partida del torneo que este dispositivo está jugando: de qué torneo es, contra quién y en qué
 * sala. [battle] dice si la batalla llegó a empezar (desde ahí abandonar cuenta como derrota), con
 * los tiros y aciertos propios hasta el momento; [reported], que su informe ya se decidió.
 */
@Serializable
data class TournamentLink(
    val tournament: String,
    val room: String,
    val myUid: String,
    val rival: String,
    val rivalName: String,
    val battle: Boolean = false,
    val shots: Int = 0,
    val hits: Int = 0,
    val reported: Boolean = false,
)

/** Un informe ya decidido que falta escribir (o confirmar que se escribió) en el torneo. */
@Serializable
data class QueuedReport(
    val tournament: String,
    val room: String,
    val myUid: String,
    val rival: String,
    val winner: String,
    val shots: Int,
    val hits: Int,
) {
    val report: MatchReport get() = MatchReport(winner, shots, hits)
}

/**
 * Lo que este dispositivo sabe de su partida del torneo, aparte de la partida en línea guardada
 * ([OnlineMatchStore]): el [link] con el torneo y la cola de informes por escribir ([queue]).
 *
 * El informe de una partida se decide una sola vez ([finish]): en la misma escritura la partida
 * queda marcada como informada y el informe entra en la cola, de donde sale recién cuando el
 * servidor contestó ([written]). Así no se repite al girar ni al volver a la pantalla final, y si la
 * app se cierra antes de escribirlo sigue en la cola para la próxima vez que se abra el torneo.
 */
class TournamentMatchStore internal constructor(private val storage: OnlineMatchStore.Storage) {
    private val json = Json { ignoreUnknownKeys = true }

    var link by mutableStateOf(load(KEY_LINK) { json.decodeFromString(TournamentLink.serializer(), it) })
        private set

    var queue by mutableStateOf(load(KEY_QUEUE) { json.decodeFromString(ListSerializer(QueuedReport.serializer()), it) }.orEmpty())
        private set

    /** Empieza (o espera) la partida de [link]. */
    fun begin(link: TournamentLink) {
        this.link = link
        write(sync = true)
    }

    /** La batalla está en curso, con estos tiros y aciertos propios. */
    fun progress(shots: Int, hits: Int) {
        val current = link ?: return
        val next = current.copy(battle = true, shots = shots, hits = hits)
        if (next == current) return
        link = next
        write(sync = !current.battle)
    }

    /**
     * Decide el informe de la partida en curso, con [winner] y los tiros y aciertos guardados. Devuelve
     * null, sin tocar nada, si no hay partida o su informe ya estaba decidido.
     */
    fun finish(winner: String): QueuedReport? {
        val current = link?.takeIf { !it.reported } ?: return null
        val report = QueuedReport(current.tournament, current.room, current.myUid, current.rival, winner, current.shots, current.hits)
        link = current.copy(reported = true)
        queue = queue + report
        write(sync = true)
        return report
    }

    /** La partida en curso terminó para este dispositivo (lo que haya en la cola sigue ahí). */
    fun end() {
        if (link == null) return
        link = null
        write(sync = true)
    }

    /** El servidor contestó por [report] (lo anotó o lo rechazó para siempre). */
    fun written(report: QueuedReport) {
        if (report !in queue) return
        queue = queue - report
        write(sync = true)
    }

    private fun write(sync: Boolean) {
        storage.write(
            mapOf(
                KEY_LINK to link?.let { json.encodeToString(TournamentLink.serializer(), it) },
                KEY_QUEUE to queue.takeIf { it.isNotEmpty() }?.let { json.encodeToString(ListSerializer(QueuedReport.serializer()), it) },
            ),
            sync,
        )
    }

    private fun <T> load(key: String, decode: (String) -> T): T? {
        val text = storage.read(key) ?: return null
        return try {
            decode(text)
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    companion object {
        private const val KEY_LINK = "link"
        private const val KEY_QUEUE = "queue"

        @Volatile private var instance: TournamentMatchStore? = null

        fun get(context: Context): TournamentMatchStore = instance ?: synchronized(this) {
            instance ?: TournamentMatchStore(OnlineMatchStore.preferences(context.applicationContext, "tournament_match")).also { instance = it }
        }
    }
}

/** Cómo terminó una partida del torneo para este dispositivo. */
sealed interface TournamentEnd {
    /** Hay ganador: [report] es el informe a escribir. */
    data class Counted(val report: QueuedReport) : TournamentEnd

    /** Sin ganador: la partida de [link] vuelve a pendiente, para jugarla de nuevo. */
    data class Pending(val link: TournamentLink) : TournamentEnd
}

/**
 * Sigue la partida en vivo de una partida del torneo y decide cómo termina, sin cambiar nada de la
 * partida: solo mira el estado de la sesión. Kotlin puro.
 *
 * - Llega al final: gana quien ganó la partida.
 * - Alguien abandona con la batalla empezada: pierde el que abandona ([leave] de este lado; del
 *   otro, el aviso de abandono o, si no había conexión, la sala borrada antes del plazo).
 * - Abandono durante la colocación, o nadie volvió en el plazo de reconexión: queda pendiente.
 */
class TournamentTracker(private val store: TournamentMatchStore) {

    /**
     * El estado de la sesión cambió. [roomClosed]: la sala ya no existe; [gaveUp]: se borró cuando
     * el otro ya había esperado todo el plazo de reconexión (y no antes, por abandonar).
     */
    fun observe(state: NearbyState, roomClosed: Boolean = false, gaveUp: Boolean = false): TournamentEnd? {
        val link = store.link?.takeIf { !it.reported } ?: return null
        val me = state.me
        when (val stage = state.stage) {
            is Stage.Battle -> if (me != null) {
                val stats = stage.state.stats().of(me)
                store.progress(stats.shots, stats.hits)
            }
            is Stage.Over -> {
                val winner = stage.state.winner ?: return null
                if (me == null) return null
                val stats = stage.state.stats().of(me)
                store.progress(stats.shots, stats.hits)
                return counted(if (winner == me) link.myUid else link.rival)
            }
            Stage.RivalAbandoned -> return if (link.battle) counted(link.myUid) else pending()
            is Stage.Ended -> return pending()
            else -> Unit
        }
        val playing = when (state.stage) {
            Stage.Rules, is Stage.Placing, Stage.Ready, is Stage.Battle -> true
            else -> false
        }
        if (roomClosed && playing && state.link != Link.CONNECTED) {
            // El aviso de abandono no pudo llegar: el otro borró la sala sin conexión entre los dos.
            return if (store.link?.battle == true && !gaveUp) counted(link.myUid) else pending()
        }
        return null
    }

    /** Esta persona sale de la partida (abandona, cancela la espera o vuelve al torneo). */
    fun leave(state: NearbyState?): TournamentEnd? = abandon(inBattle = state?.stage is Stage.Battle)

    /**
     * Abandona la partida sin tenerla abierta (desde el menú, con la partida guardada): cuenta como
     * derrota si la batalla había empezado.
     */
    fun discard(): TournamentEnd? = abandon(inBattle = store.link?.battle == true)

    private fun abandon(inBattle: Boolean): TournamentEnd? {
        val link = store.link ?: return null
        val end = when {
            link.reported -> null
            inBattle -> counted(link.rival)
            else -> TournamentEnd.Pending(link)
        }
        store.end()
        return end
    }

    /**
     * La partida ya no se puede retomar (pasó el plazo o la sala no existe). Si la batalla había
     * empezado y el informe del rival ([rivalReport]) ya dice que perdió, es que abandonó mientras
     * este dispositivo no estaba: se confirma. Si no, queda pendiente.
     */
    fun lost(rivalReport: MatchReport?): TournamentEnd? {
        val link = store.link ?: return null
        val end = when {
            link.reported -> null
            link.battle && rivalReport?.winner == link.myUid -> counted(link.myUid)
            else -> TournamentEnd.Pending(link)
        }
        store.end()
        return end
    }

    private fun counted(winner: String): TournamentEnd? = store.finish(winner)?.let { TournamentEnd.Counted(it) }

    private fun pending(): TournamentEnd? {
        val link = store.link ?: return null
        store.end()
        return TournamentEnd.Pending(link)
    }
}
