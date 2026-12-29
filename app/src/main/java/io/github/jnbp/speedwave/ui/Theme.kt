package io.github.jnbp.speedwave.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.jnbp.speedwave.shared.SpeedColors
import io.github.jnbp.speedwave.shared.TextFont

/** The ground the charts stand on, continued as the panel at the foot of the screen. */
class Ground(val color: Color, val on: Color, val chip: Color, val onChip: Color, val key: Color, val onKey: Color, val line: Color)

val LocalGround = staticCompositionLocalOf<Ground> { error("no theme") }
val LocalSpeedColors = staticCompositionLocalOf<SpeedColors> { error("no theme") }

/** Always the current Material You colours of the phone. */
@Composable
fun SpeedwaveTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    val ground = Ground(
        color = if (dark) scheme.primaryContainer else scheme.primary,
        on = if (dark) scheme.onPrimaryContainer else scheme.onPrimary,
        chip = if (dark) scheme.primary else scheme.primaryContainer,
        onChip = if (dark) scheme.onPrimary else scheme.onPrimaryContainer,
        key = if (dark) scheme.tertiary else scheme.tertiaryContainer,
        onKey = if (dark) scheme.onTertiary else scheme.onTertiaryContainer,
        line = (if (dark) scheme.onPrimaryContainer else scheme.onPrimary).copy(alpha = 0.22f),
    )
    val speed = SpeedColors(
        ink = scheme.onSurface,
        accent = scheme.primary,
        dim = scheme.primary.copy(alpha = 0.4f),
        mark = scheme.tertiary,
        disc = scheme.primary.copy(alpha = if (dark) 0.13f else 0.1f),
        fill = scheme.primary.copy(alpha = 0.4f),
        front = ground.color,
        back = scheme.primary.copy(alpha = 0.3f),
    )
    val base = Typography()
    MaterialTheme(
        colorScheme = scheme,
        typography = Typography(
            displayLarge = base.displayLarge.copy(fontFamily = TextFont),
            displayMedium = base.displayMedium.copy(fontFamily = TextFont),
            displaySmall = base.displaySmall.copy(fontFamily = TextFont),
            headlineLarge = base.headlineLarge.copy(fontFamily = TextFont),
            headlineMedium = base.headlineMedium.copy(fontFamily = TextFont),
            headlineSmall = base.headlineSmall.copy(fontFamily = TextFont),
            titleLarge = base.titleLarge.copy(fontFamily = TextFont),
            titleMedium = base.titleMedium.copy(fontFamily = TextFont),
            titleSmall = base.titleSmall.copy(fontFamily = TextFont),
            bodyLarge = base.bodyLarge.copy(fontFamily = TextFont),
            bodyMedium = base.bodyMedium.copy(fontFamily = TextFont),
            bodySmall = base.bodySmall.copy(fontFamily = TextFont),
            labelLarge = base.labelLarge.copy(fontFamily = TextFont),
            labelMedium = base.labelMedium.copy(fontFamily = TextFont),
            labelSmall = base.labelSmall.copy(fontFamily = TextFont),
        ),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalGround provides ground, LocalSpeedColors provides speed, content = content)
    }
}
