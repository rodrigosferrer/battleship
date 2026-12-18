package com.battleship.theme.paper

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.battleship.res.*
import org.jetbrains.compose.resources.Font
import com.battleship.theme.BattleOutcome
import com.battleship.theme.BattleshipTheme
import com.battleship.theme.BoardCell
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.ShipKind
import com.battleship.theme.ShipOrientation
import com.battleship.theme.ShotOutcome
import com.battleship.theme.SpecialKind

@Composable
private fun kalam() = FontFamily(Font(Res.font.paper_kalam_bold, FontWeight.Bold))

@Composable
private fun patrickHand() = FontFamily(Font(Res.font.paper_patrick_hand, FontWeight.Normal))

// Both fonts ship a single weight; every style asks for exactly that weight so Android never fakes bold.
// Kalam has tall ascenders, so line heights leave room for wrapping at large font scales.
private fun TextStyle.hand(size: TextUnit, line: TextUnit, family: FontFamily, weight: FontWeight = FontWeight.Normal) = copy(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size,
    lineHeight = line,
    letterSpacing = 0.sp,
)

@Composable
private fun paperTypography(): Typography {
    val kalam = kalam()
    val patrickHand = patrickHand()
    return remember(kalam, patrickHand) { paperTypography(kalam, patrickHand) }
}

private fun paperTypography(kalam: FontFamily, patrickHand: FontFamily) = Typography().run {
    copy(
        displayLarge = displayLarge.hand(46.sp, 60.sp, kalam, FontWeight.Bold),
        displayMedium = displayMedium.hand(38.sp, 50.sp, kalam, FontWeight.Bold),
        displaySmall = displaySmall.hand(32.sp, 42.sp, kalam, FontWeight.Bold),
        headlineLarge = headlineLarge.hand(30.sp, 40.sp, kalam, FontWeight.Bold),
        headlineMedium = headlineMedium.hand(27.sp, 36.sp, kalam, FontWeight.Bold),
        headlineSmall = headlineSmall.hand(24.sp, 32.sp, kalam, FontWeight.Bold),
        titleLarge = titleLarge.hand(21.sp, 28.sp, kalam, FontWeight.Bold),
        titleMedium = titleMedium.hand(18.sp, 25.sp, kalam, FontWeight.Bold),
        titleSmall = titleSmall.hand(16.sp, 22.sp, kalam, FontWeight.Bold),
        bodyLarge = bodyLarge.hand(19.sp, 25.sp, patrickHand),
        bodyMedium = bodyMedium.hand(17.sp, 23.sp, patrickHand),
        bodySmall = bodySmall.hand(15.sp, 20.sp, patrickHand),
        labelLarge = labelLarge.hand(18.sp, 23.sp, patrickHand),
        labelMedium = labelMedium.hand(15.sp, 19.sp, patrickHand),
        labelSmall = labelSmall.hand(13.sp, 17.sp, patrickHand),
    )
}

object PaperTheme : BattleshipTheme {
    override val name = Res.string.theme_paper
    override val description = Res.string.paper_description

    override val colors: ColorScheme = lightColorScheme(
        primary = PaperInk.ink,
        onPrimary = PaperInk.paper,
        primaryContainer = Color(0xFFDCE4F6),
        onPrimaryContainer = PaperInk.ink,
        secondary = PaperInk.graphite,
        onSecondary = PaperInk.paper,
        tertiary = PaperInk.redPencil,
        background = PaperInk.paper,
        onBackground = PaperInk.text,
        surface = PaperInk.paper,
        onSurface = PaperInk.text,
        surfaceVariant = PaperInk.paperShade,
        surfaceTint = Color.Transparent,
        surfaceBright = PaperInk.paper,
        surfaceDim = PaperInk.paperShade,
        surfaceContainerLowest = PaperInk.paper,
        surfaceContainerLow = Color(0xFFF4EDD9),
        surfaceContainer = Color(0xFFF1E9D3),
        surfaceContainerHigh = Color(0xFFEEE5CC),
        surfaceContainerHighest = PaperInk.paperShade,
        inverseSurface = PaperInk.text,
        inverseOnSurface = PaperInk.paper,
        inversePrimary = Color(0xFFB4C5F0),
        secondaryContainer = Color(0xFFE4E2DA),
        onSecondaryContainer = PaperInk.graphite,
        onSurfaceVariant = Color(0xFF4A4B57),
        outline = PaperInk.graphite,
        outlineVariant = PaperInk.rule,
        error = PaperInk.redPencil,
    )

