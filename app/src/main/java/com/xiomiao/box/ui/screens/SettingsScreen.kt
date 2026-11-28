package com.xiomiao.box.ui.screens

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xiomiao.box.R
import com.xiomiao.box.audio.LocalUiSounds
import com.xiomiao.box.data.BackgroundStyle
import com.xiomiao.box.glass.GlassQuality
import com.xiomiao.box.i18n.AppLanguage
import com.xiomiao.box.tools.ToolRegistry
import com.xiomiao.box.ui.LocalAppSettings
import com.xiomiao.box.ui.LocalUpdateSettings
import com.xiomiao.box.ui.components.GlassButton
import com.xiomiao.box.ui.components.GlassCard
import com.xiomiao.box.ui.components.GlassChoiceRow
import com.xiomiao.box.ui.components.GlassNavRow
import com.xiomiao.box.ui.components.GlassOptionRow
import com.xiomiao.box.ui.components.GlassSliderRow
import com.xiomiao.box.ui.components.GlassSwitchRow
import com.xiomiao.box.ui.components.GlassThemeTile
import com.xiomiao.box.data.GlassTheme
import com.xiomiao.box.ui.components.SectionTitle
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    hasWallpaper: Boolean,
    onOpenPage: (String) -> Unit,
    onPickWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
) {
    val s = LocalAppSettings.current
    val update = LocalUpdateSettings.current
    val sounds = LocalUiSounds.current
    val context = LocalContext.current

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle(stringResource(R.string.section_tools_info))
            for (page in ToolRegistry.settingsPages) {
                GlassNavRow(
                    icon = page.icon,
                    title = stringResource(page.titleRes),
                    subtitle = stringResource(page.subtitleRes),
                    onClick = { onOpenPage(page.id) },
                )
            }

            SectionTitle(stringResource(R.string.section_quality))
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassChoiceRow(
                        options = listOf(
                            GlassQuality.Full to stringResource(R.string.quality_full),
                            GlassQuality.BlurOnly to stringResource(R.string.quality_blur),
                            GlassQuality.Flat to stringResource(R.string.quality_flat),
                        ),
                        selected = s.quality,
                        onSelect = { q -> update { it.copy(quality = q) } },
                    )
                    Text(
                        stringResource(
                            when (s.quality) {
                                GlassQuality.Full -> R.string.quality_full_desc
                                GlassQuality.BlurOnly -> R.string.quality_blur_desc
                                GlassQuality.Flat -> R.string.quality_flat_desc
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SectionTitle(stringResource(R.string.section_background))
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    GlassChoiceRow(
                        options = BackgroundStyle.entries.map { it to stringResource(it.labelRes) },
                        selected = s.background,
                        onSelect = { b -> update { it.copy(background = b) } },
                    )
                    if (s.background == BackgroundStyle.Custom) {
                        Text(
                            stringResource(if (hasWallpaper) R.string.wallpaper_in_use else R.string.wallpaper_none),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassButton(
                                text = stringResource(if (hasWallpaper) R.string.wallpaper_change else R.string.wallpaper_choose),
                                onClick = onPickWallpaper,
                                modifier = Modifier.weight(1f),
                            )
                            if (hasWallpaper) {
                                GlassButton(
                                    text = stringResource(R.string.wallpaper_remove),
                                    onClick = onClearWallpaper,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        if (hasWallpaper) {
                            GlassSliderRow(
                                label = stringResource(R.string.wallpaper_dim),
                                value = s.wallpaperDim,
                                range = 0f..0.7f,
                                valueText = "${(s.wallpaperDim * 100).roundToInt()}%",
                            ) { v -> update { it.copy(wallpaperDim = v) } }
                        }
                    } else {
                        GlassSwitchRow(
                            label = stringResource(R.string.bg_animated),
                            hint = stringResource(R.string.bg_animated_hint),
                            checked = s.animated,
                            onChange = { on -> update { it.copy(animated = on) } },
                        )
                    }
                }
            }

            SectionTitle(stringResource(R.string.section_glass))
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                GlassThemeTile(
                    theme = GlassTheme.Soft,
                    label = stringResource(R.string.glass_theme_soft),
                    selected = s.glassTheme == GlassTheme.Soft,
                    onClick = { update { it.copy(glassTheme = GlassTheme.Soft) } },
                    modifier = Modifier.weight(1f),
                )
                GlassThemeTile(
                    theme = GlassTheme.Frosted,
                    label = stringResource(R.string.glass_theme_frosted),
                    selected = s.glassTheme == GlassTheme.Frosted,
                    onClick = { update { it.copy(glassTheme = GlassTheme.Frosted) } },
                    modifier = Modifier.weight(1f),
                )
            }
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassOptionRow(
                        label = stringResource(R.string.glass_theme_custom),
                        selected = s.glassTheme == GlassTheme.Custom,
                        onClick = { update { it.copy(glassTheme = GlassTheme.Custom) } },
                    )
                    Text(
                        stringResource(R.string.glass_theme_custom_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (s.glassTheme == GlassTheme.Custom) {
                        GlassSliderRow(
                            label = stringResource(R.string.dialog_back_blur),
                            value = s.dialogBackBlurDp,
                            range = 0f..20f,
                            valueText = "${s.dialogBackBlurDp.roundToInt()} dp",
                        ) { v -> update { it.copy(dialogBackBlurDp = v) } }
                        GlassSliderRow(
                            label = stringResource(R.string.dialog_dim),
                            value = s.dialogDim,
                            range = 0f..0.7f,
                            valueText = "${(s.dialogDim * 100).roundToInt()}%",
                        ) { v -> update { it.copy(dialogDim = v) } }
                        GlassSliderRow(
                            label = stringResource(R.string.dialog_glass_blur),
                            value = s.dialogGlassBlurDp,
                            range = 0f..60f,
                            valueText = "${s.dialogGlassBlurDp.roundToInt()} dp",
                        ) { v -> update { it.copy(dialogGlassBlurDp = v) } }
                    }
                }
            }

            SectionTitle(stringResource(R.string.section_terminal))
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    GlassSwitchRow(
                        label = stringResource(R.string.sidebar_effect),
                        hint = stringResource(R.string.sidebar_effect_hint),
                        checked = s.sidebarEffect,
                        onChange = { on -> update { it.copy(sidebarEffect = on) } },
                    )
                }
            }

            SectionTitle(stringResource(R.string.section_map))
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.map_precision_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    GlassSliderRow(
                        label = stringResource(R.string.map_precision),
                        value = s.gpsPrecision.toFloat(),
                        range = 0f..4f,
                        valueText = stringResource(
                            when (s.gpsPrecision) {
                                0 -> R.string.map_prec_0
                                1 -> R.string.map_prec_1
                                2 -> R.string.map_prec_2
                                3 -> R.string.map_prec_3
                                else -> R.string.map_prec_4
                            },
                        ),
                    ) { v -> update { it.copy(gpsPrecision = v.roundToInt().coerceIn(0, 4)) } }
                }
            }

            SectionTitle(stringResource(R.string.section_sound))
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassSwitchRow(
                        label = stringResource(R.string.sound_toggle),
                        hint = stringResource(R.string.sound_toggle_hint),
                        checked = s.soundEnabled,
                        onChange = { on -> update { it.copy(soundEnabled = on) } },
                    )
                    if (s.soundEnabled) {
                        GlassSliderRow(
                            label = stringResource(R.string.sound_volume),
                            value = s.soundVolume,
                            range = 0f..1f,
                            valueText = "${(s.soundVolume * 100).roundToInt()}%",
                            onChangeFinished = { sounds.tap() },
                        ) { v -> update { it.copy(soundVolume = v) } }
                    }
                }
            }

            SectionTitle(stringResource(R.string.section_language))
            GlassCard(Modifier.fillMaxWidth()) {

                val current = AppLanguage.current(context)
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (lang in AppLanguage.entries) {
                        GlassOptionRow(
                            label = lang.nativeName ?: stringResource(R.string.lang_system),
                            selected = lang == current,
                            onClick = { AppLanguage.apply(context, lang) },
                        )
                    }
                }
            }

            SectionTitle(stringResource(R.string.section_about))
            GlassCard(Modifier.fillMaxWidth()) {
                val version = remember(context) {
                    runCatching {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName
                    }.getOrNull() ?: ""
                }
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.app_name) + " " + version,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        stringResource(R.string.about_body, Build.VERSION.RELEASE, Build.VERSION.SDK_INT),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
