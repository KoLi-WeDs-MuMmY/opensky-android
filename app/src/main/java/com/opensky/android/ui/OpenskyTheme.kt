package com.opensky.android.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = ColorScheme(
    background = Color(0xFF0B0C10),
    surface = Color(0xFF11131A),
    primary = Color(0xFF6366F1),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF4F46E5),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF22D3EE),
    onSecondary = Color(0xFF000000),
    error = Color(0xFFEF4444),
    onError = Color(0xFFFFFFFF),
    outline = Color(0xFF1E293B),
    surfaceVariant = Color(0xFF11131A),
    inverseSurface = Color(0xFF11131A),
    inverseOnSurface = Color(0xFFE2E8F0),
    inversePrimary = Color(0xFF818CF8)
)

private val LightColorScheme = ColorScheme(
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFFFFFFF),
    primary = Color(0xFF6366F1),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF4F46E5),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF22D3EE),
    onSecondary = Color(0xFF000000),
    error = Color(0xFFEF4444),
    onError = Color(0xFFFFFFFF),
    outline = Color(0xFFCBD5E1),
    surfaceVariant = Color(0xFFF1F5F9),
    inverseSurface = Color(0xFF11131A),
    inverseOnSurface = Color(0xFFE2E8F0),
    inversePrimary = Color(0xFF818CF8)
)

@Composable
fun OpenskyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = androidx.compose.material3.Typography,
        content = content
    )
}
