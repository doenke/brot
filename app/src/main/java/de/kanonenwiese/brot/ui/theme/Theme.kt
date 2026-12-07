package de.kanonenwiese.brot.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.kanonenwiese.brot.R

// Warm bread colours from the planning view draft.
object BrotColors {
    val Crust = Color(0xFFB8612A)
    val CrustDark = Color(0xFF8F4A1F)
    val Dark = Color(0xFF2B2118)
    val Ground = Color(0xFFFBF8F3)
    val Line = Color(0xFFE8E0D4)
    val Muted = Color(0xFF6E6255)
    val Night = Color(0xFF3A2F25)
    val Danger = Color(0xFFB3261E)
}

val Bricolage = FontFamily(
    Font(R.font.bricolage_600, FontWeight.SemiBold),
    Font(R.font.bricolage_700, FontWeight.Bold),
    Font(R.font.bricolage_800, FontWeight.ExtraBold),
)

val Inter = FontFamily(
    Font(R.font.inter_400, FontWeight.Normal),
    Font(R.font.inter_500, FontWeight.Medium),
    Font(R.font.inter_600, FontWeight.SemiBold),
    Font(R.font.inter_700, FontWeight.Bold),
)

private val base = Typography()

private fun TextStyle.display() = copy(fontFamily = Bricolage, fontWeight = FontWeight.Bold)
private fun TextStyle.body() = copy(fontFamily = Inter)

private val BrotTypography = Typography(
    displayLarge = base.displayLarge.display(),
    displayMedium = base.displayMedium.display(),
    displaySmall = base.displaySmall.display(),
    headlineLarge = base.headlineLarge.display(),
    headlineMedium = base.headlineMedium.display(),
    headlineSmall = base.headlineSmall.display(),
    titleLarge = base.titleLarge.display(),
    titleMedium = base.titleMedium.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.body(),
    bodyMedium = base.bodyMedium.body(),
    bodySmall = base.bodySmall.body(),
    labelLarge = base.labelLarge.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.body(),
    labelSmall = base.labelSmall.body().copy(fontSize = 11.sp),
)

private val BrotScheme = lightColorScheme(
    primary = BrotColors.Crust,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF6E3D5),
    onPrimaryContainer = BrotColors.CrustDark,
    secondary = BrotColors.Dark,
    onSecondary = BrotColors.Ground,
    background = BrotColors.Ground,
    onBackground = BrotColors.Dark,
    surface = BrotColors.Ground,
    onSurface = BrotColors.Dark,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF5EFE6),
    surfaceVariant = Color(0xFFF2EBE1),
    onSurfaceVariant = BrotColors.Muted,
    outline = Color(0xFFCFC3B3),
    outlineVariant = BrotColors.Line,
    error = BrotColors.Danger,
)

@Composable
fun BrotTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BrotScheme, typography = BrotTypography, content = content)
}
