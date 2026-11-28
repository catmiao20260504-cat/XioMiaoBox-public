package com.xiomiao.box.glass

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

enum class GlassQuality { Full, BlurOnly, Flat }

@Immutable
data class GlassParams(

    val blurDp: Float = 14f,

    val refraction: Float = 0.55f,

    val edgeDp: Float = 20f,

    val dispersion: Float = 0.22f,

    val saturation: Float = 1.3f,
    val tintColor: Color = Color.White,

    val tintAlpha: Float = 0.10f,

    val sheen: Float = 0.14f,

    val borderAlpha: Float = 0.55f,

    val rimLight: Float = 0.45f,

    val extraBlurDp: Float = 0f,
)

val LocalGlassParams = compositionLocalOf { GlassParams() }
val LocalGlassQuality = compositionLocalOf { GlassQuality.Full }
