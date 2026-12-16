package com.battleship.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Partida en un dispositivo en curso. Vive a nivel de proceso para sobrevivir a la recreación de la
 * actividad y se guarda en cada cambio para retomarla si el sistema cierra la app.
 */
class LocalMatchStore(private val storage: Storage) {
    var match by mutableStateOf(load())
        private set

    fun set(value: LocalMatch?) {
        match = value
        replace(value?.let(LocalMatchCodec::encode).orEmpty())
    }

    fun update(transform: (LocalMatch) -> LocalMatch) {
        match?.let { set(transform(it)) }
    }

    fun discard() = set(null)

    /** Vuelve a leer lo guardado: en la web pudo cambiarlo otra pestaña. */
    fun reload() {
        match = load()
    }

    /** Partida guardada que se puede continuar desde el menú (las terminadas no cuentan). */
    val resumable: LocalMatch? get() = match?.takeIf { it.phase !is MatchPhase.Finished }

    private fun load(): LocalMatch? {
        val values = storage.readAll()
        if (values.isEmpty()) return null
        return LocalMatchCodec.decode(values) ?: run {
            replace(emptyMap())
            null
        }
    }

    /** Deja guardado solo [values]. */
    private fun replace(values: Map<String, String>) = storage.write(storage.readAll().mapValues { null } + values)

    companion object
}
