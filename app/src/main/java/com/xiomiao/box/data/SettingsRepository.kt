package com.xiomiao.box.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.xiomiao.box.glass.GlassParams
import com.xiomiao.box.glass.GlassQuality
import kotlinx.coroutines.flow.first

private val Context.settingsStore by preferencesDataStore(name = "glassbox_settings")

class SettingsRepository(private val context: Context) {

    suspend fun load(): AppSettings = context.settingsStore.data.first().toSettings()

    suspend fun save(settings: AppSettings) {
        context.settingsStore.edit { it.write(settings) }
    }

    private object K {
        val quality = stringPreferencesKey("quality")
        val background = stringPreferencesKey("background")
        val animated = booleanPreferencesKey("animated")
        val blur = floatPreferencesKey("p_blur")
        val refraction = floatPreferencesKey("p_refraction")
        val edge = floatPreferencesKey("p_edge")
        val dispersion = floatPreferencesKey("p_dispersion")
        val saturation = floatPreferencesKey("p_saturation")
        val tintAlpha = floatPreferencesKey("p_tint_alpha")
        val sheen = floatPreferencesKey("p_sheen")
        val border = floatPreferencesKey("p_border")
        val rim = floatPreferencesKey("p_rim")
        val extraBlur = floatPreferencesKey("p_extra_blur")
        val sidebarEffect = booleanPreferencesKey("sidebar_effect")
        val glassTheme = stringPreferencesKey("glass_theme")
        val dlgBack = floatPreferencesKey("dialog_back_blur")
        val dlgDim = floatPreferencesKey("dialog_dim")
        val dlgGlass = floatPreferencesKey("dialog_glass_blur")
        val soundEnabled = booleanPreferencesKey("sound_enabled")
        val soundVolume = floatPreferencesKey("sound_volume")
        val wallpaperVersion = longPreferencesKey("wallpaper_version")
        val wallpaperDim = floatPreferencesKey("wallpaper_dim")
        val gpsPrecision = intPreferencesKey("gps_precision")
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = GlassParams()
        val s = AppSettings()
        return AppSettings(
            quality = enumOrDefault(this[K.quality], GlassQuality.Full),
            background = enumOrDefault(this[K.background], BackgroundStyle.Aurora),
            animated = this[K.animated] ?: s.animated,
            params = d.copy(
                blurDp = this[K.blur] ?: d.blurDp,
                refraction = this[K.refraction] ?: d.refraction,
                edgeDp = this[K.edge] ?: d.edgeDp,
                dispersion = this[K.dispersion] ?: d.dispersion,
                saturation = this[K.saturation] ?: d.saturation,
                tintAlpha = this[K.tintAlpha] ?: d.tintAlpha,
                sheen = this[K.sheen] ?: d.sheen,
                borderAlpha = this[K.border] ?: d.borderAlpha,
                rimLight = this[K.rim] ?: d.rimLight,
                extraBlurDp = this[K.extraBlur] ?: d.extraBlurDp,
            ),
            sidebarEffect = this[K.sidebarEffect] ?: s.sidebarEffect,
            glassTheme = enumOrDefault(this[K.glassTheme], GlassTheme.Frosted),
            dialogBackBlurDp = this[K.dlgBack] ?: s.dialogBackBlurDp,
            dialogDim = this[K.dlgDim] ?: s.dialogDim,
            dialogGlassBlurDp = this[K.dlgGlass] ?: s.dialogGlassBlurDp,
            soundEnabled = this[K.soundEnabled] ?: s.soundEnabled,
            soundVolume = this[K.soundVolume] ?: s.soundVolume,
            wallpaperVersion = this[K.wallpaperVersion] ?: s.wallpaperVersion,
            wallpaperDim = this[K.wallpaperDim] ?: s.wallpaperDim,
            gpsPrecision = this[K.gpsPrecision] ?: s.gpsPrecision,
        )
    }

    private fun MutablePreferences.write(s: AppSettings) {
        this[K.quality] = s.quality.name
        this[K.background] = s.background.name
        this[K.animated] = s.animated
        this[K.blur] = s.params.blurDp
        this[K.refraction] = s.params.refraction
        this[K.edge] = s.params.edgeDp
        this[K.dispersion] = s.params.dispersion
        this[K.saturation] = s.params.saturation
        this[K.tintAlpha] = s.params.tintAlpha
        this[K.sheen] = s.params.sheen
        this[K.border] = s.params.borderAlpha
        this[K.rim] = s.params.rimLight
        this[K.extraBlur] = s.params.extraBlurDp
        this[K.sidebarEffect] = s.sidebarEffect
        this[K.glassTheme] = s.glassTheme.name
        this[K.dlgBack] = s.dialogBackBlurDp
        this[K.dlgDim] = s.dialogDim
        this[K.dlgGlass] = s.dialogGlassBlurDp
        this[K.soundEnabled] = s.soundEnabled
        this[K.soundVolume] = s.soundVolume
        this[K.wallpaperVersion] = s.wallpaperVersion
        this[K.wallpaperDim] = s.wallpaperDim
        this[K.gpsPrecision] = s.gpsPrecision
    }

    private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
}
