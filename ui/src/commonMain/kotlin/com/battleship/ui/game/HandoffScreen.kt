package com.battleship.ui.game

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.battleship.res.*
import kotlinx.coroutines.delay

/** Evita que un toque de quien acaba de jugar baje la pantalla por accidente. */
private const val ARM_DELAY_MS = 700L

/**
 * Pantalla para pasar el dispositivo. Reemplaza a los tableros (no los tapa), así un lector de
 * pantalla tampoco puede leerlos. Solo avanza cuando se la toca.
 */
@Composable
internal fun HandoffScreen(playerName: String, placing: Boolean, onReveal: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(ARM_DELAY_MS)
        armed = true
    }
    val hintAlpha by animateFloatAsState(if (armed) 1f else 0f, label = "handoff hint")
    val tapLabel = stringResource(Res.string.handoff_tap, playerName)
    Box(
        Modifier.fillMaxSize().clickable(
            enabled = armed,
            onClickLabel = tapLabel,
            role = Role.Button,
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onReveal,
        ).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Con desplazamiento: en horizontal no siempre entra todo, y tocar sigue bajando la pantalla.
        Column(
            Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Image(
                painter = painterResource(Res.drawable.battleship_mark),
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
            )
            Text(
                stringResource(Res.string.handoff_title, playerName),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(if (placing) Res.string.handoff_place else Res.string.handoff_battle),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(Res.string.handoff_hidden),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                tapLabel,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 24.dp).alpha(hintAlpha),
            )
        }
    }
}
