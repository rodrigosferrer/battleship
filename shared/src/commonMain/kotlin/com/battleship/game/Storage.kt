package com.battleship.game

/** Dónde guarda cada plataforma una colección de textos con nombre (en Android, unas SharedPreferences). */
interface Storage {
    fun readAll(): Map<String, String>

    /** Escribe cada valor; null borra su clave. Con [sync] vuelve cuando ya quedó guardado. */
    fun write(values: Map<String, String?>, sync: Boolean = false)

    fun read(key: String): String? = readAll()[key]
}
