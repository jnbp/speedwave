package io.github.jnbp.speedwave.wear

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Typography
import androidx.wear.compose.material3.dynamicColorScheme
import io.github.jnbp.speedwave.shared.SpeedColors
import io.github.jnbp.speedwave.shared.TextFont

val LocalSpeedColors = staticCompositionLocalOf<SpeedColors> { error("no theme") }

/** For watches without Material You (before Wear OS 6): the colours of the icon. */
private val ownColors = ColorScheme(
    primary = Color(0xFFD8C2FF),
    primaryDim = Color(0xFFBFA4F0),
    primaryContainer = Color(0xFF553A82),
    onPrimary = Color(0xFF2B1452),
    onPrimaryContainer = Color(0xFFEFE4FF),
    secondary = Color(0xFFCFC2DC),
    secondaryDim = Color(0xFFB3A6C1),
    secondaryContainer = Color(0xFF4A4157),
    onSecondary = Color(0xFF342B40),
    onSecondaryContainer = Color(0xFFECDEF9),
    tertiary = Color(0xFFFFB59B),
    tertiaryDim = Color(0xFFE79C82),
    tertiaryContainer = Color(0xFF6F3420),
    onTertiary = Color(0xFF45190A),
    onTertiaryContainer = Color(0xFFFFDBCF),
)

@Composable
fun WatchTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    // Read anew with every configuration: the colours follow the watch face.
    val scheme = dynamicColorScheme(context) ?: ownColors
    val colors = remember(scheme) {
        SpeedColors(
            ink = scheme.onBackground,
            accent = scheme.primary,
            dim = scheme.primary.copy(alpha = 0.4f),
            mark = scheme.tertiary,
            disc = Color.Transparent,
            fill = scheme.primary.copy(alpha = 0.5f),
            front = scheme.primary,
            back = scheme.primary.copy(alpha = 0.35f),
        )
    }
    MaterialTheme(colorScheme = scheme, typography = Typography(defaultFontFamily = TextFont)) {
        CompositionLocalProvider(LocalSpeedColors provides colors, content = content)
    }
}
