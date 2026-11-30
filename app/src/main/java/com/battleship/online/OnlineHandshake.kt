package com.battleship.online

import com.battleship.nearby.NearbySession
import com.battleship.nearby.Role
import com.battleship.nearby.Stage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Pone a [session] (creada sobre un [RoomTransport] de [room]) a jugar en la sala: el anfitrión
 * «crea la partida» con las reglas de la sala y el invitado «busca» y se une a la única partida
 * que hay. El código de verificación es el de la sala, que los dos ya conocen, así que el saludo
 * se acepta solo. Devuelve el trabajo que lo hace; cancelarlo no corta la sesión.
 */
fun NearbySession.playInRoom(room: Room, scope: CoroutineScope): Job {
    if (room.role == Role.HOST) host(room.config) else browse()
    return scope.launch {
        state.collect { state ->
            when (val stage = state.stage) {
                is Stage.Browsing -> stage.games.firstOrNull()?.let(::join)
                is Stage.Verifying -> if (!stage.accepted) acceptConnection()
                else -> Unit
            }
        }
    }
}
