package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class AppThemePalette(
    val displayName: String,
    val swatchColor: Color,
    val accentColor: Color
) {
    ROSE_QUARTZ("Rose Quartz", RosePrimary, WarmGoldTertiary),
    VELVET_BERRY("Velvet Berry", VelvetPrimaryLight, VelvetTertiaryLight),
    LAVENDER_DUSK("Lavender Dusk", LavenderPrimaryLight, LavenderTertiaryLight),
    SUNSET_PEACH("Sunset Peach", PeachPrimaryLight, PeachTertiaryLight),
    SAGE_GARDEN("Sage Garden", SagePrimaryLight, SageTertiaryLight),
    STARRY_INDIGO("Starry Indigo", IndigoPrimaryLight, IndigoTertiaryLight);

    companion object {
        fun fromRaw(raw: String?): AppThemePalette =
            entries.firstOrNull { it.name == raw } ?: ROSE_QUARTZ
    }
}

enum class ChatBubbleStyle(val label: String) {
    CLASSIC("Classic"),
    PILL("Pill Cloud"),
    LOVE_LETTER("Love Letter");

    companion object {
        fun fromRaw(raw: String?): ChatBubbleStyle =
            entries.firstOrNull { it.name == raw } ?: CLASSIC
    }
}

enum class ChatBackgroundPattern(val label: String) {
    GLOW("Warm Glow"),
    HEARTS("Floating Hearts"),
    STARS("Starry Night"),
    CONFETTI("Soft Dots");

    companion object {
        fun fromRaw(raw: String?): ChatBackgroundPattern =
            entries.firstOrNull { it.name == raw } ?: GLOW
    }
}

