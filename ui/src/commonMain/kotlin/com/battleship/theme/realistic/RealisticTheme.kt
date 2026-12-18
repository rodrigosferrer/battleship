package com.battleship.theme.realistic

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.battleship.res.*
import com.battleship.theme.BattleOutcome
import com.battleship.theme.BattleshipTheme
import com.battleship.theme.BoardCell
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.ShipKind
import com.battleship.theme.ShipOrientation
import com.battleship.theme.ShotOutcome
import com.battleship.theme.SpecialKind
import com.battleship.theme.naval.NavalTheme
import com.battleship.theme.naval.navalTypography
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

/** Realista: mar y barcos de la Segunda Guerra Mundial vistos desde el aire. Efectos, sonidos y letra son los de Naval. */
object RealisticTheme : BattleshipTheme {
    override val name: StringResource = Res.string.theme_realistic
    override val description: StringResource = Res.string.theme_realistic_description
    override val colors: ColorScheme = RealisticPalette.colors
    override val typography: Typography @Composable get() = navalTypography()
    override val fonts = NavalTheme.fonts
    override val images: List<DrawableResource> = listOf(Res.drawable.realistic_sea) + allImages.values

    @Composable
    override fun Background(modifier: Modifier) {
        LoadImages()
        RealisticSea(modifier)
    }

    override fun DrawScope.drawCell(cell: BoardCell) = drawRealisticCell(cell)

    override fun DrawScope.drawShip(kind: ShipKind, orientation: ShipOrientation) = drawWholeShip(kind, orientation)

    @Composable
    override fun ShotEffect(outcome: ShotOutcome, modifier: Modifier, onFinished: () -> Unit) =
        NavalTheme.ShotEffect(outcome, modifier, onFinished)

    @Composable
    override fun SpecialEffect(kind: SpecialKind, modifier: Modifier, onFinished: () -> Unit) =
        NavalTheme.SpecialEffect(kind, modifier, onFinished)

    @Composable
    override fun BattleEffect(outcome: BattleOutcome, modifier: Modifier, onFinished: () -> Unit) =
        NavalTheme.BattleEffect(outcome, modifier, onFinished)

    override fun sound(event: FeedbackEvent): String = NavalTheme.sound(event)

    override fun vibration(event: FeedbackEvent): LongArray = NavalTheme.vibration(event)
}
