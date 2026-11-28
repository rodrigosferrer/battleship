package com.battleship.theme.paper

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.battleship.R
import com.battleship.theme.ProvisionalTheme
import com.battleship.theme.themeTypography

object PaperTheme : ProvisionalTheme(
    name = R.string.theme_paper,
    description = R.string.theme_paper_description,
    colors = lightColorScheme(
        primary = Color(0xFF703826),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF335D42),
        background = Color(0xFFFCF0D7),
        onBackground = Color(0xFF39251A),
        surface = Color(0xFFFCF0D7),
        onSurface = Color(0xFF39251A),
        surfaceVariant = Color(0xFFEFE0BA),
        onSurfaceVariant = Color(0xFF39251A),
    ),
    typography = themeTypography(FontFamily.Serif, FontFamily.Serif),
    water = Color(0xFFF5E5C1),
    damage = Color(0xFFA2232D),
    lineSpacing = 18,
    pitch = 10,
)
