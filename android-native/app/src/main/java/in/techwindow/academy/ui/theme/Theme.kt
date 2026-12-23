package `in`.techwindow.academy.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

// Tech Window brand palette (kept in sync with the website's theme.css)
val TwBlue = Color(0xFF1D4ED8)
val TwBlue2 = Color(0xFF2563EB)
val TwRed = Color(0xFFDC2626)
val TwYellow = Color(0xFFFBBF24)
val TwGreen = Color(0xFF22A559)
val TwInk = Color(0xFF10213F)
val TwMuted = Color(0xFF5B6B8C)
val TwBg = Color(0xFFEAF1FC)
val TwLine = Color(0xFFD5E1F5)
val TwCard = Color(0xFFFFFFFF)

private val TwColors = lightColorScheme(
    primary = TwBlue,
    onPrimary = Color.White,
    secondary = TwRed,
    onSecondary = Color.White,
    tertiary = TwYellow,
    background = TwBg,
    onBackground = TwInk,
    surface = TwCard,
    onSurface = TwInk,
    surfaceVariant = Color(0xFFF2F6FD),
    onSurfaceVariant = TwMuted,
    outline = TwLine,
    error = TwRed,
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
    MaterialTheme(
        colorScheme = TwColors,
        typography = TwType,
        shapes = TwShapes,
        content = content,
    )
}
