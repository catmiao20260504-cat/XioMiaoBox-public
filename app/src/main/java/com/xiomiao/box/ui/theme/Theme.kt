package com.xiomiao.box.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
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
import com.xiomiao.box.R

private val GlassDarkColors = darkColorScheme(
    primary = Color(0xFF9CC8FF),
    onPrimary = Color(0xFF00213F),
    secondary = Color(0xFFB9C7E6),
    background = Color(0xFF0B1020),
    onBackground = Color(0xFFF2F5FF),
    surface = Color(0xFF121A30),
    onSurface = Color(0xFFF2F5FF),
    onSurfaceVariant = Color(0xB3F2F5FF),
)

@OptIn(ExperimentalTextApi::class)
val InterFamily = FontFamily(
    listOf(400 to FontWeight.Normal, 500 to FontWeight.Medium, 600 to FontWeight.SemiBold, 700 to FontWeight.Bold)
        .map { (w, fw) ->
            Font(R.font.inter, fw, variationSettings = FontVariation.Settings(FontVariation.weight(w)))
        },
)

private fun Typography.withFont(f: FontFamily): Typography = copy(
    displayLarge = displayLarge.withF(f), displayMedium = displayMedium.withF(f), displaySmall = displaySmall.withF(f),
    headlineLarge = headlineLarge.withF(f), headlineMedium = headlineMedium.withF(f), headlineSmall = headlineSmall.withF(f),
    titleLarge = titleLarge.withF(f), titleMedium = titleMedium.withF(f), titleSmall = titleSmall.withF(f),
    bodyLarge = bodyLarge.withF(f), bodyMedium = bodyMedium.withF(f), bodySmall = bodySmall.withF(f),
    labelLarge = labelLarge.withF(f), labelMedium = labelMedium.withF(f), labelSmall = labelSmall.withF(f),
)

private fun TextStyle.withF(f: FontFamily) = copy(fontFamily = f)

@Composable
fun XioMiaoTheme(content: @Composable () -> Unit) {
    val typo = Typography().withFont(InterFamily)
    MaterialTheme(colorScheme = GlassDarkColors, typography = typo) {

        ProvideTextStyle(typo.bodyMedium, content)
    }
}
