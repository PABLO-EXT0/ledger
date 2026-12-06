@file:OptIn(ExperimentalTextApi::class)

package com.daygroups.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daygroups.app.R

/** Every color in the app lives here. Screens use MaterialTheme.colorScheme or these tokens, never literals. */
object DgColors {
    val Background = Color(0xFF12110F)
    val Sheet = Color(0xFF1B1917)      // sheets, dialogs, menus
    val Raised = Color(0xFF24221E)
    val Text = Color(0xFFEFE9DE)
    val Secondary = Color(0xFFAAA398)
    val Muted = Color(0xFF8A847A)
    val Hairline = Text.copy(alpha = 0.12f)
    val Gold = Color(0xFFC9A465)       // the figure, selection, switches, primary action
    val OnGold = Color(0xFF1C1506)
    val GoldDim = Color(0xFF3A2F17)    // selected chips and segments
    val OnGoldDim = Color(0xFFEFD9A6)
    val Track = Color(0xFF34302A)
    val Warn = Color(0xFFE8894A)       // running low
    val Error = Color(0xFFE5736F)
    val ErrorDim = Color(0xFF2E1B19)
    val Sage = Color(0xFF7BB286)
    val SageDim = Color(0xFF1E2D22)
}

private val Scheme = darkColorScheme(
    primary = DgColors.Gold,
    onPrimary = DgColors.OnGold,
    primaryContainer = DgColors.GoldDim,
    onPrimaryContainer = DgColors.OnGoldDim,
    inversePrimary = Color(0xFF6B531F),
    secondary = DgColors.Gold,
    onSecondary = DgColors.OnGold,
    secondaryContainer = DgColors.GoldDim,
    onSecondaryContainer = DgColors.OnGoldDim,
    tertiary = DgColors.Gold,
    onTertiary = DgColors.OnGold,
    tertiaryContainer = DgColors.GoldDim,
    onTertiaryContainer = DgColors.OnGoldDim,
    background = DgColors.Background,
    onBackground = DgColors.Text,
    surface = DgColors.Background,
    onSurface = DgColors.Text,
    surfaceVariant = DgColors.Raised,
    onSurfaceVariant = DgColors.Secondary,
    surfaceTint = DgColors.Gold,
    inverseSurface = DgColors.Text,
    inverseOnSurface = DgColors.Background,
    surfaceContainerLowest = DgColors.Background,
    surfaceContainerLow = DgColors.Sheet,
    surfaceContainer = DgColors.Sheet,
    surfaceContainerHigh = DgColors.Sheet,
    surfaceContainerHighest = DgColors.Raised,
    outline = DgColors.Muted,
    outlineVariant = DgColors.Hairline,
    error = DgColors.Error,
    onError = DgColors.OnGold,
    errorContainer = DgColors.ErrorDim,
    onErrorContainer = DgColors.Error
)

private val DgShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

private fun variable(res: Int, vararg extra: FontVariation.Setting) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium).map { w ->
        Font(res, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight), *extra))
    }
)

val Inter: FontFamily = variable(R.font.inter)

/** Fraunces: screen titles, section headings, figures. */
val Serif: FontFamily = variable(
    R.font.fraunces,
    FontVariation.Setting("opsz", 72f), FontVariation.Setting("SOFT", 0f), FontVariation.Setting("WONK", 0f)
)

private val Base = Typography()

private fun TextStyle.inter(weight: FontWeight = FontWeight.Normal) =
    copy(fontFamily = Inter, fontWeight = weight, fontFeatureSettings = "tnum")

private fun serif(size: Int, line: Int) = TextStyle(
    fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = size.sp, lineHeight = line.sp,
    fontFeatureSettings = "tnum"
)

private val DgType = Typography(
    displayLarge = serif(88, 92),
    displayMedium = serif(56, 60),
    displaySmall = serif(34, 40),
    headlineLarge = serif(32, 38),
    headlineMedium = serif(28, 34),
    headlineSmall = serif(24, 30),
    titleLarge = serif(22, 28),
    titleMedium = Base.titleMedium.inter(FontWeight.Medium),
    titleSmall = Base.titleSmall.inter(FontWeight.Medium),
    bodyLarge = Base.bodyLarge.inter(),
    bodyMedium = Base.bodyMedium.inter(),
    bodySmall = Base.bodySmall.inter(),
    labelLarge = Base.labelLarge.inter(FontWeight.Medium),
    labelMedium = Base.labelMedium.inter(FontWeight.Medium),
    labelSmall = Base.labelSmall.inter(FontWeight.Medium)
)

@Composable
fun DayGroupsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, shapes = DgShapes, typography = DgType, content = content)
}
