package com.allvens.p90xtracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// ==================== COLOR PALETTE ====================
// Inspired by gym chalk, iron, fire, and determination

// Primary: Electric crimson - the burn, the intensity
val Crimson = Color(0xFFDC2626)
val CrimsonLight = Color(0xFFEF4444)
val CrimsonDark = Color(0xFFB91C1C)

// Secondary: Steel blue - cold iron, discipline
val SteelBlue = Color(0xFF3B82F6)
val SteelBlueDark = Color(0xFF1D4ED8)

// Accent: Electric yellow - energy, warning
val ElectricYellow = Color(0xFFFACC15)
val ElectricYellowDark = Color(0xFFEAB308)

// Success: Neon green - completion, victory
val NeonGreen = Color(0xFF22C55E)
val NeonGreenDark = Color(0xFF16A34A)

// Backgrounds: Deep blacks and charcoal
val Obsidian = Color(0xFF0A0A0A)
val Charcoal = Color(0xFF171717)
val Graphite = Color(0xFF262626)
val Slate = Color(0xFF404040)

// Surface accents
val MidnightBlue = Color(0xFF0F172A)
val DeepPurple = Color(0xFF1E1B4B)

// Text colors
val PureWhite = Color(0xFFFFFFFF)
val OffWhite = Color(0xFFF5F5F5)
val LightGray = Color(0xFFA3A3A3)
val MediumGray = Color(0xFF737373)

// Status colors
val CompletedGreen = Color(0xFF22C55E)
val SkippedYellow = Color(0xFFFACC15)
val RestBlue = Color(0xFF3B82F6)
val PendingGray = Color(0xFF525252)

// Workout category colors
val ResistanceColor = Color(0xFFDC2626)    // Red - strength
val CardioColor = Color(0xFFF97316)         // Orange - heart pumping
val YogaColor = Color(0xFF8B5CF6)           // Purple - zen
val CoreColor = Color(0xFFEC4899)           // Pink - abs
val PlyoColor = Color(0xFFFACC15)           // Yellow - explosive
val MartialArtsColor = Color(0xFF14B8A6)    // Teal - discipline
val StretchColor = Color(0xFF06B6D4)        // Cyan - flexibility
val RecoveryColor = Color(0xFF6366F1)       // Indigo - rest

private val DarkColorScheme = darkColorScheme(
    primary = Crimson,
    onPrimary = PureWhite,
    primaryContainer = CrimsonDark,
    onPrimaryContainer = OffWhite,

    secondary = SteelBlue,
    onSecondary = PureWhite,
    secondaryContainer = SteelBlueDark,
    onSecondaryContainer = OffWhite,

    tertiary = ElectricYellow,
    onTertiary = Obsidian,
    tertiaryContainer = ElectricYellowDark,
    onTertiaryContainer = Obsidian,

    background = Obsidian,
    onBackground = OffWhite,

    surface = Charcoal,
    onSurface = OffWhite,
    surfaceVariant = Graphite,
    onSurfaceVariant = LightGray,

    error = Color(0xFFEF4444),
    onError = PureWhite,

    outline = Slate,
    outlineVariant = Graphite
)

// Light theme for those who prefer it (still bold)
private val LightColorScheme = lightColorScheme(
    primary = CrimsonDark,
    onPrimary = PureWhite,
    primaryContainer = Color(0xFFFEE2E2),
    onPrimaryContainer = CrimsonDark,

    secondary = SteelBlueDark,
    onSecondary = PureWhite,
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = SteelBlueDark,

    tertiary = ElectricYellowDark,
    onTertiary = Obsidian,
    tertiaryContainer = Color(0xFFFEF9C3),
    onTertiaryContainer = Color(0xFF713F12),

    background = Color(0xFFFAFAFA),
    onBackground = Charcoal,

    surface = PureWhite,
    onSurface = Charcoal,
    surfaceVariant = Color(0xFFF5F5F5),
    onSurfaceVariant = Slate,

    error = Color(0xFFDC2626),
    onError = PureWhite,

    outline = Color(0xFFD4D4D4),
    outlineVariant = Color(0xFFE5E5E5)
)

@Composable
fun P90XTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            // statusBarColor / navigationBarColor are no-ops once the app is edge-to-edge on
            // API 35+; only the icon tint still needs setting. The old code also cast
            // view.context straight to Activity, which throws outside an Activity window.
            val window = view.context.findActivity()?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = P90XTypography,
        content = content
    )
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
