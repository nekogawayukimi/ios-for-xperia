package fr.verre.design

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** Mode d'affichage choisi dans les réglages de chaque app. Sombre par défaut. */
enum class ThemeMode { Dark, Light, System }

object Verre {
    val colors: VerreColors
        @Composable @ReadOnlyComposable get() = LocalVerreColors.current
    val type: VerreTypography
        @Composable @ReadOnlyComposable get() = LocalVerreTypography.current
}

@Composable
fun VerreTheme(
    mode: ThemeMode = ThemeMode.Dark,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
        ThemeMode.System -> isSystemInDarkTheme()
    }
    val colors = if (dark) DarkVerreColors else LightVerreColors
    val typography = VerreTypography()
    val scheme = if (dark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = Color.White,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.cell,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.fill,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.separator,
            error = colors.red,
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = Color.White,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.cell,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.fill,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.separator,
            error = colors.red,
        )
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
            window.navigationBarColor = Color.Transparent.toArgb()
        }
    }
    CompositionLocalProvider(
        LocalVerreColors provides colors,
        LocalVerreTypography provides typography,
    ) {
        MaterialTheme(colorScheme = scheme, typography = materialTypography(typography), content = content)
    }
}
