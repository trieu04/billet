package vn.devt.billet.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.devt.billet.R

/** Token ngữ nghĩa của Billet (docs/brand/colors.md). Màn hình chỉ dùng token, không viết mã màu. */
@Immutable
data class BilletColors(
    val canvas: Color,
    val surface: Color,
    val sunken: Color,
    val line: Color,
    val text: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val accentText: Color,
    val accentSoft: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val isDark: Boolean,
)

val LightColors = BilletColors(
    canvas = Color(0xFFF7F0E6),
    surface = Color(0xFFFFFCF7),
    sunken = Color(0xFFF0E7D9),
    line = Color(0xFFE6DCCB),
    text = Color(0xFF2A2521),
    textSecondary = Color(0xFF685E54),
    textMuted = Color(0xFF857A6E),
    accent = Color(0xFFE3705A),
    onAccent = Color(0xFF2A2521),
    accentText = Color(0xFF8F3B28),
    accentSoft = Color(0xFFFBE0D8),
    success = Color(0xFF2F5A33),
    successSoft = Color(0xFFDCEBD5),
    warning = Color(0xFF744E00),
    warningSoft = Color(0xFFF6E6BE),
    danger = Color(0xFFB3261E),
    dangerSoft = Color(0xFFFADBD8),
    isDark = false,
)

val DarkColors = BilletColors(
    canvas = Color(0xFF1B1714),
    surface = Color(0xFF2A2521),
    sunken = Color(0xFF39322C),
    line = Color(0xFF463D36),
    text = Color(0xFFFFFCF7),
    textSecondary = Color(0xFFC9BDB0),
    textMuted = Color(0xFF9F9286),
    accent = Color(0xFFEE8B76),
    onAccent = Color(0xFF2A2521),
    accentText = Color(0xFFF5AF9F),
    accentSoft = Color(0xFF59302A),
    success = Color(0xFFA8D3A0),
    successSoft = Color(0xFF2E4430),
    warning = Color(0xFFE9C46F),
    warningSoft = Color(0xFF4A3B17),
    danger = Color(0xFFF4A59C),
    dangerSoft = Color(0xFF5C2420),
    isDark = true,
)

private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** Nunito ExtraBold dành riêng cho số tiền và tiêu đề lớn. */
val MoneyFont = FontFamily(Font(R.font.nunito_extrabold, FontWeight.ExtraBold))

private fun display(size: Int, line: Int) = TextStyle(
    fontFamily = MoneyFont,
    fontWeight = FontWeight.ExtraBold,
    fontSize = size.sp,
    lineHeight = line.sp,
)

private fun text(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = Inter,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
)

private val BilletTypography = Typography(
    displayLarge = display(48, 54),
    displayMedium = display(40, 46),
    displaySmall = display(32, 38),
    headlineLarge = display(28, 34),
    headlineMedium = display(24, 30),
    headlineSmall = display(20, 26),
    titleLarge = text(20, 26, FontWeight.Bold),
    titleMedium = text(16, 22, FontWeight.SemiBold),
    titleSmall = text(14, 20, FontWeight.SemiBold),
    bodyLarge = text(16, 24),
    bodyMedium = text(14, 20),
    bodySmall = text(13, 18),
    labelLarge = text(15, 20, FontWeight.SemiBold),
    labelMedium = text(13, 18, FontWeight.Medium),
    labelSmall = text(12, 16, FontWeight.Medium),
)

private val BilletShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val LocalBilletColors = staticCompositionLocalOf { LightColors }

object Billet {
    val colors: BilletColors
        @Composable @ReadOnlyComposable
        get() = LocalBilletColors.current
    val type: Typography
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography
}

@Composable
fun BilletTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val base = if (dark) darkColorScheme() else lightColorScheme()
    CompositionLocalProvider(LocalBilletColors provides colors, LocalContentColor provides colors.text) {
        MaterialTheme(
            colorScheme = base.copy(
                primary = colors.accent,
                onPrimary = colors.onAccent,
                primaryContainer = colors.accentSoft,
                onPrimaryContainer = colors.text,
                secondary = colors.accentText,
                onSecondary = colors.surface,
                secondaryContainer = colors.accentSoft,
                onSecondaryContainer = colors.text,
                tertiary = colors.success,
                onTertiary = colors.surface,
                tertiaryContainer = colors.successSoft,
                onTertiaryContainer = colors.success,
                error = colors.danger,
                onError = colors.surface,
                errorContainer = colors.dangerSoft,
                onErrorContainer = colors.danger,
                background = colors.canvas,
                onBackground = colors.text,
                surface = colors.canvas,
                onSurface = colors.text,
                surfaceVariant = colors.sunken,
                onSurfaceVariant = colors.textSecondary,
                surfaceContainerLowest = colors.surface,
                surfaceContainerLow = colors.surface,
                surfaceContainer = colors.surface,
                surfaceContainerHigh = colors.surface,
                surfaceContainerHighest = colors.sunken,
                outline = colors.textMuted,
                outlineVariant = colors.line,
                inverseSurface = colors.text,
                inverseOnSurface = colors.canvas,
                inversePrimary = colors.accent,
            ),
            typography = BilletTypography,
            shapes = BilletShapes,
            content = content,
        )
    }
}

/** Màu hex của danh mục từ API; mã hỏng rơi về màu đường kẻ. */
@Composable
@ReadOnlyComposable
fun categoryColor(hex: String?): Color {
    val fallback = Billet.colors.line
    val value = hex?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16) ?: return fallback
    return Color(0xFF000000 or value)
}
