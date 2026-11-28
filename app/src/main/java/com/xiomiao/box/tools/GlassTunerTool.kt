package com.xiomiao.box.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xiomiao.box.R
import com.xiomiao.box.data.AppSettings
import com.xiomiao.box.data.GlassTheme
import com.xiomiao.box.data.resolveGlass
import com.xiomiao.box.glass.GlassParams
import com.xiomiao.box.ui.LocalAppSettings
import com.xiomiao.box.ui.LocalUpdateSettings
import com.xiomiao.box.ui.components.GlassCard
import com.xiomiao.box.ui.components.GlassSliderRow
import com.xiomiao.box.ui.components.SectionTitle
import kotlin.math.roundToInt

@Composable
fun GlassTunerTool() {
    val settings = LocalAppSettings.current
    val update = LocalUpdateSettings.current

    val spec = resolveGlass(settings)
    val p = spec.params

    fun set(f: (GlassParams) -> GlassParams) = update { s: AppSettings ->
        val cur = resolveGlass(s)
        s.copy(
            params = f(cur.params),
            dialogBackBlurDp = cur.dialogBackBlurDp,
            dialogDim = cur.dialogDim,
            dialogGlassBlurDp = cur.dialogGlassBlurDp,
            glassTheme = GlassTheme.Custom,
        )
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassCard(Modifier.fillMaxWidth(), cornerRadius = 32.dp) {
            Column(Modifier.padding(24.dp)) {
                Text(stringResource(R.string.tuner_preview), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.tuner_preview_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }

        SectionTitle(stringResource(R.string.section_background))
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                GlassSliderRow(stringResource(R.string.tuner_blur), p.blurDp, 0f..60f, "${p.blurDp.roundToInt()} dp") { v ->
                    set { it.copy(blurDp = v) }
                }
                GlassSliderRow(stringResource(R.string.tuner_extra_blur), p.extraBlurDp, 0f..60f, "${p.extraBlurDp.roundToInt()} dp") { v ->
                    set { it.copy(extraBlurDp = v) }
                }
                GlassSliderRow(stringResource(R.string.tuner_saturation), p.saturation, 0.5f..2f, "%.2f".format(p.saturation)) { v ->
                    set { it.copy(saturation = v) }
                }
            }
        }

        SectionTitle(stringResource(R.string.tuner_section_refraction))
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                GlassSliderRow(stringResource(R.string.tuner_refraction), p.refraction, 0f..1f, "%.2f".format(p.refraction)) { v ->
                    set { it.copy(refraction = v) }
                }
                GlassSliderRow(stringResource(R.string.tuner_edge), p.edgeDp, 6f..48f, "${p.edgeDp.roundToInt()} dp") { v ->
                    set { it.copy(edgeDp = v) }
                }
                GlassSliderRow(stringResource(R.string.tuner_dispersion), p.dispersion, 0f..0.5f, "%.2f".format(p.dispersion)) { v ->
                    set { it.copy(dispersion = v) }
                }
            }
        }

        SectionTitle(stringResource(R.string.tuner_section_surface))
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                GlassSliderRow(stringResource(R.string.tuner_tint), p.tintAlpha, 0f..0.5f, "%.2f".format(p.tintAlpha)) { v ->
                    set { it.copy(tintAlpha = v) }
                }
                GlassSliderRow(stringResource(R.string.tuner_sheen), p.sheen, 0f..0.5f, "%.2f".format(p.sheen)) { v ->
                    set { it.copy(sheen = v) }
                }
                GlassSliderRow(stringResource(R.string.tuner_border), p.borderAlpha, 0f..1f, "%.2f".format(p.borderAlpha)) { v ->
                    set { it.copy(borderAlpha = v) }
                }
                GlassSliderRow(stringResource(R.string.tuner_rim), p.rimLight, 0f..1f, "%.2f".format(p.rimLight)) { v ->
                    set { it.copy(rimLight = v) }
                }
            }
        }

        GlassCard(Modifier.fillMaxWidth(), onClick = { update { s -> s.copy(params = GlassParams(), glassTheme = GlassTheme.Custom) } }) {
            Text(
                stringResource(R.string.tuner_reset),
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
