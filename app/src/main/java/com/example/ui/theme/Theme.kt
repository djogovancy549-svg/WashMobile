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

private val WashDarkColorScheme = darkColorScheme(
    primary = AquaBright,
    onPrimary = NavyDeep,
    primaryContainer = NavyContainer,
    onPrimaryContainer = AquaContainer,
    secondary = TealContainer,
    onSecondary = OnTealContainer,
    secondaryContainer = Color(0xFF0E4742),
    onSecondaryContainer = TealContainer,
    tertiary = AmberContainer,
    onTertiary = OnAmberContainer,
    background = DarkBackground,
    onBackground = OnDarkText,
    surface = DarkSurface,
    onSurface = OnDarkText,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = MutedDarkText,
    outline = OutlineDark,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

private val WashLightColorScheme = lightColorScheme(
    primary = AquaPrimary,
    onPrimary = Color.White,
    primaryContainer = AquaContainer,
    onPrimaryContainer = OnAquaContainer,
    secondary = TealSecondary,
    onSecondary = Color.White,
    secondaryContainer = TealContainer,
    onSecondaryContainer = OnTealContainer,
    tertiary = AmberAccent,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    background = FrostBackground,
    onBackground = OnFrostText,
    surface = PureSurface,
    onSurface = OnFrostText,
    surfaceVariant = FrostSurfaceVariant,
    onSurfaceVariant = MutedSlateText,
    outline = OutlineFrost,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

val WashMobileShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun WashMobileTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> WashDarkColorScheme
        else -> WashLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = WashMobileTypography,
        shapes = WashMobileShapes,
        content = content
    )
}
