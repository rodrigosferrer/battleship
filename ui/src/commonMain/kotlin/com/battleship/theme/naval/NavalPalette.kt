package com.battleship.theme.naval

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Colores del tema Naval moderna.
 *
 * Los estados de celda no dependen sólo del tono: agua fallada es un anillo claro y
 * fino, impacto es una estrella sólida y brillante, hundido es la celda más oscura con
 * una cruz y rayado, seleccionada lleva esquinas de mira, inválida lleva rayas de
 * precaución y un círculo tachado. Así se distinguen también en escala de grises y con
 * los tipos comunes de daltonismo.
 */
internal object NavalPalette {
    // Océano
    val Abyss = Color(0xFF030E17)
    val Deep = Color(0xFF071A27)
    val Trench = Color(0xFF0D2A3B)
    val Shelf = Color(0xFF14384C)
    val Water = Color(0xFF0A2636)
    val WaterLight = Color(0xFF0F3246)
    val Grid = Color(0xFF235A70)

    // Sonar (primario) y frío (agua)
    val Sonar = Color(0xFF52E5B4)
    val SonarDeep = Color(0xFF0E5B47)
    val Ice = Color(0xFF8FDBFF)
    val IceDeep = Color(0xFF12496A)
    val Foam = Color(0xFFE9FBFF)

    // Cálidos (impacto)
    val Flare = Color(0xFFFF8A3D)
    val Ember = Color(0xFFFFD166)
    val Blaze = Color(0xFFE0442E)
    val Rust = Color(0xFFE85A42)
    val Char = Color(0xFF190B09)
    val Smoke = Color(0xFF39444D)
    val Caution = Color(0xFFFFB627)

    // Cascos
    val Hull = Color(0xFFA3B6C2)
    val HullLight = Color(0xFFD3DEE5)
    val HullShade = Color(0xFF677D8B)
    val HullDark = Color(0xFF2D3F4B)
    val Deck = Color(0xFF8297A4)
    val SubHull = Color(0xFF75899A)

    val Text = Color(0xFFDDF3F1)
    val TextDim = Color(0xFFB4CFD4)

    val colors: ColorScheme = darkColorScheme(
        primary = Sonar,
        onPrimary = Color(0xFF00382A),
        primaryContainer = SonarDeep,
        onPrimaryContainer = Color(0xFFB8FFE4),
        inversePrimary = Color(0xFF006B53),
        secondary = Ice,
        onSecondary = Color(0xFF00344D),
        secondaryContainer = IceDeep,
        onSecondaryContainer = Color(0xFFCDEBFF),
        tertiary = Flare,
        onTertiary = Color(0xFF4A1A00),
        tertiaryContainer = Color(0xFF6B2C0A),
        onTertiaryContainer = Color(0xFFFFDCC8),
        background = Abyss,
        onBackground = Text,
        surface = Deep,
        onSurface = Text,
        surfaceVariant = Trench,
        onSurfaceVariant = TextDim,
        surfaceTint = Sonar,
        inverseSurface = Color(0xFFDDF3F1),
        inverseOnSurface = Deep,
        error = Color(0xFFFF8A7A),
        onError = Color(0xFF5C0A02),
        errorContainer = Color(0xFF7A1D12),
        onErrorContainer = Color(0xFFFFDAD4),
        outline = Color(0xFF5A8C9B),
        outlineVariant = Color(0xFF2F6072),
        scrim = Color(0xFF000000),
        surfaceBright = Shelf,
        surfaceContainer = Color(0xFF0B2331),
        surfaceContainerHigh = Color(0xFF0F2B3B),
        surfaceContainerHighest = Color(0xFF133346),
        surfaceContainerLow = Color(0xFF081D2A),
        surfaceContainerLowest = Abyss,
        surfaceDim = Abyss,
    )
}
