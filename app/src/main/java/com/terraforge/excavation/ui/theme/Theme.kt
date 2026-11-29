package com.terraforge.excavation.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.terraforge.excavation.R

object TerraForgeColors {
    val ParchmentSurface = Color(0xFFE6D5B8)
    val ParchmentBg = ParchmentSurface
    val ParchmentElevated = Color(0xFFD9C3A1)
    val ParchmentSlot = Color(0xFFCBB490)
    val LeatherBorder = Color(0xFF593B25)
    val CreamHighlight = Color(0xFFF7EEDB)
    val CreamCard = CreamHighlight
    val WaxRuby = Color(0xFFB52B36)
    val WaxRubyHover = Color(0xFF9E232D)
    val InkPrimary = Color(0xFF24170F)
    val InkTitle = InkPrimary
    val InkSecondary = Color(0xFF6E5641)
    val InkMuted = InkSecondary
    val ForestEmerald = Color(0xFF166534)
    val EmeraldSuccess = ForestEmerald
    val AmberGold = Color(0xFFF59E0B)
    val DeepVoid = Color(0xFF0D131A)
    val DarkSurface = DeepVoid
    val SlateDark = Color(0xFF0F172A)
}

val CinzelFontFamily = FontFamily(
    Font(R.font.cinzel, FontWeight.SemiBold),
    Font(R.font.cinzel, FontWeight.Bold)
)

val PlusJakartaSansFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

val JetBrainsMonoFamily = JetBrainsMonoFontFamily

val TerraForgeTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = CinzelFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = CinzelFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontFamily = CinzelFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp
    ),
    titleMedium = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 19.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 15.sp
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        lineHeight = 13.sp
    )
)

val TerraForgeShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

private val ParchmentColorScheme = lightColorScheme(
    primary = TerraForgeColors.WaxRuby,
    onPrimary = TerraForgeColors.CreamHighlight,
    primaryContainer = TerraForgeColors.ParchmentSlot,
    onPrimaryContainer = TerraForgeColors.InkPrimary,
    secondary = TerraForgeColors.LeatherBorder,
    onSecondary = TerraForgeColors.CreamHighlight,
    secondaryContainer = TerraForgeColors.ParchmentSurface,
    onSecondaryContainer = TerraForgeColors.InkPrimary,
    tertiary = TerraForgeColors.ForestEmerald,
    onTertiary = TerraForgeColors.CreamHighlight,
    background = TerraForgeColors.InkPrimary,
    onBackground = TerraForgeColors.InkPrimary,
    surface = TerraForgeColors.ParchmentSurface,
    onSurface = TerraForgeColors.InkPrimary,
    surfaceVariant = TerraForgeColors.ParchmentSlot,
    onSurfaceVariant = TerraForgeColors.InkSecondary,
    outline = TerraForgeColors.LeatherBorder
)

@Composable
fun TerraForgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ParchmentColorScheme,
        typography = TerraForgeTypography,
        shapes = TerraForgeShapes,
        content = content
    )
}
