package me.naptila.arkswitch.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Light palette - Dawn Mist & Celestial Indigo (refined, crisp, zero muddy tones)
val SkyPrimaryLight = Color(0xFF234E9B)
val SkyOnPrimaryLight = Color(0xFFFFFFFF)
val SkyPrimaryContainerLight = Color(0xFFDCE7FF)
val SkyOnPrimaryContainerLight = Color(0xFF0B2559)

val SkySecondaryLight = Color(0xFF4A5E7D)
val SkyOnSecondaryLight = Color(0xFFFFFFFF)
val SkySecondaryContainerLight = Color(0xFFE4ECF7)
val SkyOnSecondaryContainerLight = Color(0xFF13233B)

val SkyBackgroundLight = Color(0xFFF3F6FC)
val SkyOnBackgroundLight = Color(0xFF111C2D)
val SkySurfaceLight = Color(0xFFFFFFFF)
val SkyOnSurfaceLight = Color(0xFF111C2D)
val SkySurfaceVariantLight = Color(0xFFE7EEF8)
val SkyOnSurfaceVariantLight = Color(0xFF475873)
val SkyOutlineLight = Color(0xFFC4D1E4)
val SkyOutlineVariantLight = Color(0xFFDCE4F0)

// Dark palette - Starlight Night
val SkyPrimaryDark = Color(0xFF9EC0FF)
val SkyOnPrimaryDark = Color(0xFF002D6D)
val SkyPrimaryContainerDark = Color(0xFF1A3F82)
val SkyOnPrimaryContainerDark = Color(0xFFDCE7FF)

val SkySecondaryDark = Color(0xFFB5C7E6)
val SkyOnSecondaryDark = Color(0xFF1F314C)
val SkySecondaryContainerDark = Color(0xFF263854)
val SkyOnSecondaryContainerDark = Color(0xFFDCE7FF)

val SkyBackgroundDark = Color(0xFF0B1220)
val SkyOnBackgroundDark = Color(0xFFE5ECF8)
val SkySurfaceDark = Color(0xFF131D31)
val SkyOnSurfaceDark = Color(0xFFE5ECF8)
val SkySurfaceVariantDark = Color(0xFF1B2942)
val SkyOnSurfaceVariantDark = Color(0xFFA0B1CC)
val SkyOutlineDark = Color(0xFF334563)
val SkyOutlineVariantDark = Color(0xFF23324D)

// Brand & Semantic accents
val OfficialAccentLight = Color(0xFF0E7490)
val OfficialAccentDark = Color(0xFF38BDF8)
val OfficialTintLight = Color(0xFFE8F6FC)
val OfficialTintDark = Color(0xFF102A3E)

val BilibiliAccentLight = Color(0xFFD9467A)
val BilibiliAccentDark = Color(0xFFFF85AD)
val BilibiliTintLight = Color(0xFFFFEEF4)
val BilibiliTintDark = Color(0xFF361829)

val StatusSuccessLight = Color(0xFF12754C)
val StatusSuccessContainerLight = Color(0xFFE3F7EE)
val StatusSuccessDark = Color(0xFF6EE7B7)
val StatusSuccessContainerDark = Color(0xFF0F3829)

val StatusWarningLight = Color(0xFFA15807)
val StatusWarningContainerLight = Color(0xFFFFF3DF)
val StatusWarningDark = Color(0xFFFCD34D)
val StatusWarningContainerDark = Color(0xFF3D2709)

val StatusErrorLight = Color(0xFFB4232C)
val StatusErrorContainerLight = Color(0xFFFDE8E9)
val StatusErrorDark = Color(0xFFFCA5A5)
val StatusErrorContainerDark = Color(0xFF421519)

private val DarkColors = darkColorScheme(
    primary = SkyPrimaryDark,
    onPrimary = SkyOnPrimaryDark,
    primaryContainer = SkyPrimaryContainerDark,
    onPrimaryContainer = SkyOnPrimaryContainerDark,
    secondary = SkySecondaryDark,
    onSecondary = SkyOnSecondaryDark,
    secondaryContainer = SkySecondaryContainerDark,
    onSecondaryContainer = SkyOnSecondaryContainerDark,
    background = SkyBackgroundDark,
    onBackground = SkyOnBackgroundDark,
    surface = SkySurfaceDark,
    onSurface = SkyOnSurfaceDark,
    surfaceVariant = SkySurfaceVariantDark,
    onSurfaceVariant = SkyOnSurfaceVariantDark,
    outline = SkyOutlineDark,
    outlineVariant = SkyOutlineVariantDark,
)

private val LightColors = lightColorScheme(
    primary = SkyPrimaryLight,
    onPrimary = SkyOnPrimaryLight,
    primaryContainer = SkyPrimaryContainerLight,
    onPrimaryContainer = SkyOnPrimaryContainerLight,
    secondary = SkySecondaryLight,
    onSecondary = SkyOnSecondaryLight,
    secondaryContainer = SkySecondaryContainerLight,
    onSecondaryContainer = SkyOnSecondaryContainerLight,
    background = SkyBackgroundLight,
    onBackground = SkyOnBackgroundLight,
    surface = SkySurfaceLight,
    onSurface = SkyOnSurfaceLight,
    surfaceVariant = SkySurfaceVariantLight,
    onSurfaceVariant = SkyOnSurfaceVariantLight,
    outline = SkyOutlineLight,
    outlineVariant = SkyOutlineVariantLight,
)

@Composable
fun ArkSwitchTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
