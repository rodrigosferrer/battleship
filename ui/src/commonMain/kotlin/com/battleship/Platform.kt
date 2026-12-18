package com.battleship

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Atiende «atrás» (el de Android o el del navegador) mientras está en pantalla y [enabled]. */
@Composable
expect fun BackHandler(enabled: Boolean = true, onBack: () -> Unit)

/**
 * Sin esto, la captura que Android guarda para «Recientes» (y que muestra al volver, antes del
 * primer cuadro) dejaría ver la flota del jugador que estaba jugando.
 */
@Composable
internal expect fun HideFromRecents()

/**
 * Ofrece un texto a otras apps. En un navegador que no comparte, lo copia y avisa en [onCopied] si
 * pudo. La web agrega su dirección al texto.
 */
@Composable
internal expect fun rememberShare(onCopied: (Boolean) -> Unit): (title: String, text: String) -> Unit

/**
 * Hace que los recursos se lean en [language] y no en el idioma del dispositivo. Compose no tiene una
 * forma pública de elegirlo: cada plataforma cambia lo que la app ve como idioma del sistema.
 */
@Composable
internal expect fun ApplyLanguage(language: Language)

/** Si hay una red con internet, al día con los cambios de red. */
@Composable
internal expect fun rememberInternet(): Boolean

/** Si el dispositivo o el navegador piden menos movimiento. */
@Composable
internal expect fun rememberReducedMotion(): Boolean

/** Arrastrar esto desde cerca del borde de la pantalla no dispara el gesto «atrás» de Android. */
internal expect fun Modifier.noBackGesture(): Modifier

/** Milisegundos de un reloj que no cambia con la hora del dispositivo. */
internal expect fun elapsedMs(): Long

internal expect fun logWarning(tag: String, message: String, error: Throwable? = null)
