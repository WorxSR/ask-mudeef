package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class MudeefSemanticColors(
    val syncActive: Color,
    val syncContainer: Color,
    val priorityHigh: Color,
    val priorityHighContainer: Color,
    val priorityMedium: Color,
    val priorityMediumContainer: Color,
    val hairline: Color,
    val subtleText: Color,
    val charcoalText: Color,
)

val LocalMudeefColors = staticCompositionLocalOf {
    MudeefSemanticColors(
        syncActive = SageSync,
        syncContainer = SageSoft,
        priorityHigh = TerracottaAccent,
        priorityHighContainer = TerracottaSoft,
        priorityMedium = AmberMedium,
        priorityMediumContainer = AmberSoft,
        hairline = HairlineLight,
        subtleText = StoneSubtle,
        charcoalText = CharcoalInk,
    )
}

private val LightMudeefColors = MudeefSemanticColors(
    syncActive = SageSync,
    syncContainer = SageSoft,
    priorityHigh = TerracottaAccent,
    priorityHighContainer = TerracottaSoft,
    priorityMedium = AmberMedium,
    priorityMediumContainer = AmberSoft,
    hairline = HairlineLight,
    subtleText = StoneSubtle,
    charcoalText = CharcoalInk,
)

private val DarkMudeefColors = MudeefSemanticColors(
    syncActive = MintSage,
    syncContainer = MintContainerDark,
    priorityHigh = CoralTerracotta,
    priorityHighContainer = CoralContainerDark,
    priorityMedium = OchreAmber,
    priorityMediumContainer = OchreContainerDark,
    hairline = HairlineDark,
    subtleText = DimStoneText,
    charcoalText = WarmAshText,
)

private val DarkColorScheme = darkColorScheme(
    primary = BoneText,
    onPrimary = ObsidianBg,
    primaryContainer = CharcoalElevated,
    onPrimaryContainer = BoneText,
    secondary = CoralTerracotta,
    onSecondary = ObsidianBg,
    secondaryContainer = CoralContainerDark,
    onSecondaryContainer = CoralTerracotta,
    tertiary = MintSage,
    onTertiary = ObsidianBg,
    tertiaryContainer = MintContainerDark,
    onTertiaryContainer = MintSage,
    background = ObsidianBg,
    onBackground = BoneText,
    surface = CharcoalSurface,
    onSurface = BoneText,
    surfaceVariant = CharcoalElevated,
    onSurfaceVariant = WarmAshText,
    outline = HairlineDark,
    outlineVariant = HairlineDark,
    error = CoralTerracotta,
    onError = ObsidianBg,
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = PureCard,
    primaryContainer = EmeraldSoft,
    onPrimaryContainer = EmeraldDeep,
    secondary = EmeraldBright,
    onSecondary = PureCard,
    secondaryContainer = EmeraldSoft,
    onSecondaryContainer = EmeraldDeep,
    tertiary = EmeraldDeep,
    onTertiary = PureCard,
    tertiaryContainer = EmeraldSoft,
    onTertiaryContainer = EmeraldDeep,
    background = PureCard,
    onBackground = InkPrimary,
    surface = PureCard,
    onSurface = InkPrimary,
    surfaceVariant = WarmSand,
    onSurfaceVariant = SlateMuted,
    outline = HairlineLight,
    outlineVariant = HairlineLight,
    error = TerracottaAccent,
    onError = PureCard,
)

private val MudeefShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MudeefTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkMudeefColors else LightMudeefColors

    CompositionLocalProvider(LocalMudeefColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MudeefTypography,
            shapes = MudeefShapes,
            content = content,
        )
    }
}
