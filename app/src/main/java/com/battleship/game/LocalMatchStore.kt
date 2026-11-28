package com.battleship.game

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Partida en un dispositivo en curso. Vive a nivel de proceso para sobrevivir a la recreación de la
 * actividad y se guarda en cada cambio para retomarla si el sistema cierra la app.
 */
class LocalMatchStore private constructor(context: Context) {
    private val storage = context.getSharedPreferences("local_match", Context.MODE_PRIVATE)

    var match by mutableStateOf(load())
        private set

    fun set(value: LocalMatch?) {
        match = value
        val encoded = value?.let(LocalMatchCodec::encode)
        val editor = storage.edit().clear()
        encoded?.forEach { (key, text) -> editor.putString(key, text) }
        editor.apply()
    }

    fun update(transform: (LocalMatch) -> LocalMatch) {
        match?.let { set(transform(it)) }
    }

    fun discard() = set(null)

    /** Partida guardada que se puede continuar desde el menú (las terminadas no cuentan). */
    val resumable: LocalMatch? get() = match?.takeIf { it.phase !is MatchPhase.Finished }

    private fun load(): LocalMatch? {
        val values = storage.all.mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap()
        if (values.isEmpty()) return null
        return LocalMatchCodec.decode(values) ?: run {
            storage.edit().clear().apply()
            null
        }
    }

    companion object {
        @Volatile private var instance: LocalMatchStore? = null

        fun get(context: Context): LocalMatchStore = instance ?: synchronized(this) {
            instance ?: LocalMatchStore(context.applicationContext).also { instance = it }
        }
    }
}
