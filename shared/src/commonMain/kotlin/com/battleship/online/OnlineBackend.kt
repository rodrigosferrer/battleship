package com.battleship.online

/** Lo que cada plataforma pone para jugar en línea: la base de datos, la cuenta y el reloj. */
class OnlineBackend(
    val database: OnlineDatabase,
    /** El uid de la cuenta con sesión iniciada, o null sin sesión. */
    val uid: () -> String?,
    val clock: GameClock,
)

interface GameClock {
    /** Hora de pared, en ms desde 1970. */
    fun now(): Long

    /** Tiempo transcurrido en ms, que no salta al cambiar la hora y sigue contando con el dispositivo dormido. */
    fun elapsed(): Long
}