private fun lightSchemeFor(palette: AppThemePalette): ColorScheme = when (palette) {
    AppThemePalette.ROSE_QUARTZ -> lightColorScheme(
        primary = RosePrimary,
        onPrimary = RoseOnPrimary,
        primaryContainer = RoseContainer,
        onPrimaryContainer = RoseOnContainer,
        secondary = PlumSecondary,
        onSecondary = PlumOnSecondary,
        secondaryContainer = PlumContainer,
        onSecondaryContainer = PlumOnContainer,
        tertiary = WarmGoldTertiary,
        onTertiary = WarmGoldOnTertiary,
        tertiaryContainer = WarmGoldContainer,
        onTertiaryContainer = WarmGoldOnContainer,
        background = LightBackground,
        onBackground = LightOnBackground,
        surface = LightSurface,
        onSurface = LightOnSurface,
        surfaceVariant = LightSurfaceVariant,
        onSurfaceVariant = LightOnSurfaceVariant,
        surfaceContainerLow = LightSurfaceContainerLow,
        surfaceContainer = LightSurfaceContainer,
        surfaceContainerHigh = LightSurfaceContainerHigh,
        outline = LightOutline,
        outlineVariant = LightOutlineVariant,
        error = ErrorRed
    )

    AppThemePalette.VELVET_BERRY -> lightColorScheme(
        primary = VelvetPrimaryLight,
        onPrimary = Color.White,
        primaryContainer = VelvetContainerLight,
        onPrimaryContainer = Color(0xFF3E0017),
        secondary = VelvetSecondaryLight,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFFDCE5),
        onSecondaryContainer = Color(0xFF2B101C),
        tertiary = VelvetTertiaryLight,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFFE1C8),
        onTertiaryContainer = Color(0xFF321700),
        background = Color(0xFFFFF8F9),
        onBackground = Color(0xFF23181C),
        surface = Color(0xFFFFF8F9),
        onSurface = Color(0xFF23181C),
        surfaceVariant = Color(0xFFF7E4EA),
        onSurfaceVariant = Color(0xFF5D434B),
        surfaceContainerLow = Color(0xFFFDF0F4),
        surfaceContainer = Color(0xFFF8E7EC),
        surfaceContainerHigh = Color(0xFFF2DCE3),
        outline = Color(0xFF8C6E77),
        outlineVariant = Color(0xFFDFC2CB),
        error = ErrorRed
    )

    AppThemePalette.LAVENDER_DUSK -> lightColorScheme(
        primary = LavenderPrimaryLight,
        onPrimary = Color.White,
        primaryContainer = LavenderContainerLight,
        onPrimaryContainer = Color(0xFF25065A),
        secondary = LavenderSecondaryLight,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFEBDFFD),
        onSecondaryContainer = Color(0xFF22153A),
        tertiary = LavenderTertiaryLight,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFFD8EC),
        onTertiaryContainer = Color(0xFF3A0727),
        background = Color(0xFFFCF9FF),
        onBackground = Color(0xFF1E1A25),
        surface = Color(0xFFFCF9FF),
        onSurface = Color(0xFF1E1A25),
        surfaceVariant = Color(0xFFEEE8F7),
        onSurfaceVariant = Color(0xFF4F465E),
        surfaceContainerLow = Color(0xFFF6F2FC),
        surfaceContainer = Color(0xFFF0EAF8),
        surfaceContainerHigh = Color(0xFFE9E1F4),
        outline = Color(0xFF7D728E),
        outlineVariant = Color(0xFFD2C7E1),
        error = ErrorRed
    )

    AppThemePalette.SUNSET_PEACH -> lightColorScheme(
        primary = PeachPrimaryLight,
        onPrimary = Color.White,
        primaryContainer = PeachContainerLight,
        onPrimaryContainer = Color(0xFF3F0D04),
        secondary = PeachSecondaryLight,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFFDED6),
        onSecondaryContainer = Color(0xFF34140D),
        tertiary = PeachTertiaryLight,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFFE5C7),
        onTertiaryContainer = Color(0xFF321A00),
        background = Color(0xFFFFF9F6),
        onBackground = Color(0xFF251A17),
        surface = Color(0xFFFFF9F6),
        onSurface = Color(0xFF251A17),
        surfaceVariant = Color(0xFFF7E7E1),
        onSurfaceVariant = Color(0xFF5D4842),
        surfaceContainerLow = Color(0xFFFEF3EE),
        surfaceContainer = Color(0xFFFAECE6),
        surfaceContainerHigh = Color(0xFFF4E2DB),
        outline = Color(0xFF8C736C),
        outlineVariant = Color(0xFFE0C8C0),
        error = ErrorRed
    )

    AppThemePalette.SAGE_GARDEN -> lightColorScheme(
        primary = SagePrimaryLight,
        onPrimary = Color.White,
        primaryContainer = SageContainerLight,
        onPrimaryContainer = Color(0xFF06291D),
        secondary = SageSecondaryLight,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFD6EAE0),
        onSecondaryContainer = Color(0xFF10251C),
        tertiary = SageTertiaryLight,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFFE4C4),
        onTertiaryContainer = Color(0xFF2E1900),
        background = Color(0xFFF8FCF9),
        onBackground = Color(0xFF181F1B),
        surface = Color(0xFFF8FCF9),
        onSurface = Color(0xFF181F1B),
        surfaceVariant = Color(0xFFE4EFE9),
        onSurfaceVariant = Color(0xFF42514A),
        surfaceContainerLow = Color(0xFFF1F8F4),
        surfaceContainer = Color(0xFFEAF3EE),
        surfaceContainerHigh = Color(0xFFE1ECE6),
        outline = Color(0xFF708278),
        outlineVariant = Color(0xFFC5D6CD),
        error = ErrorRed
    )

    AppThemePalette.STARRY_INDIGO -> lightColorScheme(
        primary = IndigoPrimaryLight,
        onPrimary = Color.White,
        primaryContainer = IndigoContainerLight,
        onPrimaryContainer = Color(0xFF061B4D),
        secondary = IndigoSecondaryLight,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFDFE4F8),
        onSecondaryContainer = Color(0xFF141B31),
        tertiary = IndigoTertiaryLight,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFF9DDF6),
        onTertiaryContainer = Color(0xFF330F32),
        background = Color(0xFFF8FAFF),
        onBackground = Color(0xFF191C26),
        surface = Color(0xFFF8FAFF),
        onSurface = Color(0xFF191C26),
        surfaceVariant = Color(0xFFE6EBF7),
        onSurfaceVariant = Color(0xFF454C60),
        surfaceContainerLow = Color(0xFFF1F4FC),
        surfaceContainer = Color(0xFFEAEFF9),
        surfaceContainerHigh = Color(0xFFE2E8F5),
        outline = Color(0xFF747C93),
        outlineVariant = Color(0xFFC8D0E4),
        error = ErrorRed
    )
}

