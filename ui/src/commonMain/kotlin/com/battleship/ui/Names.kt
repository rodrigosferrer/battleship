package com.battleship.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import com.battleship.engine.Player
import com.battleship.game.LocalMatch
import com.battleship.res.*
import com.battleship.ui.game.FitText
import com.battleship.ui.game.label
import com.battleship.ui.game.smallestFit
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Los nombres que pone la app cuando la persona no escribe uno. Se guardan y viajan al otro
 * dispositivo como texto, en el idioma en que se crearon.
 */
internal val DEFAULT_NAMES: Map<String, StringResource> = mapOf(
    "Player" to Res.string.player_default,
    "Jugador" to Res.string.player_default,
    "Player 1" to Res.string.player_one_default,
    "Jugador 1" to Res.string.player_one_default,
    "Player 2" to Res.string.player_two_default,
    "Jugador 2" to Res.string.player_two_default,
)

/** Cómo se muestra un nombre guardado o recibido: los que pone la app, en el idioma elegido. */
@Composable
fun shownName(name: String): String = DEFAULT_NAMES[name]?.let { stringResource(it) } ?: name

/** El nombre de [player]; el de la computadora sale de su nivel y no del texto guardado. */
@Composable
internal fun LocalMatch.shownName(player: Player): String {
    val level = computer?.level.takeIf { player == Player.TWO } ?: return shownName(name(player))
    return stringResource(Res.string.computer_name, stringResource(level.label))
}

/**
 * [text], que lleva [name] adentro. Primero se achica como [FitText]; si ni en el tamaño mínimo entra
 * en [maxLines], se acorta el nombre y no lo demás.
 */
@Composable
internal fun NameText(
    text: String,
    name: String,
    style: TextStyle,
    maxLines: Int,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    onLines: (Int) -> Unit = {},
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val width = Constraints(maxWidth = constraints.maxWidth)
        val smallest = style.smallestFit()
        fun fits(candidate: String) = !measurer.measure(candidate, smallest, maxLines = maxLines, constraints = width).hasVisualOverflow
        val shown = if (name.isEmpty() || fits(text)) text
        else (name.length - 1 downTo 1).asSequence()
            .filterNot { name[it - 1].isHighSurrogate() }
            .map { text.replaceFirst(name, name.take(it).trimEnd() + "…") }
            .firstOrNull(::fits) ?: text
        FitText(
            shown,
            style = style,
            color = color,
            maxLines = maxLines,
            onLines = onLines,
            // El lector de pantalla dice el nombre entero.
            modifier = if (shown == text) Modifier else Modifier.semantics { contentDescription = text },
        )
    }
}
