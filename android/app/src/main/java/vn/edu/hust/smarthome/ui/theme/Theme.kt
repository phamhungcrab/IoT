package vn.edu.hust.smarthome.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

@Composable
fun SmartHomeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkSmartHomeColorScheme else LightSmartHomeColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(
        LocalSmartHomeColors provides semanticColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SmartHomeTypography,
            shapes = SmartHomeShapes,
            content = content
        )
    }
}

object SmartHomeThemeTokens {
    val semanticColors: SmartHomeSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSmartHomeColors.current
}
