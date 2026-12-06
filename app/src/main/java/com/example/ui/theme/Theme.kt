package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = ForgeEmber,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3D1C10),
    onPrimaryContainer = ForgeEmberLight,
    secondary = ForgeCyan,
    onSecondary = Color(0xFF00263A),
    secondaryContainer = Color(0xFF0F2D42),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = ForgeEmerald,
    onTertiary = Color(0xFF00291B),
    background = ObsidianBg,
    onBackground = InkOnDark,
    surface = ObsidianSurface,
    onSurface = InkOnDark,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = InkMutedOnDark,
    outline = ObsidianOutline,
    error = ForgeError,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = ForgeEmberDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5DA),
    onPrimaryContainer = Color(0xFF4A1403),
    secondary = ForgeCyanDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = ForgeEmerald,
    onTertiary = Color.White,
    background = StudioLightBg,
    onBackground = InkOnLight,
    surface = StudioLightSurface,
    onSurface = InkOnLight,
    surfaceVariant = StudioLightSurfaceHigh,
    onSurfaceVariant = InkMutedOnLight,
    outline = StudioLightOutline,
    error = ForgeError,
    onError = Color.White
)

val AppForgeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AppForgeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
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
        typography = AppForgeTypography,
        shapes = AppForgeShapes,
        content = content
    )
}
