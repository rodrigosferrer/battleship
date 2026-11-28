package com.battleship.theme.naval

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.battleship.R
import com.battleship.theme.ProvisionalTheme
import com.battleship.theme.themeTypography

object NavalTheme : ProvisionalTheme(
    name = R.string.theme_naval,
    description = R.string.theme_naval_description,
    colors = darkColorScheme(
        primary = Color(0xFF69E4D2),
        onPrimary = Color(0xFF00382F),
        secondary = Color(0xFFA8CAF6),
        background = Color(0xFF091924),
        onBackground = Color(0xFFE1F2F5),
        surface = Color(0xFF091924),
        onSurface = Color(0xFFE1F2F5),
        surfaceVariant = Color(0xFF153746),
        onSurfaceVariant = Color(0xFFE1F2F5),
    ),
    typography = themeTypography(FontFamily.SansSerif, FontFamily.SansSerif),
    water = Color(0xFF133546),
    damage = Color(0xFFFF917D),
    lineSpacing = 34,
    pitch = 6,
)
