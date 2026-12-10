package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
data class SoilTelemetryColors(
    val moisture: Color,
    val optimal: Color,
    val warning: Color,
    val critical: Color,
    val connectedDot: Color,
    val topBarContainer: Color,
    val onTopBar: Color,
    val phAcidic: Color,
    val phNeutral: Color,
    val phAlkaline: Color,
    val drySand: Color,
    val nitrogen: Color,
    val phosphorus: Color,
    val potassium: Color,
    val heroScrimStart: Color,
    val heroScrimEnd: Color
)

val LocalSoilTelemetryColors = staticCompositionLocalOf {
    SoilTelemetryColors(
        moisture = MoistureCobaltLight,
        optimal = OptimalEmeraldLight,
        warning = WarningAmberLight,
        critical = CriticalRustLight,
        connectedDot = ConnectedDotGreen,
        topBarContainer = ForestCanopy,
        onTopBar = OnForestCanopy,
        phAcidic = PhAcidic,
        phNeutral = PhNeutral,
        phAlkaline = PhAlkaline,
        drySand = DrySand,
        nitrogen = NitrogenTone,
        phosphorus = PhosphorusTone,
        potassium = PotassiumTone,
        heroScrimStart = Color(0x331B4D31),
        heroScrimEnd = Color(0xE6143924)
    )
}

private val LightColorScheme = lightColorScheme(
    primary = ForestCanopy,
    onPrimary = OnForestCanopy,
    primaryContainer = SageContainer,
    onPrimaryContainer = OnSageContainer,
    secondary = TerracottaClay,
    onSecondary = OnTerracottaClay,
    secondaryContainer = ClayContainer,
    onSecondaryContainer = OnClayContainer,
    tertiary = HarvestGold,
    onTertiary = OnHarvestGold,
    tertiaryContainer = HarvestContainer,
    onTertiaryContainer = OnHarvestContainer,
    background = AlabasterLinen,
    onBackground = DeepLoamInk,
    surface = CardIvory,
    onSurface = DeepLoamInk,
    surfaceVariant = WarmSandSurface,
    onSurfaceVariant = MutedMossInk,
    surfaceContainerLowest = CardIvory,
    surfaceContainerLow = Color(0xFFF6FAF6),
    surfaceContainer = WarmSandSurface,
    surfaceContainerHigh = Color(0xFFDFECE1),
    outline = OutlineStone,
    outlineVariant = OutlineSubtle,
    error = AlertRust,
    onError = OnAlertRust,
    errorContainer = AlertRustContainer,
    onErrorContainer = OnAlertRustContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = SproutEmeraldDark,
    onPrimary = OnSproutEmeraldDark,
    primaryContainer = CanopyContainerDark,
    onPrimaryContainer = OnCanopyContainerDark,
    secondary = TerracottaLightDark,
    onSecondary = OnTerracottaLightDark,
    secondaryContainer = ClayContainerDark,
    onSecondaryContainer = OnClayContainerDark,
    tertiary = HarvestGoldDark,
    onTertiary = OnHarvestGoldDark,
    tertiaryContainer = HarvestContainerDark,
    onTertiaryContainer = OnHarvestContainerDark,
    background = NightLoamBackground,
    onBackground = NightLinenInk,
    surface = NightLoamCard,
    onSurface = NightLinenInk,
    surfaceVariant = NightLoamSurface,
    onSurfaceVariant = NightMossInk,
    surfaceContainerLowest = NightLoamBackground,
    surfaceContainerLow = NightLoamSurface,
    surfaceContainer = NightLoamCard,
    surfaceContainerHigh = Color(0xFF20382A),
    outline = NightOutline,
    outlineVariant = NightOutline,
    error = AlertCoralDark,
    onError = OnAlertCoralDark,
    errorContainer = AlertContainerDark,
    onErrorContainer = OnAlertContainerDark
)

val SoilSenseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun SoilSenseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val telemetryColors = if (darkTheme) {
        SoilTelemetryColors(
            moisture = MoistureCobaltDark,
            optimal = OptimalEmeraldDark,
            warning = WarningAmberDark,
            critical = CriticalRustDark,
            connectedDot = ConnectedDotGreen,
            topBarContainer = DeepCanopyGreen,
            onTopBar = OnForestCanopy,
            phAcidic = PhAcidic,
            phNeutral = OptimalEmeraldDark,
            phAlkaline = MoistureCobaltDark,
            drySand = DrySand,
            nitrogen = OptimalEmeraldDark,
            phosphorus = WarningAmberDark,
            potassium = TerracottaLightDark,
            heroScrimStart = Color(0x4D0E1A12),
            heroScrimEnd = Color(0xF00E1A12)
        )
    } else {
        SoilTelemetryColors(
            moisture = MoistureCobaltLight,
            optimal = OptimalEmeraldLight,
            warning = WarningAmberLight,
            critical = CriticalRustLight,
            connectedDot = ConnectedDotGreen,
            topBarContainer = ForestCanopy,
            onTopBar = OnForestCanopy,
            phAcidic = PhAcidic,
            phNeutral = PhNeutral,
            phAlkaline = PhAlkaline,
            drySand = DrySand,
            nitrogen = NitrogenTone,
            phosphorus = PhosphorusTone,
            potassium = PotassiumTone,
            heroScrimStart = Color(0x331B4D31),
            heroScrimEnd = Color(0xE6143924)
        )
    }

    CompositionLocalProvider(LocalSoilTelemetryColors provides telemetryColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SoilSenseTypography,
            shapes = SoilSenseShapes,
            content = content
        )
    }
}
