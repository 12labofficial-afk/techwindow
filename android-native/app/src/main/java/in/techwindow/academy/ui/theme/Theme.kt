package `in`.techwindow.academy.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

// Tech Window brand accents — same in both themes, kept in sync with the website's theme.css
val TwBlue = Color(0xFF1D4ED8)
val TwBlue2 = Color(0xFF2563EB)
val TwRed = Color(0xFFDC2626)
val TwYellow = Color(0xFFFBBF24)
val TwGreen = Color(0xFF22A559)

/** The surface colors that flip between light and night mode (Settings tab). */
data class TwPalette(
    val ink: Color,
    val muted: Color,
    val bg: Color,
    val line: Color,
    val card: Color,
)

val LightTwPalette = TwPalette(
    ink = Color(0xFF10213F), muted = Color(0xFF5B6B8C),
    bg = Color(0xFFEAF1FC), line = Color(0xFFD5E1F5), card = Color(0xFFFFFFFF),
)
val DarkTwPalette = TwPalette(
    ink = Color(0xFFEAF1FC), muted = Color(0xFF9FB0D1),
    bg = Color(0xFF0B1424), line = Color(0xFF26355A), card = Color(0xFF131F38),
)

val LocalTwPalette = staticCompositionLocalOf { LightTwPalette }

// Back-compat top-level accessors for code that still reads these outside a palette lookup —
// not theme-aware; prefer LocalTwPalette.current inside composables.
val TwInk get() = LightTwPalette.ink
val TwMuted get() = LightTwPalette.muted
val TwBg get() = LightTwPalette.bg
val TwLine get() = LightTwPalette.line
val TwCard get() = LightTwPalette.card

private fun colorsFor(p: TwPalette, dark: Boolean) = if (dark) darkColorScheme(
    primary = TwBlue2, onPrimary = Color.White, secondary = TwRed, onSecondary = Color.White,
    tertiary = TwYellow, background = p.bg, onBackground = p.ink, surface = p.card, onSurface = p.ink,
    surfaceVariant = Color(0xFF1B2846), onSurfaceVariant = p.muted, outline = p.line, error = TwRed,
) else lightColorScheme(
    primary = TwBlue, onPrimary = Color.White, secondary = TwRed, onSecondary = Color.White,
    tertiary = TwYellow, background = p.bg, onBackground = p.ink, surface = p.card, onSurface = p.ink,
    surfaceVariant = Color(0xFFF2F6FD), onSurfaceVariant = p.muted, outline = p.line, error = TwRed,
)

private val TwShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val TwType = Typography(
    headlineLarge = Typography().headlineLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp),
    headlineMedium = Typography().headlineMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-0.3).sp),
    titleLarge = Typography().titleLarge.copy(fontWeight = FontWeight.ExtraBold),
    titleMedium = Typography().titleMedium.copy(fontWeight = FontWeight.Bold),
    bodyLarge = Typography().bodyLarge.copy(fontWeight = FontWeight.Medium),
    labelLarge = Typography().labelLarge.copy(fontWeight = FontWeight.Bold),
)

@Composable
fun TechWindowTheme(content: @Composable () -> Unit) {
    val appTheme by ThemeManager.theme.collectAsState()
    val dark = when (appTheme) {
        AppTheme.DARK -> true
        AppTheme.LIGHT -> false
        AppTheme.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (dark) DarkTwPalette else LightTwPalette
    CompositionLocalProvider(LocalTwPalette provides palette) {
        MaterialTheme(
            colorScheme = colorsFor(palette, dark),
            typography = TwType,
            shapes = TwShapes,
            content = content,
        )
    }
}
