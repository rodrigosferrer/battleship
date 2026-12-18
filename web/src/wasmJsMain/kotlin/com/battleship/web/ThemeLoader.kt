package com.battleship.web

import com.battleship.theme.BattleshipTheme
import com.battleship.theme.FeedbackEvent
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.getDrawableResourceBytes
import org.jetbrains.compose.resources.getFontResourceBytes
import org.jetbrains.compose.resources.getSystemResourceEnvironment

/**
 * Baja las letras, las imágenes y los sonidos de [theme]. Falla si algo no llega. Compose guarda las
 * letras y las imágenes mientras la página está abierta: al dibujar el tema no las vuelve a pedir.
 */
@OptIn(ExperimentalResourceApi::class)
suspend fun loadTheme(theme: BattleshipTheme, feedback: WebFeedback): Unit = coroutineScope {
    val environment = getSystemResourceEnvironment()
    theme.fonts.forEach { launch { getFontResourceBytes(environment, it) } }
    theme.images.forEach { launch { getDrawableResourceBytes(environment, it) } }
    FeedbackEvent.entries.map(theme::sound).distinct().forEach { launch { feedback.load(it) } }
}
