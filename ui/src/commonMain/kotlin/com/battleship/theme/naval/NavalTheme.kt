package com.battleship.theme.naval

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.battleship.res.*
import org.jetbrains.compose.resources.StringResource
import com.battleship.theme.BattleOutcome
import com.battleship.theme.BattleshipTheme
import com.battleship.theme.BoardCell
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.ShipKind
import com.battleship.theme.ShipOrientation
import com.battleship.theme.ShotOutcome
import com.battleship.theme.SpecialKind

/** Naval moderna: el tema por defecto. Océano oscuro, sonar y acentos de impacto. */
object NavalTheme : BattleshipTheme {
    override val name: StringResource = Res.string.theme_naval
    override val description: StringResource = Res.string.theme_naval_description
    override val colors: ColorScheme = NavalPalette.colors
    override val typography: Typography @Composable get() = navalTypography()
    override val fonts = listOf(
        Res.font.naval_chakra_petch_medium,
        Res.font.naval_chakra_petch_semibold,
        Res.font.naval_chakra_petch_bold,
        Res.font.naval_barlow_regular,
        Res.font.naval_barlow_medium,
        Res.font.naval_barlow_semibold,
    )

    @Composable
    override fun Background(modifier: Modifier) = NavalBackground(modifier)

    override fun DrawScope.drawCell(cell: BoardCell) = drawNavalCell(cell)

    override fun DrawScope.drawShip(kind: ShipKind, orientation: ShipOrientation) {
        drawNavalShip(kind.length, HullFrame(Offset.Zero, size.minDimension, orientation == ShipOrientation.Horizontal))
    }

    @Composable
    override fun ShotEffect(outcome: ShotOutcome, modifier: Modifier, onFinished: () -> Unit) =
        NavalShotEffect(outcome, modifier, onFinished)

    @Composable
    override fun SpecialEffect(kind: SpecialKind, modifier: Modifier, onFinished: () -> Unit) =
        NavalSpecialEffect(kind == SpecialKind.Bomb, modifier, onFinished)

    @Composable
    override fun BattleEffect(outcome: BattleOutcome, modifier: Modifier, onFinished: () -> Unit) =
        NavalBattleEffect(outcome, modifier, onFinished)

    override fun sound(event: FeedbackEvent): String = when (event) {
        FeedbackEvent.Shot -> "files/naval_fx_shot.wav"
        FeedbackEvent.Miss -> "files/naval_fx_miss.wav"
        FeedbackEvent.Hit -> "files/naval_fx_hit.wav"
        FeedbackEvent.Sunk -> "files/naval_fx_sunk.wav"
        FeedbackEvent.Victory -> "files/naval_fx_victory.wav"
        FeedbackEvent.Defeat -> "files/naval_fx_defeat.wav"
        FeedbackEvent.Button -> "files/naval_fx_button.wav"
    }

    // Patrones acompasados con el sonido de cada evento: [espera, vibra, espera, vibra, ...].
    override fun vibration(event: FeedbackEvent): LongArray = when (event) {
        FeedbackEvent.Button -> longArrayOf(0, 10)
        FeedbackEvent.Shot -> longArrayOf(0, 28)
        // Salpicadura: un golpe leve y dos gotas.
        FeedbackEvent.Miss -> longArrayOf(0, 24, 90, 12, 70, 10)
        // Explosión: golpe largo y un rebote.
        FeedbackEvent.Hit -> longArrayOf(0, 110, 60, 40)
        // Explosión, el casco que se parte y las últimas sacudidas.
        FeedbackEvent.Sunk -> longArrayOf(0, 140, 90, 70, 160, 220, 120, 40)
        // Cuatro pings ascendentes y un final sostenido.
        FeedbackEvent.Victory -> longArrayOf(0, 35, 95, 35, 95, 35, 95, 160)
        // Tres pings que caen y un zumbido que se apaga.
        FeedbackEvent.Defeat -> longArrayOf(0, 90, 150, 90, 150, 280)
    }
}
