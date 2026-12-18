package com.battleship.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.FontResource
import org.jetbrains.compose.resources.StringResource

enum class ShipOrientation { Horizontal, Vertical }
enum class ShipPart { Bow, Middle, Stern }

/** El tipo de barco. El crucero y el submarino miden lo mismo: [length] no alcanza para distinguirlos. */
enum class ShipKind(val length: Int) { Carrier(5), Battleship(4), Cruiser(3), Submarine(3), Destroyer(2) }

/**
 * Estado de colocación o selección de una celda, dibujado sobre su contenido.
 * - [Selected]: celda elegida (objetivo de un tiro o barco que se está colocando).
 * - [Invalid]: celda de un barco en una posición que el motor rechaza. Tiene prioridad sobre
 *   [Forbidden].
 * - [Forbidden]: zona prohibida. Agua vecina (diagonales incluidas) a un barco ya colocado
 *   cuando la variante no permite barcos pegados: ahí no puede ir ningún barco. Debe verse
 *   distinta de [Selected] y de [Invalid], y no taparles el agua de fondo.
 * - [Queued]: objetivo marcado «en espera» mientras juega el rival (partida remota); se dispara
 *   en el turno propio. Más tenue que [Selected] y distinguible de ella sin depender del color.
 */
enum class Placement { Normal, Selected, Invalid, Forbidden, Queued }

sealed interface CellContent {
    data object Water : CellContent
    /** Casilla de un barco. [index] es su lugar en el barco: 0 en la proa y `kind.length - 1` en la popa. */
    data class Ship(val kind: ShipKind, val orientation: ShipOrientation, val index: Int) : CellContent {
        val part: ShipPart
            get() = when (index) {
                0 -> ShipPart.Bow
                kind.length - 1 -> ShipPart.Stern
                else -> ShipPart.Middle
            }
    }
    data object Miss : CellContent
    /**
     * Impacto. [ship] es el barco que había en la casilla: solo la llena el tablero propio,
     * que conoce su flota. En el tablero rival es null y el impacto se dibuja sin casco.
     */
    data class Hit(val ship: Ship? = null) : CellContent
    /** Casilla de un barco hundido, en el tablero propio y en el rival. */
    data class Sunk(val ship: Ship) : CellContent
    /**
     * Celda sin disparar que barrió el sonar: [ship] dice si hay parte de un barco. Debe verse
     * distinta de todo lo demás (un barco detectado no es un impacto, el agua barrida no es un
     * agua fallada) y entre sus dos valores, también en el tablero chico.
     */
    data class Scanned(val ship: Boolean) : CellContent
}

data class BoardCell(
    val content: CellContent = CellContent.Water,
    val placement: Placement = Placement.Normal,
)

data class BoardPosition(val row: Int, val column: Int)

enum class FeedbackEvent { Shot, Miss, Hit, Sunk, Victory, Defeat, Button }
enum class ShotOutcome { Miss, Hit, Sunk }
enum class SpecialKind { Sonar, Bomb }
enum class BattleOutcome { Victory, Defeat }

interface BattleshipTheme {
    val name: StringResource
    val description: StringResource
    val colors: ColorScheme
    val typography: Typography @Composable get

    /** Las letras de [typography]. La web las baja, con [images] y los sonidos, cuando la persona elige el tema. */
    val fonts: List<FontResource>

    /** Las imágenes que dibuja el tema, si usa alguna. */
    val images: List<DrawableResource> get() = emptyList()

    @Composable
    fun Background(modifier: Modifier)

    fun DrawScope.drawCell(cell: BoardCell)

    // The frame has an aspect ratio of kind.length:1 or 1:kind.length, respectively.
    // The bow is at the left or top, respectively.
    fun DrawScope.drawShip(kind: ShipKind, orientation: ShipOrientation)

    /**
     * Efecto de un tiro. [modifier] da un área cuadrada de 3×3 celdas cuyo centro es el centro
     * de la celda impactada: el efecto debe nacer en el centro de esa área y medirse con su
     * tamaño (una celda mide un tercio del lado). En los bordes el área se sale del tablero y lo
     * que cae fuera de las celdas se recorta, para no pisar los rótulos. En una salva se lanza un efecto por tiro, todos a la vez.
     */
    @Composable
    fun ShotEffect(outcome: ShotOutcome, modifier: Modifier, onFinished: () -> Unit)

    /**
     * Efecto de un tiro especial, en la misma área de 3×3 celdas que [ShotEffect] centrada en la
     * celda que eligió el jugador: el sonar barre el cuadrado y la bomba marca su cruz (el centro y
     * las cuatro vecinas). Con la bomba se lanzan además los [ShotEffect] de cada celda, a la vez.
     * No debe durar más que el efecto de tiro más largo del tema.
     */
    @Composable
    fun SpecialEffect(kind: SpecialKind, modifier: Modifier, onFinished: () -> Unit)

    /** Efecto de fin de partida; [modifier] cubre el tablero entero. */
    @Composable
    fun BattleEffect(outcome: BattleOutcome, modifier: Modifier, onFinished: () -> Unit)

    /** La ruta del sonido dentro de los recursos compartidos (`files/…`). */
    fun sound(event: FeedbackEvent): String

    // Waveform in milliseconds, starting with the initial delay.
    fun vibration(event: FeedbackEvent): LongArray
}

val LocalBattleshipTheme = staticCompositionLocalOf<BattleshipTheme> {
    error("BattleshipTheme is missing")
}
