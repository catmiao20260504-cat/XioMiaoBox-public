package com.xiomiao.box.data

import androidx.compose.ui.graphics.Color
import com.xiomiao.box.glass.GlassParams

enum class GlassTheme { Soft, Frosted, Custom }

data class GlassSpec(
    val params: GlassParams,
    val dialogBackBlurDp: Float,
    val dialogDim: Float,
    val dialogGlassBlurDp: Float,
    val dialogTint: Color,
    val dialogTintAlpha: Float,
)

private val DialogDark = Color(0xFF0E1220)

fun resolveGlass(s: AppSettings, theme: GlassTheme = s.glassTheme): GlassSpec = when (theme) {
    GlassTheme.Soft -> GlassSpec(
        params = GlassParams(
            blurDp = 5f,
            refraction = 0.80f,
            edgeDp = 22f,
            dispersion = 0.14f,
            saturation = 1.25f,
            tintColor = Color.White,
            tintAlpha = 0.09f,
            sheen = 0.20f,
            borderAlpha = 0.65f,
            rimLight = 0.55f,
            extraBlurDp = 0f,
        ),
        dialogBackBlurDp = 4f,
        dialogDim = 0.30f,
        dialogGlassBlurDp = 12f,
        dialogTint = DialogDark,
        dialogTintAlpha = 0.30f,
    )
    GlassTheme.Frosted -> GlassSpec(
        params = GlassParams(
            blurDp = 30f,
            refraction = 0.14f,
            edgeDp = 14f,
            dispersion = 0.04f,
            saturation = 1.12f,
            tintColor = Color.White,
            tintAlpha = 0.30f,
            sheen = 0.22f,
            borderAlpha = 0.50f,
            rimLight = 0.30f,
            extraBlurDp = 0f,
        ),
        dialogBackBlurDp = 10f,
        dialogDim = 0.38f,
        dialogGlassBlurDp = 36f,
        dialogTint = DialogDark,
        dialogTintAlpha = 0.42f,
    )
    GlassTheme.Custom -> GlassSpec(
        params = s.params,
        dialogBackBlurDp = s.dialogBackBlurDp,
        dialogDim = s.dialogDim,
        dialogGlassBlurDp = s.dialogGlassBlurDp,
        dialogTint = DialogDark,
        dialogTintAlpha = 0.42f,
    )
}
