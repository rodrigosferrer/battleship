package com.battleship.online

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Una partida del torneo abierta: la partida en línea [game] y de qué partida del torneo es. */
class TournamentPlay internal constructor(
    val game: OnlineGame,
    val tournament: String,
    val rival: String,
    val rivalName: String,
) {
    /** Cómo terminó, cuando ya se sabe: con resultado para el torneo o pendiente. */
    var end by mutableStateOf<TournamentEnd?>(null)
        internal set
}

/**
 * Escribe los informes de la cola de [store] que son de la cuenta de [service] y suelta la sala de
 * cada partida. Un informe sale de la cola cuando el servidor contestó: lo anotó o lo rechazó (el
 * torneo se cerró y ese resultado ya no suma, o se borró). Sin respuesta, queda para la próxima.
 */
suspend fun flushReports(service: TournamentService, store: TournamentMatchStore) {
    for (queued in store.queue) {
        if (queued.myUid != service.myUid) continue
        try {
            service.report(queued.tournament, queued.rival, queued.report)
            store.written(queued)
            service.release(queued.tournament, queued.rival, queued.room)
        } catch (e: TimeoutCancellationException) {
            return
        } catch (e: OnlineException) {
            return
        }
    }
}

/**
 * La partida del torneo en curso: la partida en vivo es la del modo en línea ([OnlineGames]), sin
 * cambios; acá solo se la sigue ([TournamentTracker]) para anotar su resultado en el torneo. Vive a
 * nivel de proceso, como [OnlineGames]: el informe se decide aunque la pantalla se esté recreando.
 */
object TournamentGames {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val writing = Mutex()
    private var watcher: Job? = null
    private var service: TournamentService? = null
    private var store: TournamentMatchStore? = null

    var current by mutableStateOf<TournamentPlay?>(null)
        private set

    /** La partida del torneo abierta, si es la partida en línea en curso. */
    val playing: TournamentPlay? get() = current?.takeIf { it.game === OnlineGames.game }

    /** Abre la partida contra [rival] del torneo [tournament] en [room] (ya creada o ya unido). */
    fun open(
        backend: OnlineBackend,
        service: TournamentService,
        store: TournamentMatchStore,
        online: OnlineMatchStore,
        tournament: String,
        rival: TournamentPlayer,
        room: Room,
        playerName: String,
    ) {
        store.begin(TournamentLink(tournament, room.code, room.myUid, rival.uid, rival.name))
        val game = OnlineGames.open(backend, room, playerName, online)
        start(TournamentPlay(game, tournament, rival.uid, rival.name), service, store)
    }

    /** Vuelve a la partida guardada [saved], que es la del [TournamentMatchStore.link] de [store]. */
    fun resume(
        backend: OnlineBackend,
        service: TournamentService,
        store: TournamentMatchStore,
        online: OnlineMatchStore,
        saved: SavedOnlineMatch,
        room: Room,
        remainingMs: Long,
    ) {
        val link = store.link ?: return
        val game = OnlineGames.resume(backend, saved, room, remainingMs, online)
        start(TournamentPlay(game, link.tournament, link.rival, link.rivalName), service, store)
    }

    private fun start(play: TournamentPlay, service: TournamentService, store: TournamentMatchStore) {
        this.service = service
        this.store = store
        current = play
        val tracker = TournamentTracker(store)
        watcher?.cancel()
        watcher = scope.launch {
            combine(play.game.session.state, play.game.transport.roomClosed) { state, closed -> state to closed }
                .collect { (state, closed) ->
                    val gaveUp = play.game.transport.downWhenClosedMs >= ONLINE_RECONNECT_WINDOW_MS - GAVE_UP_MARGIN_MS
                    tracker.observe(state, closed, gaveUp)?.let { ended(play, it, service, store) }
                }
        }
    }

