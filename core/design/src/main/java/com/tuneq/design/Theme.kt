package com.tuneq.design

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Brand — Tuneq (original identity, not derived from any third-party app)
val TuneqPrimary = Color(0xFF6750A4)
val TuneqSecondary = Color(0xFF625B71)
val TuneqTertiary = Color(0xFF7D5260)

private val LightColors = lightColorScheme(
    primary = TuneqPrimary,
    secondary = TuneqSecondary,
    tertiary = TuneqTertiary,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    secondary = Color(0xFFCCC2DC),
    tertiary = Color(0xFFEFB8C8),
)

/**
 * Material You theme. Dynamic color on Android 12+; brand fallback below.
 */
@Composable
fun TuneqTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = TuneqTypography,
        content = content,
    )
}
