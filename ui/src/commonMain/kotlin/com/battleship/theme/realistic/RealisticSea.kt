package com.battleship.theme.realistic

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.battleship.rememberReducedMotion
import com.battleship.res.*
import org.jetbrains.compose.resources.imageResource
import kotlin.math.PI
import kotlin.math.sin

/**
 * El mar: la misma foto en dos capas que derivan en direcciones distintas, con un vaivén de oleaje.
 * Cada capa avanza un número entero de fotos por ciclo, así el ciclo no salta al repetirse. Sólo lee
 * la animación al dibujar. Queda quieto si el dispositivo pide menos movimiento.
 */
@Composable
internal fun RealisticSea(modifier: Modifier) {
    val sea = imageResource(Res.drawable.realistic_sea)
    val drift = if (rememberReducedMotion()) null else rememberInfiniteTransition(label = "realistic-sea")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "drift")
    Spacer(modifier.graphicsLayer().drawWithCache {
        val brush = ShaderBrush(ImageShader(sea, TileMode.Repeated, TileMode.Repeated))
        val near = 440.dp.toPx()
        val far = 300.dp.toPx()
        onDrawBehind {
            drawRect(RealisticPalette.Deep)
            // Mientras carga, la web entrega una imagen de 1 × 1.
            if (sea.width == 1) return@onDrawBehind
            val t = drift?.value ?: 0f
            val swell = sin(t * 2 * PI.toFloat() * 10) * 5.dp.toPx()
            waves(brush, near, near / sea.width, Offset(t * near, swell), alpha = .9f)
            waves(brush, far, far / sea.width, Offset(far - t * far, t * far * 2 % far - swell), alpha = .38f)
        }
    })
}

private fun DrawScope.waves(brush: ShaderBrush, tile: Float, scale: Float, offset: Offset, alpha: Float) {
    withTransform({
        translate(offset.x - tile, offset.y - tile)
        scale(scale, scale, Offset.Zero)
    }) {
        drawRect(brush, size = Size((size.width + tile * 2) / scale, (size.height + tile * 2) / scale), alpha = alpha)
    }
}
