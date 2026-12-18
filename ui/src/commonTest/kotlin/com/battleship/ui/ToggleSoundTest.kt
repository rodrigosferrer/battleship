package com.battleship.ui

import com.battleship.Feedback
import com.battleship.Settings
import com.battleship.game.Storage
import com.battleship.theme.FeedbackEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ToggleSoundTest {
    private val storage = object : Storage {
        val values = mutableMapOf("theme" to "paper", "sound" to "true", "vibration" to "true", "player_name" to "Ana")
        override fun readAll() = values.toMap()
        override fun write(values: Map<String, String?>, sync: Boolean) {
            values.forEach { (key, value) -> if (value == null) this.values.remove(key) else this.values[key] = value }
        }
    }
    private val settings = Settings(storage)

    /** Anota si el sonido estaba prendido cada vez que se aplican los ajustes. */
    private val applied = mutableListOf<Boolean>()
    private val feedback = object : Feedback {
        override val canVibrate = true
        override fun play(event: FeedbackEvent) = error("El botón no hace sonar nada")
        override fun applySettings() { applied += settings.current.sound }
        override fun stop() = Unit
    }

    @Test
    fun theChangeIsSavedAndAppliedAndNothingElseChanges() {
        val before = settings.current

        toggleSound(settings, feedback)
        assertEquals(before.copy(sound = false), settings.current)
        assertEquals(before.copy(sound = false), Settings(storage).current, "al volver a abrir la app sigue apagado")

        toggleSound(settings, feedback)
        assertEquals(before, settings.current)
        assertEquals(before, Settings(storage).current)

        assertEquals(listOf(false, true), applied)
    }

    @Test
    fun itStartsFromWhatSettingsChanged() {
        settings.update(settings.current.copy(sound = false))
        toggleSound(settings, feedback)
        assertTrue(settings.current.sound)
        toggleSound(settings, feedback)
        assertFalse(settings.current.sound)
    }
}
