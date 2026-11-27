package com.battleship.theme.naval

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.battleship.R

// Chakra Petch: títulos y coordenadas, de trazo técnico. Barlow: lectura cómoda.
private val ChakraPetch = FontFamily(
    Font(R.font.naval_chakra_petch_medium, FontWeight.Medium),
    Font(R.font.naval_chakra_petch_semibold, FontWeight.SemiBold),
    Font(R.font.naval_chakra_petch_bold, FontWeight.Bold),
)

private val Barlow = FontFamily(
    Font(R.font.naval_barlow_regular, FontWeight.Normal),
    Font(R.font.naval_barlow_medium, FontWeight.Medium),
    Font(R.font.naval_barlow_semibold, FontWeight.SemiBold),
)

private fun TextStyle.technical(weight: FontWeight, spacing: Float = 0f) =
    copy(fontFamily = ChakraPetch, fontWeight = weight, letterSpacing = spacing.em)

private fun TextStyle.reading(weight: FontWeight = FontWeight.Normal) =
    copy(fontFamily = Barlow, fontWeight = weight, letterSpacing = .01.em)

internal val NavalTypography: Typography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.technical(FontWeight.Bold, -.01f)
            .copy(fontSize = 46.sp, lineHeight = 50.sp),
        displayMedium = base.displayMedium.technical(FontWeight.Bold),
        displaySmall = base.displaySmall.technical(FontWeight.SemiBold),
        headlineLarge = base.headlineLarge.technical(FontWeight.Bold),
        headlineMedium = base.headlineMedium.technical(FontWeight.Bold, .01f),
        headlineSmall = base.headlineSmall.technical(FontWeight.SemiBold),
        titleLarge = base.titleLarge.technical(FontWeight.SemiBold, .01f),
        titleMedium = base.titleMedium.technical(FontWeight.SemiBold, .01f),
        titleSmall = base.titleSmall.technical(FontWeight.Medium, .01f),
        bodyLarge = base.bodyLarge.reading().copy(fontSize = 17.sp, lineHeight = 24.sp),
        bodyMedium = base.bodyMedium.reading().copy(fontSize = 15.sp, lineHeight = 21.sp),
        bodySmall = base.bodySmall.reading(),
        labelLarge = base.labelLarge.technical(FontWeight.SemiBold, .04f),
        labelMedium = base.labelMedium.technical(FontWeight.Medium, .04f),
        labelSmall = base.labelSmall.technical(FontWeight.Medium, .04f),
    )
}