    /**
     * Sale de la partida del torneo: abandonar con la batalla empezada cuenta como derrota; antes,
     * o al cancelar la espera, la partida vuelve a pendiente. Cierra la partida en línea.
     */
    fun leave() {
        val play = current
        val service = service
        val store = store
        watcher?.cancel()
        watcher = null
        current = null
        if (play != null && service != null && store != null && play.game === OnlineGames.game) {
            TournamentTracker(store).leave(play.game.session.state.value)?.let { ended(play, it, service, store) }
        }
        OnlineGames.close()
    }

    /**
     * Descarta desde el menú la partida guardada, que es del torneo: como abandonarla. Devuelve
     * false si la partida guardada no es de un torneo (y no hace nada).
     */
    fun discardSaved(store: TournamentMatchStore, online: OnlineMatchStore, backend: OnlineBackend?): Boolean {
        val link = active(store, online) ?: return false
        if (current != null) {
            this.store = store
            if (service == null && backend != null) service = TournamentService(backend)
            leave()
        } else {
            val end = TournamentTracker(store).discard()
            val service = backend?.let { TournamentService(it) }
            if (service != null && service.myUid == link.myUid && end != null) apply(end, service, store)
        }
        OnlineGames.discardSaved(online, backend)
        return true
    }

    /**
     * El enlace de [store], si su partida sigue en curso en este dispositivo: abierta, o guardada
     * para volver a ella.
     */
    fun active(store: TournamentMatchStore, online: OnlineMatchStore): TournamentLink? =
        store.link?.takeIf { OnlineGames.game?.room?.code == it.room || online.saved?.code == it.room }

    /**
     * Pone al día lo que este dispositivo le debe al torneo, al abrirlo: cierra la partida a la que
     * ya no puede volver (pendiente, salvo que el rival ya haya informado que la perdió), escribe los
     * informes que quedaron en la cola y limpia lo que haya quedado de partidas viejas. No toca la
     * partida que la misma cuenta juega en otro dispositivo ([TournamentService.tidy]).
     */
    suspend fun settle(service: TournamentService, rooms: RoomService, store: TournamentMatchStore, online: OnlineMatchStore, tournament: Tournament) {
        val uid = service.myUid ?: return
        val link = store.link
        val active = active(store, online)
        try {
            if (link != null && active == null) {
                if (link.myUid != uid) store.end()
                else {
                    val theirs = (if (link.tournament == tournament.code) tournament else service.fetch(link.tournament))
                        ?.reports?.get(link.rival)?.get(link.myUid)
                    val end = TournamentTracker(store).lost(theirs)
                    if (end is TournamentEnd.Pending) service.release(link.tournament, link.rival, link.room)
                }
            }
            writing.withLock { flushReports(service, store) }
            if (tournament.player(uid) != null) {
                service.tidy(
                    tournament,
                    rooms,
                    known = setOfNotNull(online.lastRoom, link?.room),
                    keep = active?.takeIf { it.tournament == tournament.code && it.myUid == uid }?.rival,
                )
            }
        } catch (e: TimeoutCancellationException) {
            // Sin respuesta del servidor: queda para la próxima vez que se abra el torneo.
        } catch (e: OnlineException) {
        }
    }

    private fun ended(play: TournamentPlay, end: TournamentEnd, service: TournamentService, store: TournamentMatchStore) {
        play.end = end
        apply(end, service, store)
    }

    private fun apply(end: TournamentEnd, service: TournamentService, store: TournamentMatchStore) {
        scope.launch {
            try {
                when (end) {
                    is TournamentEnd.Counted -> writing.withLock { flushReports(service, store) }
                    is TournamentEnd.Pending -> service.release(end.link.tournament, end.link.rival, end.link.room)
                }
            } catch (e: TimeoutCancellationException) {
                // Sin conexión: se pone al día al volver a abrir el torneo.
            } catch (e: CancellationException) {
                throw e
            } catch (e: OnlineException) {
            }
        }
    }

    /** Margen entre el plazo de reconexión de los dos lados: cada uno nota el corte en otro momento. */
    const val GAVE_UP_MARGIN_MS = 30_000L
}
