package com.battleship.theme.minimal

import androidx.compose.foundation.Canvas
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.battleship.res.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.Font
import com.battleship.theme.BattleOutcome
import com.battleship.theme.BattleshipTheme
import com.battleship.theme.BoardCell
import com.battleship.theme.FeedbackEvent
import com.battleship.theme.ShipKind
import com.battleship.theme.ShipOrientation
import com.battleship.theme.ShotOutcome
import com.battleship.theme.SpecialKind

/**
 * Flat, restrained palette: ink and greys on near-white, with one coral accent.
 * The board states are separated by luminance as well as by shape, so they stay
 * distinguishable in grayscale: water ≈ 92%, miss dot ≈ 58%, hit ≈ 50%, ship ≈ 24%, sunk ≈ 10%.
 */
internal object MinimalPalette {
    val paper = Color(0xFFF6F7F9)
    val white = Color(0xFFFFFFFF)
    val ink = Color(0xFF161A23)
    val slate = Color(0xFF353C4A)
    val muted = Color(0xFF5E6675)
    val dot = Color(0xFF8C94A3)
    val line = Color(0xFFD6DAE1)
    val water = Color(0xFFE8EBF0)
    val mist = Color(0xFFEEF0F4)
    val accent = Color(0xFFEF5B3A)
    val accentSoft = Color(0xFFFDE6E0)
    val onAccentSoft = Color(0xFF6E1F0E)
    val error = Color(0xFFC4321B)
}