    override val typography: Typography @Composable get() = paperTypography()
    override val fonts = listOf(Res.font.paper_kalam_bold, Res.font.paper_patrick_hand)

    /** Squared notebook sheet: printed blue grid, red margin, paper fibres and specks. */
    @Composable
    override fun Background(modifier: Modifier) {
        Spacer(modifier.graphicsLayer().drawWithCache {
            val step = 22.dp.toPx()
            val margin = 12.dp.toPx()
            val density = (size.width * size.height / (14.dp.toPx() * 14.dp.toPx())).toInt().coerceAtMost(6000)
            val specks = List(density) {
                Offset((noise(7, it) + 1) / 2 * size.width, (noise(11, it) + 1) / 2 * size.height)
            }
            val fibres = List(density / 6) {
                val start = Offset((noise(13, it) + 1) / 2 * size.width, (noise(17, it) + 1) / 2 * size.height)
                start to start + Offset(noise(19, it) * 9.dp.toPx(), noise(23, it) * 3.dp.toPx())
            }
            val vignette = Brush.radialGradient(
                0f to Color.Transparent, .75f to Color.Transparent, 1f to PaperInk.paperShade.copy(alpha = .9f),
                center = Offset(size.width / 2, size.height * .45f),
                radius = maxOf(size.width, size.height) * .75f,
            )
            onDrawBehind {
                drawRect(PaperInk.paper)
                drawPoints(specks, PointMode.Points, PaperInk.graphite.copy(alpha = .1f), 1.4f, StrokeCap.Round)
                fibres.forEach { (a, b) -> drawLine(PaperInk.paperShade, a, b, 1.2f) }
                var x = step / 2
                while (x < size.width) {
                    drawLine(PaperInk.rule.copy(alpha = .38f), Offset(x, 0f), Offset(x, size.height), 1f)
                    x += step
                }
                var y = step / 2
                while (y < size.height) {
                    drawLine(PaperInk.rule.copy(alpha = .38f), Offset(0f, y), Offset(size.width, y), 1f)
                    y += step
                }
                drawLine(PaperInk.margin.copy(alpha = .7f), Offset(margin, 0f), Offset(margin, size.height), 1.5f)
                drawRect(vignette)
            }
        })
    }

    override fun DrawScope.drawCell(cell: BoardCell) = drawPaperCell(cell)

    override fun DrawScope.drawShip(kind: ShipKind, orientation: ShipOrientation) {
        drawWholeShip(kind.length, orientation)
    }

    @Composable
    override fun ShotEffect(outcome: ShotOutcome, modifier: Modifier, onFinished: () -> Unit) =
        PaperShotEffect(outcome, modifier, onFinished)

    @Composable
    override fun SpecialEffect(kind: SpecialKind, modifier: Modifier, onFinished: () -> Unit) =
        PaperSpecialEffect(kind == SpecialKind.Bomb, modifier, onFinished)

    @Composable
    override fun BattleEffect(outcome: BattleOutcome, modifier: Modifier, onFinished: () -> Unit) =
        PaperBattleEffect(outcome, modifier, onFinished)

    override fun sound(event: FeedbackEvent): String = when (event) {
        FeedbackEvent.Shot -> "files/paper_shot.wav"
        FeedbackEvent.Miss -> "files/paper_miss.wav"
        FeedbackEvent.Hit -> "files/paper_hit.wav"
        FeedbackEvent.Sunk -> "files/paper_sunk.wav"
        FeedbackEvent.Victory -> "files/paper_victory.wav"
        FeedbackEvent.Defeat -> "files/paper_defeat.wav"
        FeedbackEvent.Button -> "files/paper_button.wav"
    }

    // Each pattern mimics its gesture: a tap, a dot, two strokes of an X, a scratch-out with a crumple,
    // a stamp with a flourish, a slow crumpled sheet.
    override fun vibration(event: FeedbackEvent): LongArray = when (event) {
        FeedbackEvent.Button -> longArrayOf(0, 8)
        FeedbackEvent.Shot -> longArrayOf(0, 18)
        FeedbackEvent.Miss -> longArrayOf(30, 22, 60, 10)
        FeedbackEvent.Hit -> longArrayOf(0, 45, 70, 55)
        FeedbackEvent.Sunk -> longArrayOf(0, 28, 26, 28, 26, 28, 26, 28, 120, 90, 40, 60)
        FeedbackEvent.Victory -> longArrayOf(0, 30, 50, 30, 50, 30, 220, 140)
        FeedbackEvent.Defeat -> longArrayOf(0, 160, 110, 160, 150, 280)
    }
}
