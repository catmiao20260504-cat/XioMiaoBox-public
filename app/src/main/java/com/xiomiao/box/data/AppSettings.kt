package com.xiomiao.box.data

import androidx.annotation.StringRes
import com.xiomiao.box.R
import com.xiomiao.box.glass.GlassParams
import com.xiomiao.box.glass.GlassQuality

enum class BackgroundStyle(@StringRes val labelRes: Int) {
    Aurora(R.string.bg_aurora),
    Sunset(R.string.bg_sunset),
    Ocean(R.string.bg_ocean),

    Custom(R.string.bg_custom),
}

data class AppSettings(
    val quality: GlassQuality = GlassQuality.Full,
    val background: BackgroundStyle = BackgroundStyle.Aurora,
    val animated: Boolean = true,
    val params: GlassParams = GlassParams(),

    val dialogBackBlurDp: Float = 6f,
    val dialogDim: Float = 0.35f,
    val dialogGlassBlurDp: Float = 32f,

    val glassTheme: GlassTheme = GlassTheme.Frosted,

    val sidebarEffect: Boolean = true,

    val soundEnabled: Boolean = true,

    val soundVolume: Float = 0.6f,

    val wallpaperVersion: Long = 0L,

    val wallpaperDim: Float = 0.25f,

    val gpsPrecision: Int = 2,
)
