package com.battleship.theme.naval

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.battleship.res.*
import org.jetbrains.compose.resources.Font

// Chakra Petch: títulos y coordenadas, de trazo técnico. Barlow: lectura cómoda.
@Composable
private fun chakraPetch() = FontFamily(
    Font(Res.font.naval_chakra_petch_medium, FontWeight.Medium),
    Font(Res.font.naval_chakra_petch_semibold, FontWeight.SemiBold),
    Font(Res.font.naval_chakra_petch_bold, FontWeight.Bold),
)

@Composable
private fun barlow() = FontFamily(
    Font(Res.font.naval_barlow_regular, FontWeight.Normal),
    Font(Res.font.naval_barlow_medium, FontWeight.Medium),
    Font(Res.font.naval_barlow_semibold, FontWeight.SemiBold),
)

private fun TextStyle.technical(family: FontFamily, weight: FontWeight, spacing: Float = 0f) =
    copy(fontFamily = family, fontWeight = weight, letterSpacing = spacing.em)

private fun TextStyle.reading(family: FontFamily, weight: FontWeight = FontWeight.Normal) =
    copy(fontFamily = family, fontWeight = weight, letterSpacing = .01.em)

@Composable
internal fun navalTypography(): Typography {
    val titles = chakraPetch()
    val text = barlow()
    return remember(titles, text) { navalTypography(titles, text) }
}

private fun navalTypography(titles: FontFamily, text: FontFamily): Typography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.technical(titles, FontWeight.Bold, -.01f)
            .copy(fontSize = 46.sp, lineHeight = 50.sp),
        displayMedium = base.displayMedium.technical(titles, FontWeight.Bold),
        displaySmall = base.displaySmall.technical(titles, FontWeight.SemiBold),
        headlineLarge = base.headlineLarge.technical(titles, FontWeight.Bold),
        headlineMedium = base.headlineMedium.technical(titles, FontWeight.Bold, .01f),
        headlineSmall = base.headlineSmall.technical(titles, FontWeight.SemiBold),
        titleLarge = base.titleLarge.technical(titles, FontWeight.SemiBold, .01f),
        titleMedium = base.titleMedium.technical(titles, FontWeight.SemiBold, .01f),
        titleSmall = base.titleSmall.technical(titles, FontWeight.Medium, .01f),
        bodyLarge = base.bodyLarge.reading(text).copy(fontSize = 17.sp, lineHeight = 24.sp),
        bodyMedium = base.bodyMedium.reading(text).copy(fontSize = 15.sp, lineHeight = 21.sp),
        bodySmall = base.bodySmall.reading(text),
        labelLarge = base.labelLarge.technical(titles, FontWeight.SemiBold, .04f),
        labelMedium = base.labelMedium.technical(titles, FontWeight.Medium, .04f),
        labelSmall = base.labelSmall.technical(titles, FontWeight.Medium, .04f),
    )
}
