package com.battleship.ui

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

/** Dónde están los botones que se usan también con la partida en pausa ([usableInPause]). */
internal class PauseButtons {
    private val inRoot = mutableStateMapOf<Any, Rect>()
    private var origin by mutableStateOf(Offset.Zero)
    var paused by mutableStateOf(false)

    /** Sus áreas dentro de la partida. */
    val areas: List<Rect> get() = inRoot.values.map { it.translate(-origin) }

    fun track(modifier: Modifier) = modifier.onGloballyPositioned { origin = it.positionInRoot() }

    fun place(key: Any, area: Rect) { inRoot[key] = area }

    fun remove(key: Any) { inRoot.remove(key) }
}

internal val LocalPauseButtons = staticCompositionLocalOf<PauseButtons?> { null }

/** Marca un botón que sigue a la vista y responde mientras [pausedExcept] frena lo demás. */
@Composable
internal fun Modifier.usableInPause(): Modifier {
    val buttons = LocalPauseButtons.current ?: return this
    val key = remember { Any() }
    val requester = remember { BringIntoViewRequester() }
    DisposableEffect(buttons) { onDispose { buttons.remove(key) } }
    // Con la pantalla deslizada el botón puede haber quedado afuera, y en pausa no se puede deslizar.
    LaunchedEffect(buttons.paused) { if (buttons.paused) requester.bringIntoView() }
    return bringIntoViewRequester(requester).onGloballyPositioned { buttons.place(key, it.boundsInRoot()) }
}

/** Oscurece el contenido y no deja tocarlo, salvo en [buttons]. */
internal fun Modifier.pausedExcept(buttons: PauseButtons, scrim: Color): Modifier = this
    .drawWithContent {
        drawContent()
        val free = Path().apply { buttons.areas.forEach(::addRect) }
        clipPath(free, ClipOp.Difference) { drawRect(scrim) }
    }
    .pointerInput(buttons) {
        awaitPointerEventScope {
            while (true) {
                val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                if (changes.any { change -> buttons.areas.none { change.position in it } }) changes.forEach { it.consume() }
            }
        }
    }
