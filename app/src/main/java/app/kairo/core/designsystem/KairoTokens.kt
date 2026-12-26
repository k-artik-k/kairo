package app.kairo.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class KairoColors(
    val isDark: Boolean,
    val background: Color,
    val surfacePrimary: Color,
    val surfaceSecondary: Color,
    val surfaceElevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentPrimary: Color,
    val onAccentPrimary: Color,
    val accentSecondary: Color,
    val onAccentSecondary: Color,
    val borderMuted: Color,
    val borderStrong: Color,
    val statusAvailable: Color,
    val statusCompleted: Color,
    val statusUpcoming: Color,
    val statusMissed: Color,
    val statusRestored: Color,
    val statusExcused: Color,
    val statusPaused: Color
)

val DarkKairoColors = KairoColors(
    isDark = true,
    background = Color(0xFF101311),
    surfacePrimary = Color(0xFF181D19),
    surfaceSecondary = Color(0xFF222923),
    surfaceElevated = Color(0xFF2A322B),
    textPrimary = Color(0xFFF3F1E8),
    textSecondary = Color(0xFFA5ADA1),
    textMuted = Color(0xFF798175),
    accentPrimary = Color(0xFFC7E86A),
    onAccentPrimary = Color(0xFF12180A),
    accentSecondary = Color(0xFFF19A75),
    onAccentSecondary = Color(0xFF241109),
    borderMuted = Color(0xFF343B34),
    borderStrong = Color(0xFF4B554B),
    statusAvailable = Color(0xFFC7E86A),
    statusCompleted = Color(0xFF8CD775),
    statusUpcoming = Color(0xFFA5ADA1),
    statusMissed = Color(0xFFEB7B6F),
    statusRestored = Color(0xFF7CC6FE),
    statusExcused = Color(0xFFD6B96E),
    statusPaused = Color(0xFF8C948A)
)

val LightKairoColors = KairoColors(
    isDark = false,
    background = Color(0xFFF6F3EB),
    surfacePrimary = Color(0xFFFFFFFF),
    surfaceSecondary = Color(0xFFEEECE3),
    surfaceElevated = Color(0xFFE5E2D6),
    textPrimary = Color(0xFF252A23),
    textSecondary = Color(0xFF5F655B),
    textMuted = Color(0xFF7A8075),
    accentPrimary = Color(0xFF567A34),
    onAccentPrimary = Color(0xFFFFFFFF),
    accentSecondary = Color(0xFFC75E34),
    onAccentSecondary = Color(0xFFFFFFFF),
    borderMuted = Color(0xFFDAD6C8),
    borderStrong = Color(0xFFBDB8A8),
    statusAvailable = Color(0xFF567A34),
    statusCompleted = Color(0xFF3C6E2E),
    statusUpcoming = Color(0xFF5F655B),
    statusMissed = Color(0xFFC4463B),
    statusRestored = Color(0xFF2B6EA6),
    statusExcused = Color(0xFF9E7722),
    statusPaused = Color(0xFF74796F)
)

object KairoSpacing {
    val xxs: Dp = 4.dp
    val xs: Dp = 8.dp
    val sm: Dp = 12.dp
    val md: Dp = 16.dp
    val lg: Dp = 20.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
    val xxxl: Dp = 48.dp

    val screenHorizontal: Dp = 20.dp
    val sectionGap: Dp = 24.dp
    val minTouchTarget: Dp = 48.dp
}

object KairoCornerRadius {
    val none: Dp = 0.dp
    val xs: Dp = 6.dp
    val sm: Dp = 10.dp
    val md: Dp = 14.dp
    val lg: Dp = 20.dp
    val pill: Dp = 999.dp
}

object KairoElevation {
    val none: Dp = 0.dp
    val subtle: Dp = 1.dp
    val card: Dp = 2.dp
    val floating: Dp = 6.dp
}

object KairoIconSizes {
    val xs: Dp = 14.dp
    val sm: Dp = 18.dp
    val md: Dp = 22.dp
    val lg: Dp = 28.dp
    val xl: Dp = 40.dp
}

object KairoMotion {
    const val fastMs: Int = 140
    const val standardMs: Int = 220
    const val emphasizedMs: Int = 340
}

val HabitSwatchPalette: List<Long> = listOf(
    0xFFC7E86A, // Electric Lime
    0xFFF19A75, // Warm Tangerine
    0xFF7CC6FE, // Sky Slate
    0xFF8CD775, // Meadow Moss
    0xFFE57368, // Terracotta Coral
    0xFFE7C968, // Warm Citrus
    0xFFC9A6F5, // Lavender Stone
    0xFF77D5C4  // Seafoam Pine
)

object KairoSwatchUtils {
    /**
     * Deepens bright pastel habit accents when rendered on bright Light-theme surfaces
     * so foreground icons and thin completion rings maintain accessible contrast.
     */
    fun adaptForSurface(baseColor: Color, darkTheme: Boolean): Color {
        if (darkTheme) return baseColor
        val lum = baseColor.luminance()
        if (lum <= 0.30f) return baseColor
        val factor = when {
            lum > 0.70f -> 0.44f
            lum > 0.50f -> 0.54f
            else -> 0.66f
        }
        return Color(
            red = (baseColor.red * factor).coerceIn(0f, 1f),
            green = (baseColor.green * factor).coerceIn(0f, 1f),
            blue = (baseColor.blue * factor).coerceIn(0f, 1f),
            alpha = baseColor.alpha
        )
    }

    fun adaptForSurface(colorHex: Long, darkTheme: Boolean): Color =
        adaptForSurface(Color(colorHex), darkTheme)
}
