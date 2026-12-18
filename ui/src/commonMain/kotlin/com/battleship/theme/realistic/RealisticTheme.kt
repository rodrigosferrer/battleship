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

/**
 * Realista: mar y barcos de la Segunda Guerra Mundial vistos desde el aire, con explosiones hechas
 * con fotos de la época y sonidos grabados. La letra es la de Naval.
 */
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
        RealisticShotEffect(outcome, modifier, onFinished)

    @Composable
    override fun SpecialEffect(kind: SpecialKind, modifier: Modifier, onFinished: () -> Unit) =
        RealisticSpecialEffect(kind, modifier, onFinished)

    @Composable
    override fun BattleEffect(outcome: BattleOutcome, modifier: Modifier, onFinished: () -> Unit) =
        RealisticBattleEffect(outcome, modifier, onFinished)

    /** MP3 mono: Android 8.0 y Safari anteriores a la 18.4 no leen Ogg. Ver CREDITS.md. */
    override fun sound(event: FeedbackEvent): String = when (event) {
        FeedbackEvent.Shot -> "files/realistic_shot.mp3"
        FeedbackEvent.Miss -> "files/realistic_miss.mp3"
        FeedbackEvent.Hit -> "files/realistic_hit.mp3"
        FeedbackEvent.Sunk -> "files/realistic_sunk.mp3"
        FeedbackEvent.Victory -> "files/realistic_victory.mp3"
        FeedbackEvent.Defeat -> "files/realistic_defeat.mp3"
        FeedbackEvent.Button -> "files/realistic_button.mp3"
    }

    /** Cada vibración sigue el sonido de su evento. */
    override fun vibration(event: FeedbackEvent): LongArray = when (event) {
        // El clic del interruptor.
        FeedbackEvent.Button -> longArrayOf(0, 12)
        // El cañonazo y su retumbo.
        FeedbackEvent.Shot -> longArrayOf(0, 45, 40, 20)
        // El golpe en el agua y las gotas que caen.
        FeedbackEvent.Miss -> longArrayOf(0, 30, 120, 15, 90, 10)
        // La explosión y su eco.
        FeedbackEvent.Hit -> longArrayOf(0, 120, 50, 60, 80, 30)
        // La explosión grande, la segunda y las burbujas.
        FeedbackEvent.Sunk -> longArrayOf(0, 160, 60, 90, 300, 40, 120, 25, 120, 15)
        // Las notas cortas de la carga de corneta.
        FeedbackEvent.Victory -> longArrayOf(0, 60, 120, 60, 120, 60, 120, 220)
        // Las notas largas del toque de silencio.
        FeedbackEvent.Defeat -> longArrayOf(0, 200, 300, 100, 500, 400)
    }
}
