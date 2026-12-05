package com.nadawave.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.nadawave.app.domain.model.AccentPreset

@Composable
fun NadaWaveTheme(
    darkTheme: Boolean = true,
    accentPreset: AccentPreset = AccentPreset.VIOLET,
    content: @Composable () -> Unit
) {
    val primary = Color(accentPreset.colorHex)
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = primary.copy(alpha = 0.24f),
            onPrimaryContainer = Color.White,
            secondary = primary.copy(alpha = 0.85f),
            background = Color(0xFF0D1017),
            surface = Color(0xFF151924),
            surfaceVariant = Color(0xFF1E2433),
            onBackground = Color(0xFFF3F5FA),
            onSurface = Color(0xFFF3F5FA),
            onSurfaceVariant = Color(0xFFA0A9C0)
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = primary.copy(alpha = 0.16f),
            onPrimaryContainer = Color(0xFF141824),
            secondary = primary.copy(alpha = 0.8f),
            background = Color(0xFFF6F7FB),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFE9ECF5),
            onBackground = Color(0xFF141824),
            onSurface = Color(0xFF141824),
            onSurfaceVariant = Color(0xFF566078)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
