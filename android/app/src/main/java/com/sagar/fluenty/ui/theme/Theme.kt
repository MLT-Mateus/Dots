package com.sagar.fluenty.ui.theme

import androidx.compose.ui.graphics.Color
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF65D8CC),
    onPrimary = Color(0xFF003733),
    primaryContainer = Color(0xFF114A44),
    onPrimaryContainer = Color(0xFFB8F2E8),
    secondaryContainer = Color(0xFF294740),
    onSecondaryContainer = Color(0xFFCEECE2),
    surface = Color(0xFF121917),
    onSurface = Color(0xFFE4EBE7),
    surfaceVariant = Color(0xFF29342F),
    onSurfaceVariant = Color(0xFFC1CEC7),
    secondary = Color(0xFFB4CCC6),
    tertiary = Color(0xFFD9C4A0)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF006B65),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCEF3E9),
    onPrimaryContainer = Color(0xFF073C33),
    secondaryContainer = Color(0xFFDBEEE6),
    onSecondaryContainer = Color(0xFF163C31),
    surface = Color(0xFFF8FBF8),
    onSurface = Color(0xFF17221D),
    surfaceVariant = Color(0xFFE7EEE8),
    onSurfaceVariant = Color(0xFF404D45),
    secondary = Color(0xFF3F625B),
    tertiary = Color(0xFF675737)

    /* Other default colors to override
    background = Color(0xFFFFFBFE),
    surface = Color(0xFFFFFBFE),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFF1C1B1F),
    onSurface = Color(0xFF1C1B1F),
    */
)

@Composable
fun FluentyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
