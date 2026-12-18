package com.battleship.theme.realistic

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/** Colores del tema Realista: acero y latón sobre mar abierto. */
internal object RealisticPalette {
    val Deep = Color(0xFF0B2A3C)
    val Grid = Color(0xFFBFD6DF)
    val Foam = Color(0xFFF2F8FA)
    val Brass = Color(0xFFE6BE6A)

    // Efectos: fuego, petróleo y la pantalla de fósforo del sonar.
    val Flash = Color(0xFFFFF4D6)
    val Flame = Color(0xFFFF8A2B)
    val Ember = Color(0xFFB0300C)
    val Oil = Color(0xFF14110C)
    val Phosphor = Color(0xFF7DFFA0)
    val ScopeDark = Color(0xFF02180B)

    val colors: ColorScheme = darkColorScheme(
        primary = Brass,
        onPrimary = Color(0xFF3A2800),
        primaryContainer = Color(0xFF5A4312),
        onPrimaryContainer = Color(0xFFFFE6B3),
        inversePrimary = Color(0xFF7A5A14),
        secondary = Color(0xFFC3D2DB),
        onSecondary = Color(0xFF22323C),
        secondaryContainer = Color(0xFF3A4C58),
        onSecondaryContainer = Color(0xFFE2EDF3),
        tertiary = Color(0xFFFFA26B),
        onTertiary = Color(0xFF4A1A00),
        tertiaryContainer = Color(0xFF6B2C0A),
        onTertiaryContainer = Color(0xFFFFDCC8),
        background = Deep,
        onBackground = Foam,
        surface = Color(0xFF18242C),
        onSurface = Color(0xFFEEF3F5),
        surfaceVariant = Color(0xFF2A3942),
        onSurfaceVariant = Color(0xFFDCE6EB),
        surfaceTint = Brass,
        inverseSurface = Color(0xFFE6ECEF),
        inverseOnSurface = Color(0xFF18242C),
        error = Color(0xFFFFB4A6),
        onError = Color(0xFF5C0A02),
        errorContainer = Color(0xFF7A1D12),
        onErrorContainer = Color(0xFFFFDAD4),
        outline = Color(0xFFA3B6C0),
        outlineVariant = Color(0xFF5A6E79),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFF3A4A54),
        surfaceContainer = Color(0xFF1D2A33),
        surfaceContainerHigh = Color(0xFF24323B),
        surfaceContainerHighest = Color(0xFF2D3C46),
        surfaceContainerLow = Color(0xFF192630),
        surfaceContainerLowest = Color(0xFF101A21),
        surfaceDim = Color(0xFF101A21),
    )
}