@Composable
private fun inter() = FontFamily(
    listOf(400, 500, 600, 700).map { weight ->
        Font(
            Res.font.minimal_inter,
            FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    }
)

private fun FontFamily.style(
    size: Int,
    line: Int,
    weight: FontWeight,
    tracking: TextUnit = 0.sp,
) = TextStyle(
    fontFamily = this,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking,
)

private fun minimalTypography(inter: FontFamily) = Typography(
    displayLarge = inter.style(44, 50, FontWeight.Bold, (-1.2).sp),
    displayMedium = inter.style(36, 42, FontWeight.Bold, (-0.8).sp),
    displaySmall = inter.style(30, 36, FontWeight.SemiBold, (-0.5).sp),
    headlineLarge = inter.style(30, 36, FontWeight.SemiBold, (-0.5).sp),
    headlineMedium = inter.style(26, 32, FontWeight.SemiBold, (-0.4).sp),
    headlineSmall = inter.style(22, 28, FontWeight.SemiBold, (-0.2).sp),
    titleLarge = inter.style(19, 26, FontWeight.SemiBold, (-0.2).sp),
    titleMedium = inter.style(16, 22, FontWeight.SemiBold),
    titleSmall = inter.style(14, 20, FontWeight.Medium),
    bodyLarge = inter.style(16, 24, FontWeight.Normal),
    bodyMedium = inter.style(14, 21, FontWeight.Normal),
    bodySmall = inter.style(12, 18, FontWeight.Normal),
    labelLarge = inter.style(14, 20, FontWeight.SemiBold, 0.1.sp),
    labelMedium = inter.style(12, 16, FontWeight.Medium, 0.2.sp),
    labelSmall = inter.style(11, 16, FontWeight.Medium, 0.3.sp),
)

@Composable
private fun minimalTypography(): Typography {
    val inter = inter()
    return remember(inter) { minimalTypography(inter) }
}

// Every role is set explicitly so no Material baseline (purple) leaks into the UI.
private val minimalColors = with(MinimalPalette) {
    lightColorScheme(
        primary = ink,
        onPrimary = white,
        primaryContainer = mist,
        onPrimaryContainer = ink,
        inversePrimary = accentSoft,
        secondary = accent,
        onSecondary = white,
        secondaryContainer = accentSoft,
        onSecondaryContainer = onAccentSoft,
        tertiary = accent,
        onTertiary = white,
        tertiaryContainer = accentSoft,
        onTertiaryContainer = onAccentSoft,
        background = paper,
        onBackground = ink,
        surface = paper,
        onSurface = ink,
        surfaceVariant = mist,
        onSurfaceVariant = Color(0xFF3F4654),
        surfaceTint = ink,
        inverseSurface = ink,
        inverseOnSurface = paper,
        error = error,
        onError = white,
        errorContainer = accentSoft,
        onErrorContainer = onAccentSoft,
        outline = Color(0xFF9AA1AD),
        outlineVariant = line,
        scrim = Color(0xFF000000),
        surfaceBright = white,
        surfaceDim = Color(0xFFE3E6EB),
        surfaceContainerLowest = white,
        surfaceContainerLow = Color(0xFFF9FAFB),
        surfaceContainer = white,
        surfaceContainerHigh = mist,
        surfaceContainerHighest = water,
    )
}

object MinimalTheme : BattleshipTheme {
    override val name: StringResource = Res.string.theme_minimal
    override val description: StringResource = Res.string.minimal_description
    override val colors: ColorScheme = minimalColors
    override val typography: Typography @Composable get() = minimalTypography()
    override val fonts = listOf(Res.font.minimal_inter)

    @Composable
    override fun Background(modifier: Modifier) {
        // Flat paper with one large, barely-there circle: geometry without noise.
        Canvas(modifier) {
            drawRect(MinimalPalette.paper)
            drawCircle(
                MinimalPalette.mist,
                radius = size.width * .62f,
                center = Offset(size.width * 1.04f, size.height * .02f),
            )
        }
    }

    override fun DrawScope.drawCell(cell: BoardCell) = drawMinimalCell(cell)

    override fun DrawScope.drawShip(kind: ShipKind, orientation: ShipOrientation) {
        drawMinimalShip(kind.length, orientation)
    }

    @Composable
    override fun ShotEffect(outcome: ShotOutcome, modifier: Modifier, onFinished: () -> Unit) =
        when (outcome) {
            ShotOutcome.Miss -> MissSplash(modifier, onFinished)
            ShotOutcome.Hit -> HitBurst(modifier, onFinished)
            ShotOutcome.Sunk -> SunkBlast(modifier, onFinished)
        }

    @Composable
    override fun SpecialEffect(kind: SpecialKind, modifier: Modifier, onFinished: () -> Unit) =
        SpecialSweep(kind == SpecialKind.Bomb, modifier, onFinished)

    @Composable
    override fun BattleEffect(outcome: BattleOutcome, modifier: Modifier, onFinished: () -> Unit) =
        when (outcome) {
            BattleOutcome.Victory -> VictorySequence(modifier, onFinished)
            BattleOutcome.Defeat -> DefeatSequence(modifier, onFinished)
        }

    override fun sound(event: FeedbackEvent): String = when (event) {
        FeedbackEvent.Shot -> "files/minimal_shot.wav"
        FeedbackEvent.Miss -> "files/minimal_miss.wav"
        FeedbackEvent.Hit -> "files/minimal_hit.wav"
        FeedbackEvent.Sunk -> "files/minimal_sunk.wav"
        FeedbackEvent.Victory -> "files/minimal_victory.wav"
        FeedbackEvent.Defeat -> "files/minimal_defeat.wav"
        FeedbackEvent.Button -> "files/minimal_button.wav"
    }

    // Short, light taps that follow the rhythm of each sound.
    override fun vibration(event: FeedbackEvent): LongArray = when (event) {
        FeedbackEvent.Button -> longArrayOf(0, 10)
        FeedbackEvent.Shot -> longArrayOf(0, 16)
        FeedbackEvent.Miss -> longArrayOf(0, 22)
        FeedbackEvent.Hit -> longArrayOf(0, 55)
        FeedbackEvent.Sunk -> longArrayOf(0, 45, 95, 45, 95, 120)
        FeedbackEvent.Victory -> longArrayOf(0, 30, 100, 30, 100, 30, 100, 150)
        FeedbackEvent.Defeat -> longArrayOf(0, 150, 70, 110, 110, 260)
    }
}
