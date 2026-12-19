package com.ridepilot.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.ridepilot.app.domain.model.ThemeMode

@Immutable
data class RidePilotExtendedColors(
    val onlineGreen: Color,
    val onlineTint: Color,
    val warningAmber: Color,
    val dangerRed: Color,
    val mutedText: Color,
    val cardBorder: Color,
    val actionNavy: Color,
    val accentIndigo: Color
)

val LocalRidePilotColors = staticCompositionLocalOf {
    RidePilotExtendedColors(
        onlineGreen = BrandEmerald,
        onlineTint = BrandEmeraldTint,
        warningAmber = WarningAmberLight,
        dangerRed = DangerRedLight,
        mutedText = LightTextSecondary,
        cardBorder = LightOutline,
        actionNavy = BrandCharcoal,
        accentIndigo = BrandZeptoPurple
    )
}

private val LightColorScheme = lightColorScheme(
    primary = BrandCharcoal,
    onPrimary = Color.White,
    secondary = BrandEmerald,
    onSecondary = Color.White,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    outlineVariant = LightOutline
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkEmerald,
    onPrimary = DarkBackground,
    secondary = DarkEmerald,
    onSecondary = DarkBackground,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = DarkOutline
)

@Composable
fun RidePilotTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) {
        RidePilotExtendedColors(
            onlineGreen = DarkEmerald,
            onlineTint = Color(0xFF132A1C),
            warningAmber = WarningAmberDark,
            dangerRed = DangerRedDark,
            mutedText = DarkTextSecondary,
            cardBorder = DarkOutline,
            actionNavy = DarkSurfaceVariant,
            accentIndigo = Color(0xFFA78BFA)
        )
    } else {
        RidePilotExtendedColors(
            onlineGreen = BrandEmerald,
            onlineTint = BrandEmeraldTint,
            warningAmber = WarningAmberLight,
            dangerRed = DangerRedLight,
            mutedText = LightTextSecondary,
            cardBorder = LightOutline,
            actionNavy = BrandCharcoal,
            accentIndigo = BrandZeptoPurple
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalRidePilotColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
