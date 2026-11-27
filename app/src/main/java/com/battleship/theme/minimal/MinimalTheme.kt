package com.battleship.theme.minimal

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.battleship.R
import com.battleship.theme.ProvisionalTheme
import com.battleship.theme.themeTypography

object MinimalTheme : ProvisionalTheme(
    name = R.string.theme_minimal,
    description = R.string.theme_minimal_description,
    colors = lightColorScheme(
        primary = Color(0xFF174BC2),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF61469A),
        background = Color(0xFFFAFBFF),
        onBackground = Color(0xFF191E34),
        surface = Color(0xFFFAFBFF),
        onSurface = Color(0xFF191E34),
        surfaceVariant = Color(0xFFE5EBF9),
        onSurfaceVariant = Color(0xFF191E34),
    ),
    typography = themeTypography(FontFamily.Monospace, FontFamily.SansSerif),
    water = Color(0xFFE8EEF9),
    damage = Color(0xFFB62840),
    lineSpacing = 64,
    pitch = 0,
)
