package com.battleship.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration

/**
 * La pantalla está más ancha que alta. Las pantallas eligen su distribución con esto, siempre por
 * debajo de su estado y sus efectos: si la rama envolviera un `LaunchedEffect`, girar lo repetiría.
 */
@Composable
@ReadOnlyComposable
internal fun isLandscape(): Boolean {
    val configuration = LocalConfiguration.current
    return configuration.screenWidthDp > configuration.screenHeightDp
}
