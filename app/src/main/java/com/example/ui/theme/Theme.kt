package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.models.ThemeMode
import com.example.data.models.ThemePalette

val AirdeckShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AirdeckTheme(
    palette: ThemePalette = ThemePalette.SLATE,
    mode: ThemeMode = ThemeMode.DARK,
    amoledTrueBlack: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            val base = if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (useDark && amoledTrueBlack) {
                base.copy(background = Color.Black, surface = Color(0xFF0A0A0A))
            } else {
                base
            }
        }
        else -> colorSchemeFor(palette, useDark, useDark && amoledTrueBlack)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AirdeckTypography,
        shapes = AirdeckShapes,
        content = content
    )
}
