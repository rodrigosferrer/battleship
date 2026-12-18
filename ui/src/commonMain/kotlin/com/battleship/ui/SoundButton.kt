package com.battleship.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.battleship.Feedback
import com.battleship.LocalFeedback
import com.battleship.LocalHost
import com.battleship.Settings
import com.battleship.res.*
import org.jetbrains.compose.resources.stringResource

/**
 * Apaga o prende el «Sonido» de Ajustes sin salir de la pantalla. No suena al tocarlo: al volver a
 * prenderlo, lo primero que se oye es lo próximo que pase.
 */
@Composable
internal fun SoundButton() {
    val settings = LocalHost.current.settings
    val feedback = LocalFeedback.current
    val on = settings.current.sound
    IconButton(onClick = { toggleSound(settings, feedback) }, modifier = Modifier.size(48.dp).usableInPause()) {
        Icon(
            if (on) SoundOn else SoundOff,
            contentDescription = stringResource(if (on) Res.string.sound_mute else Res.string.sound_unmute),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

internal fun toggleSound(settings: Settings, feedback: Feedback) {
    settings.update(settings.current.copy(sound = !settings.current.sound))
    feedback.applySettings()
}

// Dibujados acá y no en los recursos: la web los pediría por la red recién al mostrarlos.
private val SoundOn = speaker("SoundOn", "M15.5,9a4,4 0 0 1 0,6M18,6a8,8 0 0 1 0,12")
private val SoundOff = speaker("SoundOff", "M16,9l6,6M22,9l-6,6")

/** Un parlante con [lines] a su derecha. */
private fun speaker(name: String, lines: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(addPathNodes("M3,9v6h4l5,5V4L7,9z"), fill = SolidColor(Color.Black))
        .addPath(addPathNodes(lines), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round)
        .build()
