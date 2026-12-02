package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = SagePrimary,
    onPrimary = CrispPaper,
    primaryContainer = SageContainer,
    onPrimaryContainer = DeepForestInk,
    secondary = AmberHoney,
    onSecondary = CrispPaper,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberInk,
    tertiary = SageDark,
    onTertiary = CrispPaper,
    background = ParchmentCream,
    onBackground = DeepForestInk,
    surface = CrispPaper,
    onSurface = DeepForestInk,
    surfaceVariant = SoftLinen,
    onSurfaceVariant = MutedMossText,
    surfaceContainerLow = SoftLinen,
    surfaceContainer = WarmSand,
    outline = OutlineWarm,
    error = TerracottaAlert,
    onError = CrispPaper,
    errorContainer = TerracottaContainer,
    onErrorContainer = Color(0xFF4A1912)
)

private val DarkColorScheme = darkColorScheme(
    primary = SageMist,
    onPrimary = DeepSlateForest,
    primaryContainer = SageMistContainer,
    onPrimaryContainer = CreamInk,
    secondary = WarmGoldDark,
    onSecondary = DeepSlateForest,
    secondaryContainer = WarmGoldContainer,
    onSecondaryContainer = Color(0xFFFFE0B2),
    tertiary = SageMist,
    onTertiary = DeepSlateForest,
    background = DeepSlateForest,
    onBackground = CreamInk,
    surface = MutedMossSurface,
    onSurface = CreamInk,
    surfaceVariant = ElevatedMossSurface,
    onSurfaceVariant = MutedSageText,
    surfaceContainerLow = MutedMossSurface,
    surfaceContainer = ElevatedMossSurface,
    outline = Color(0xFF3E4E43),
    error = TerracottaDark,
    onError = DeepSlateForest,
    errorContainer = Color(0xFF5B231C),
    onErrorContainer = Color(0xFFFFDAD6)
)

val StumomShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StumomTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = StumomTypography,
        shapes = StumomShapes,
        content = content
    )
}
