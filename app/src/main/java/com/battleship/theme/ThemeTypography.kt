package com.battleship.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

fun themeTypography(display: FontFamily, body: FontFamily): Typography {
    val defaults = Typography()
    return defaults.copy(
        displayLarge = defaults.displayLarge.copy(
            fontFamily = display, fontWeight = FontWeight.Bold, fontSize = 52.sp, lineHeight = 54.sp,
        ),
        headlineMedium = defaults.headlineMedium.copy(fontFamily = display, fontWeight = FontWeight.Bold),
        titleLarge = defaults.titleLarge.copy(fontFamily = display, fontWeight = FontWeight.SemiBold),
        bodyLarge = defaults.bodyLarge.copy(fontFamily = body),
        bodyMedium = defaults.bodyMedium.copy(fontFamily = body),
        labelLarge = defaults.labelLarge.copy(fontFamily = body, fontWeight = FontWeight.SemiBold),
        labelMedium = defaults.labelMedium.copy(fontFamily = body),
    )
}
