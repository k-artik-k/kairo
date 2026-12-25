package app.kairo.core.designsystem

import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

val LocalKairoColors = staticCompositionLocalOf { DarkKairoColors }
val LocalKairoTypography = staticCompositionLocalOf { KairoTypography }
val LocalReducedMotion = staticCompositionLocalOf { false }

object KairoTheme {
    val colors: KairoColors
        @Composable
        @ReadOnlyComposable
        get() = LocalKairoColors.current

    val typography: KairoTypographyTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalKairoTypography.current

    val reducedMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReducedMotion.current
}

object KairoButtonStyles {
    @Composable
    fun primary(): ButtonColors = ButtonDefaults.buttonColors(
        containerColor = KairoTheme.colors.accentPrimary,
        contentColor = KairoTheme.colors.onAccentPrimary,
        disabledContainerColor = KairoTheme.colors.surfaceSecondary,
        disabledContentColor = KairoTheme.colors.textMuted
    )

    @Composable
    fun secondary(): ButtonColors = ButtonDefaults.buttonColors(
        containerColor = KairoTheme.colors.surfaceSecondary,
        contentColor = KairoTheme.colors.textPrimary,
        disabledContainerColor = KairoTheme.colors.surfaceSecondary,
        disabledContentColor = KairoTheme.colors.textMuted
    )

    @Composable
    fun destructive(): ButtonColors = ButtonDefaults.buttonColors(
        containerColor = KairoTheme.colors.statusMissed,
        contentColor = Color.White
    )

    @Composable
    fun subtleBorder(): BorderStroke = BorderStroke(1.dp, KairoTheme.colors.borderMuted)
}

@Composable
fun KairoTheme(
    darkTheme: Boolean = true,
    userReducedMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkKairoColors else LightKairoColors
    val context = LocalContext.current
    val systemReduced = try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    } catch (_: Throwable) {
        false
    }
    val reducedMotion = userReducedMotion || systemReduced

    val materialColorScheme = if (darkTheme) {
        darkColorScheme(
            primary = colors.accentPrimary,
            onPrimary = colors.onAccentPrimary,
            secondary = colors.accentSecondary,
            onSecondary = colors.onAccentSecondary,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.surfacePrimary,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceSecondary,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.borderMuted,
            error = colors.statusMissed,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = colors.accentPrimary,
            onPrimary = colors.onAccentPrimary,
            secondary = colors.accentSecondary,
            onSecondary = colors.onAccentSecondary,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.surfacePrimary,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceSecondary,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.borderMuted,
            error = colors.statusMissed,
            onError = Color.White
        )
    }

    val materialTypography = Typography(
        displayLarge = KairoTypography.display,
        headlineMedium = KairoTypography.pageTitle,
        titleMedium = KairoTypography.sectionTitle,
        titleSmall = KairoTypography.cardTitle,
        bodyMedium = KairoTypography.body,
        bodySmall = KairoTypography.secondary,
        labelSmall = KairoTypography.metadata
    )

    val shapes = Shapes(
        small = RoundedCornerShape(KairoCornerRadius.xs),
        medium = RoundedCornerShape(KairoCornerRadius.md),
        large = RoundedCornerShape(KairoCornerRadius.lg)
    )

    CompositionLocalProvider(
        LocalKairoColors provides colors,
        LocalKairoTypography provides KairoTypography,
        LocalReducedMotion provides reducedMotion
    ) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = materialTypography,
            shapes = shapes,
            content = content
        )
    }
}
