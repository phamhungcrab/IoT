package vn.edu.hust.smarthome.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Engineered Teal-Slate SmartHome IoT Palette (WCAG 2.1 AA >= 4.5:1 text contrast)
val TealPrimaryLight = Color(0xFF006874)
val OnTealPrimaryLight = Color(0xFFFFFFFF)
val TealPrimaryContainerLight = Color(0xFF9EEFFD)
val OnTealPrimaryContainerLight = Color(0xFF001F24)

val SlateSecondaryLight = Color(0xFF4A6267)
val OnSlateSecondaryLight = Color(0xFFFFFFFF)
val SlateSecondaryContainerLight = Color(0xFFCDE7EC)
val OnSlateSecondaryContainerLight = Color(0xFF051F23)

val SteelTertiaryLight = Color(0xFF525E7D)
val OnSteelTertiaryLight = Color(0xFFFFFFFF)
val SteelTertiaryContainerLight = Color(0xFFDAE2FF)
val OnSteelTertiaryContainerLight = Color(0xFF0E1B37)

val ErrorLight = Color(0xFFBA1A1A)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFFDAD6)
val OnErrorContainerLight = Color(0xFF410002)

val BackgroundLight = Color(0xFFF6FAFB)
val OnBackgroundLight = Color(0xFF171D1E)
val SurfaceLight = Color(0xFFF6FAFB)
val OnSurfaceLight = Color(0xFF171D1E)
val SurfaceVariantLight = Color(0xFFDBE4E6)
val OnSurfaceVariantLight = Color(0xFF3F484A)
val OutlineLight = Color(0xFF6F797A)
val OutlineVariantLight = Color(0xFFBFC8CA)

val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
val SurfaceContainerLowLight = Color(0xFFF0F4F6)
val SurfaceContainerLight = Color(0xFFEAEFF0)
val SurfaceContainerHighLight = Color(0xFFE4E9EB)
val SurfaceContainerHighestLight = Color(0xFFDEE3E5)

// Dark Theme Tokens
val TealPrimaryDark = Color(0xFF4FD8EB)
val OnTealPrimaryDark = Color(0xFF00363D)
val TealPrimaryContainerDark = Color(0xFF004F58)
val OnTealPrimaryContainerDark = Color(0xFF9EEFFD)

val SlateSecondaryDark = Color(0xFFB1CBD0)
val OnSlateSecondaryDark = Color(0xFF1C3438)
val SlateSecondaryContainerDark = Color(0xFF334B4F)
val OnSlateSecondaryContainerDark = Color(0xFFCDE7EC)

val SteelTertiaryDark = Color(0xFFBAC6EA)
val OnSteelTertiaryDark = Color(0xFF24304D)
val SteelTertiaryContainerDark = Color(0xFF3B4664)
val OnSteelTertiaryContainerDark = Color(0xFFDAE2FF)

val ErrorDark = Color(0xFFFFB4AB)
val OnErrorDark = Color(0xFF690005)
val ErrorContainerDark = Color(0xFF93000A)
val OnErrorContainerDark = Color(0xFFFFDAD6)

val BackgroundDark = Color(0xFF0E1415)
val OnBackgroundDark = Color(0xFFDEE3E5)
val SurfaceDark = Color(0xFF0E1415)
val OnSurfaceDark = Color(0xFFDEE3E5)
val SurfaceVariantDark = Color(0xFF3F484A)
val OnSurfaceVariantDark = Color(0xFFBFC8CA)
val OutlineDark = Color(0xFF899294)
val OutlineVariantDark = Color(0xFF3F484A)

val SurfaceContainerLowestDark = Color(0xFF090F10)
val SurfaceContainerLowDark = Color(0xFF171D1E)
val SurfaceContainerDark = Color(0xFF1B2122)
val SurfaceContainerHighDark = Color(0xFF252B2C)
val SurfaceContainerHighestDark = Color(0xFF303637)

internal val LightSmartHomeColorScheme = lightColorScheme(
    primary = TealPrimaryLight,
    onPrimary = OnTealPrimaryLight,
    primaryContainer = TealPrimaryContainerLight,
    onPrimaryContainer = OnTealPrimaryContainerLight,
    secondary = SlateSecondaryLight,
    onSecondary = OnSlateSecondaryLight,
    secondaryContainer = SlateSecondaryContainerLight,
    onSecondaryContainer = OnSlateSecondaryContainerLight,
    tertiary = SteelTertiaryLight,
    onTertiary = OnSteelTertiaryLight,
    tertiaryContainer = SteelTertiaryContainerLight,
    onTertiaryContainer = OnSteelTertiaryContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight
)

internal val DarkSmartHomeColorScheme = darkColorScheme(
    primary = TealPrimaryDark,
    onPrimary = OnTealPrimaryDark,
    primaryContainer = TealPrimaryContainerDark,
    onPrimaryContainer = OnTealPrimaryContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = OnSlateSecondaryDark,
    secondaryContainer = SlateSecondaryContainerDark,
    onSecondaryContainer = OnSlateSecondaryContainerDark,
    tertiary = SteelTertiaryDark,
    onTertiary = OnSteelTertiaryDark,
    tertiaryContainer = SteelTertiaryContainerDark,
    onTertiaryContainer = OnSteelTertiaryContainerDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark
)
