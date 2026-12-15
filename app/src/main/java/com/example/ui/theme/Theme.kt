package com.example.ui.theme

import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// Use system-derived colors on Android 12+ and Material 3 fallback schemes on older devices.
private val DarkFallbackColorScheme = darkColorScheme()
private val LightFallbackColorScheme = lightColorScheme()

/**
 * VoFlow theme foundation.
 *
 * Dynamic color remains enabled by default, with a stable Material 3 fallback on Android 7–11.
 * Typography and shape roles provide consistent defaults across app screens.
 */
internal enum class AppearanceMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark"), AMOLED("AMOLED")
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MyApplicationTheme(
    appearance: AppearanceMode = AppearanceMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val darkTheme = when (appearance) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK, AppearanceMode.AMOLED -> true
    }
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkFallbackColorScheme
        else -> LightFallbackColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialExpressiveTheme(
        motionScheme = MotionScheme.expressive(),
        colorScheme = if (appearance == AppearanceMode.AMOLED) {
            colorScheme.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceVariant = Color(0xFF121212),
                surfaceDim = Color.Black,
                surfaceBright = Color(0xFF1A1A1A),
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF080808),
                surfaceContainer = Color(0xFF101010),
                surfaceContainerHigh = Color(0xFF161616),
                surfaceContainerHighest = Color(0xFF1E1E1E)
            )
        } else colorScheme,
        typography = Typography,
        shapes = VoFlowShapes,
        content = content
    )
}

@Composable
internal fun Modifier.screenBackground(): Modifier {
    val colors = MaterialTheme.colorScheme
    if (colors.background == Color.Black) return background(Color.Black)
    return background(
        brush = Brush.verticalGradient(
            listOf(
                colors.background,
                colors.surfaceContainer,
                colors.primary.copy(alpha = 0.1f).compositeOver(colors.background)
            )
        )
    )
}
