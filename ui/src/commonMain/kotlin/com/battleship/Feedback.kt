package com.battleship

import androidx.compose.runtime.staticCompositionLocalOf
import com.battleship.theme.FeedbackEvent

/** El sonido y la vibración de cada evento del juego, según el tema y los ajustes. */
interface Feedback {
    /** Si el dispositivo puede vibrar: si no, los ajustes no muestran «Vibración». */
    val canVibrate: Boolean

    fun play(event: FeedbackEvent)

    /** Corta lo que suena o vibra si los ajustes lo acaban de apagar. */
    fun applySettings()

    fun stop()
}

val LocalFeedback = staticCompositionLocalOf<Feedback> { error("Feedback is missing") }