private fun darkSchemeFor(palette: AppThemePalette): ColorScheme = when (palette) {
    AppThemePalette.ROSE_QUARTZ -> darkColorScheme(
        primary = DarkRosePrimary,
        onPrimary = DarkRoseOnPrimary,
        primaryContainer = DarkRoseContainer,
        onPrimaryContainer = DarkRoseOnContainer,
        secondary = DarkPlumSecondary,
        onSecondary = DarkPlumOnSecondary,
        secondaryContainer = DarkPlumContainer,
        onSecondaryContainer = DarkPlumOnContainer,
        tertiary = DarkGoldTertiary,
        onTertiary = DarkGoldOnTertiary,
        tertiaryContainer = DarkGoldContainer,
        onTertiaryContainer = DarkGoldOnContainer,
        background = DarkBackground,
        onBackground = DarkOnBackground,
        surface = DarkSurface,
        onSurface = DarkOnSurface,
        surfaceVariant = DarkSurfaceVariant,
        onSurfaceVariant = DarkOnSurfaceVariant,
        surfaceContainerLow = DarkSurfaceContainerLow,
        surfaceContainer = DarkSurfaceContainer,
        surfaceContainerHigh = DarkSurfaceContainerHigh,
        outline = DarkOutline,
        outlineVariant = DarkOutlineVariant,
        error = DarkErrorRed
    )

    AppThemePalette.VELVET_BERRY -> darkColorScheme(
        primary = VelvetPrimaryDark,
        onPrimary = Color(0xFF560A23),
        primaryContainer = VelvetContainerDark,
        onPrimaryContainer = VelvetContainerLight,
        secondary = Color(0xFFE5B8C6),
        onSecondary = Color(0xFF41232E),
        secondaryContainer = Color(0xFF593845),
        onSecondaryContainer = Color(0xFFFFDCE5),
        tertiary = Color(0xFFF4C193),
        onTertiary = Color(0xFF492607),
        tertiaryContainer = Color(0xFF633B1A),
        onTertiaryContainer = Color(0xFFFFE1C8),
        background = Color(0xFF171114),
        onBackground = Color(0xFFF6E3E9),
        surface = Color(0xFF171114),
        onSurface = Color(0xFFF6E3E9),
        surfaceVariant = Color(0xFF2D2126),
        onSurfaceVariant = Color(0xFFD5B9C2),
        surfaceContainerLow = Color(0xFF20171B),
        surfaceContainer = Color(0xFF261C21),
        surfaceContainerHigh = Color(0xFF31242A),
        outline = Color(0xFF9C808A),
        outlineVariant = Color(0xFF4C3940),
        error = DarkErrorRed
    )

    AppThemePalette.LAVENDER_DUSK -> darkColorScheme(
        primary = LavenderPrimaryDark,
        onPrimary = Color(0xFF38196D),
        primaryContainer = LavenderContainerDark,
        onPrimaryContainer = LavenderContainerLight,
        secondary = Color(0xFFD2C1EB),
        onSecondary = Color(0xFF35284C),
        secondaryContainer = Color(0xFF4B3D64),
        onSecondaryContainer = Color(0xFFEBDFFD),
        tertiary = Color(0xFFF2B6D6),
        onTertiary = Color(0xFF4C1C38),
        tertiaryContainer = Color(0xFF66324F),
        onTertiaryContainer = Color(0xFFFFD8EC),
        background = Color(0xFF14121B),
        onBackground = Color(0xFFEBE5F5),
        surface = Color(0xFF14121B),
        onSurface = Color(0xFFEBE5F5),
        surfaceVariant = Color(0xFF262232),
        onSurfaceVariant = Color(0xFFC9C0D9),
        surfaceContainerLow = Color(0xFF1B1824),
        surfaceContainer = Color(0xFF211D2C),
        surfaceContainerHigh = Color(0xFF2B2639),
        outline = Color(0xFF9187A3),
        outlineVariant = Color(0xFF443D56),
        error = DarkErrorRed
    )

    AppThemePalette.SUNSET_PEACH -> darkColorScheme(
        primary = PeachPrimaryDark,
        onPrimary = Color(0xFF56180B),
        primaryContainer = PeachContainerDark,
        onPrimaryContainer = PeachContainerLight,
        secondary = Color(0xFFE8BCB2),
        onSecondary = Color(0xFF44251F),
        secondaryContainer = Color(0xFF5D3A33),
        onSecondaryContainer = Color(0xFFFFDED6),
        tertiary = Color(0xFFF7C389),
        onTertiary = Color(0xFF4B2B03),
        tertiaryContainer = Color(0xFF654016),
        onTertiaryContainer = Color(0xFFFFE5C7),
        background = Color(0xFF181210),
        onBackground = Color(0xFFF5E5E0),
        surface = Color(0xFF181210),
        onSurface = Color(0xFFF5E5E0),
        surfaceVariant = Color(0xFF2E2320),
        onSurfaceVariant = Color(0xFFD5BEB7),
        surfaceContainerLow = Color(0xFF211916),
        surfaceContainer = Color(0xFF271E1B),
        surfaceContainerHigh = Color(0xFF322723),
        outline = Color(0xFF9B837C),
        outlineVariant = Color(0xFF4C3C37),
        error = DarkErrorRed
    )

    AppThemePalette.SAGE_GARDEN -> darkColorScheme(
        primary = SagePrimaryDark,
        onPrimary = Color(0xFF0A3829),
        primaryContainer = SageContainerDark,
        onPrimaryContainer = SageContainerLight,
        secondary = Color(0xFFB7CFC3),
        onSecondary = Color(0xFF21362D),
        secondaryContainer = Color(0xFF374D43),
        onSecondaryContainer = Color(0xFFD6EAE0),
        tertiary = Color(0xFFF0C38E),
        onTertiary = Color(0xFF472A06),
        tertiaryContainer = Color(0xFF613F19),
        onTertiaryContainer = Color(0xFFFFE4C4),
        background = Color(0xFF101714),
        onBackground = Color(0xFFE0ECE6),
        surface = Color(0xFF101714),
        onSurface = Color(0xFFE0ECE6),
        surfaceVariant = Color(0xFF202B25),
        onSurfaceVariant = Color(0xFFB8C9C0),
        surfaceContainerLow = Color(0xFF161F1B),
        surfaceContainer = Color(0xFF1B2520),
        surfaceContainerHigh = Color(0xFF24312A),
        outline = Color(0xFF81948A),
        outlineVariant = Color(0xFF394941),
        error = DarkErrorRed
    )

    AppThemePalette.STARRY_INDIGO -> darkColorScheme(
        primary = IndigoPrimaryDark,
        onPrimary = Color(0xFF0E255C),
        primaryContainer = IndigoContainerDark,
        onPrimaryContainer = IndigoContainerLight,
        secondary = Color(0xFFBFC7E4),
        onSecondary = Color(0xFF252E47),
        secondaryContainer = Color(0xFF3B4460),
        onSecondaryContainer = Color(0xFFDFE4F8),
        tertiary = Color(0xFFEABAE3),
        onTertiary = Color(0xFF482145),
        tertiaryContainer = Color(0xFF61375D),
        onTertiaryContainer = Color(0xFFF9DDF6),
        background = Color(0xFF0F131D),
        onBackground = Color(0xFFE2E7F5),
        surface = Color(0xFF0F131D),
        onSurface = Color(0xFFE2E7F5),
        surfaceVariant = Color(0xFF202638),
        onSurfaceVariant = Color(0xFFBAC2D8),
        surfaceContainerLow = Color(0xFF151A28),
        surfaceContainer = Color(0xFF1B2131),
        surfaceContainerHigh = Color(0xFF242B3F),
        outline = Color(0xFF848DA5),
        outlineVariant = Color(0xFF394158),
        error = DarkErrorRed
    )
}

val JustUsShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Composable
fun JustUsTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    palette: AppThemePalette = AppThemePalette.ROSE_QUARTZ,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) darkSchemeFor(palette) else lightSchemeFor(palette)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = JustUsTypography,
        shapes = JustUsShapes,
        content = content
    )
}
