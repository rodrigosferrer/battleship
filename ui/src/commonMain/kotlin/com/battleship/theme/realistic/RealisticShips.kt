package com.battleship.theme.realistic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.battleship.res.*
import com.battleship.theme.CellContent
import com.battleship.theme.ShipKind
import com.battleship.theme.ShipOrientation
import com.battleship.theme.ShipOrientation.Horizontal
import com.battleship.theme.ShipOrientation.Vertical
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.imageResource
import kotlin.math.ceil

internal data class ShipImage(val kind: ShipKind, val orientation: ShipOrientation, val sunk: Boolean)

/**
 * Cada imagen mide la eslora × 1 casilla (1 × la eslora en vertical), con la proa a la izquierda o arriba.
 * La vertical no es la horizontal girada: la luz viene de arriba a la izquierda en las dos.
 */
internal val shipImages: Map<ShipImage, DrawableResource> = mapOf(
    ShipImage(ShipKind.Carrier, Horizontal, false) to Res.drawable.realistic_carrier_h,
    ShipImage(ShipKind.Carrier, Vertical, false) to Res.drawable.realistic_carrier_v,
    ShipImage(ShipKind.Carrier, Horizontal, true) to Res.drawable.realistic_carrier_sunk_h,
    ShipImage(ShipKind.Carrier, Vertical, true) to Res.drawable.realistic_carrier_sunk_v,
    ShipImage(ShipKind.Battleship, Horizontal, false) to Res.drawable.realistic_battleship_h,
    ShipImage(ShipKind.Battleship, Vertical, false) to Res.drawable.realistic_battleship_v,
    ShipImage(ShipKind.Battleship, Horizontal, true) to Res.drawable.realistic_battleship_sunk_h,
    ShipImage(ShipKind.Battleship, Vertical, true) to Res.drawable.realistic_battleship_sunk_v,
    ShipImage(ShipKind.Cruiser, Horizontal, false) to Res.drawable.realistic_cruiser_h,
    ShipImage(ShipKind.Cruiser, Vertical, false) to Res.drawable.realistic_cruiser_v,
    ShipImage(ShipKind.Cruiser, Horizontal, true) to Res.drawable.realistic_cruiser_sunk_h,
    ShipImage(ShipKind.Cruiser, Vertical, true) to Res.drawable.realistic_cruiser_sunk_v,
    ShipImage(ShipKind.Submarine, Horizontal, false) to Res.drawable.realistic_submarine_h,
    ShipImage(ShipKind.Submarine, Vertical, false) to Res.drawable.realistic_submarine_v,
    ShipImage(ShipKind.Submarine, Horizontal, true) to Res.drawable.realistic_submarine_sunk_h,
    ShipImage(ShipKind.Submarine, Vertical, true) to Res.drawable.realistic_submarine_sunk_v,
    ShipImage(ShipKind.Destroyer, Horizontal, false) to Res.drawable.realistic_destroyer_h,
    ShipImage(ShipKind.Destroyer, Vertical, false) to Res.drawable.realistic_destroyer_v,
    ShipImage(ShipKind.Destroyer, Horizontal, true) to Res.drawable.realistic_destroyer_sunk_h,
    ShipImage(ShipKind.Destroyer, Vertical, true) to Res.drawable.realistic_destroyer_sunk_v,
)

/**
 * Las imágenes ya decodificadas, cada una en tamaño completo, a la mitad y a un cuarto. La clave es
 * un [ShipImage] o un [Mark]. Son estado: dibujar una casilla no puede cargar recursos, y en la web
 * llegan después del primer cuadro.
 */
private val loaded = mutableStateMapOf<Any, List<ImageBitmap>>()

/** Las imágenes del tema: barcos, marcas de casilla y efectos. */
internal val allImages: Map<Any, DrawableResource> = shipImages + markImages + effectImages

@Composable
internal fun LoadImages() = allImages.forEach { (key, resource) ->
    val image = imageResource(resource)
    val sizes = remember(image) {
        // Mientras carga, la web entrega una imagen de 1 × 1.
        if (image.width == 1) null else image.half().let { listOf(image, it, it.half()) }
    }
    SideEffect { if (sizes != null && loaded[key] !== sizes) loaded[key] = sizes }
}

/** En la flota chica, reducir la imagen completa de una sola vez dejaría el casco con dientes en Android. */
private fun ImageBitmap.half(): ImageBitmap {
    val source = this
    return ImageBitmap(width / 2, height / 2).also {
        Canvas(it).drawImageRect(
            source,
            dstSize = IntSize(it.width, it.height),
            paint = Paint().apply { filterQuality = FilterQuality.Low },
        )
    }
}

/** El tramo del barco que cae en esta casilla. */
internal fun DrawScope.drawShipPart(ship: CellContent.Ship, sunk: Boolean) {
    val image = image(ShipImage(ship.kind, ship.orientation, sunk)) ?: return
    val side = minOf(image.width, image.height)
    val offset = if (ship.orientation == Horizontal) IntOffset(ship.index * side, 0) else IntOffset(0, ship.index * side)
    drawImage(image, offset, IntSize(side, side), dstSize = wholeSize(), filterQuality = FilterQuality.Low)
}

internal fun DrawScope.drawWholeShip(kind: ShipKind, orientation: ShipOrientation) {
    val image = image(ShipImage(kind, orientation, sunk = false)) ?: return
    drawImage(image, dstSize = wholeSize(), filterQuality = FilterQuality.Low)
}

internal fun DrawScope.image(key: Any): ImageBitmap? = image(key, size.minDimension)

/** El tamaño más chico que todavía cubre [side] píxeles. */
internal fun image(key: Any, side: Float): ImageBitmap? =
    loaded[key]?.let { sizes -> sizes.lastOrNull { minOf(it.width, it.height) >= side } ?: sizes.first() }

internal fun DrawScope.wholeSize() = IntSize(ceil(size.width).toInt(), ceil(size.height).toInt())
