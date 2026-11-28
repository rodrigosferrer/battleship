package com.battleship.theme

import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope

enum class ShipOrientation { Horizontal, Vertical }
enum class ShipPart { Bow, Middle, Stern }
enum class Placement { Normal, Selected, Invalid }

sealed interface CellContent {
    data object Water : CellContent
    data class Ship(val orientation: ShipOrientation, val part: ShipPart) : CellContent
    data object Miss : CellContent
    data object Hit : CellContent
    data object Sunk : CellContent
}

data class BoardCell(
    val content: CellContent = CellContent.Water,
    val placement: Placement = Placement.Normal,
)

data class BoardPosition(val row: Int, val column: Int)

enum class FeedbackEvent { Shot, Miss, Hit, Sunk, Victory, Defeat, Button }
enum class ShotOutcome { Miss, Hit, Sunk }
enum class BattleOutcome { Victory, Defeat }

interface BattleshipTheme {
    @get:StringRes val name: Int
    @get:StringRes val description: Int
    val colors: ColorScheme
    val typography: Typography

    @Composable
    fun Background(modifier: Modifier)

    fun DrawScope.drawCell(cell: BoardCell)

    // The frame has an aspect ratio of length:1 or 1:length, respectively.
    // The bow is at the left or top, respectively.
    fun DrawScope.drawShip(length: Int, orientation: ShipOrientation)

    @Composable
    fun ShotEffect(outcome: ShotOutcome, modifier: Modifier, onFinished: () -> Unit)

    @Composable
    fun BattleEffect(outcome: BattleOutcome, modifier: Modifier, onFinished: () -> Unit)

    @RawRes fun sound(event: FeedbackEvent): Int

    // Waveform in milliseconds, starting with the initial delay.
    fun vibration(event: FeedbackEvent): LongArray
}

val LocalBattleshipTheme = staticCompositionLocalOf<BattleshipTheme> {
    error("BattleshipTheme is missing")
}
