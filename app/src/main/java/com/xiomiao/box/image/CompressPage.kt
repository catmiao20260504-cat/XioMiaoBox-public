package com.xiomiao.box.image

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xiomiao.box.R
import com.xiomiao.box.ui.components.GlassCard
import com.xiomiao.box.ui.components.GlassSliderRow
import com.xiomiao.box.ui.components.GlassSwitchRow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun CompressPage(img: LoadedImage) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var quality by remember { mutableFloatStateOf(80f) }
    var scale by remember { mutableFloatStateOf(1f) }
    var keepExif by remember { mutableStateOf(true) }

    val fmt = when (img.srcFmt) {
        OutFmt.Png -> OutFmt.Png
        OutFmt.Webp -> OutFmt.Webp
        else -> OutFmt.Jpeg
    }
    val st = rememberEncoded(img, fmt, quality.roundToInt(), scale, 0xFFFFFFFF.toInt())
    val e = st.result

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ComparePreview(img.preview, e?.preview, Modifier.weight(1f).fillMaxWidth())

        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            if (e != null) {
                val orig = img.bytes
                Text(
                    if (orig > 0) stringResource(R.string.img_sizes, ImageIo.humanSize(orig), ImageIo.humanSize(e.data.size.toLong()))
                    else ImageIo.humanSize(e.data.size.toLong()),
                    style = MaterialTheme.typography.titleLarge,
                )
                val sub = buildString {
                    if (orig > 0) {
                        val pct = ((1.0 - e.data.size.toDouble() / orig) * 100).roundToInt()
                        append(if (pct >= 0) ctx.getString(R.string.img_delta_down, pct) else ctx.getString(R.string.img_delta_up, -pct))
                        append(" · ")
                    }
                    append(ctx.getString(R.string.img_dims, e.w, e.h))
                    append(" · "); append(e.fmt.label)
                }
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(stringResource(R.string.img_working), style = MaterialTheme.typography.titleLarge)
            }
        }

        GlassCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                if (fmt.lossy) {
                    GlassSliderRow(
                        label = stringResource(R.string.img_quality),
                        value = quality,
                        range = 1f..100f,
                        valueText = "${quality.roundToInt()}",
                    ) { v -> quality = v }
                } else {
                    Text(
                        stringResource(R.string.img_png_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                GlassSliderRow(
                    label = stringResource(R.string.img_scale),
                    value = scale,
                    range = 0.1f..1f,
                    valueText = "${(scale * 100).roundToInt()}%",
                ) { v -> scale = v }
                if (fmt != OutFmt.Bmp) {
                    GlassSwitchRow(
                        label = stringResource(R.string.img_keep_exif),
                        hint = stringResource(R.string.img_keep_exif_sub),
                        checked = keepExif,
                        onChange = { keepExif = it },
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
            }
        }

        SaveBar(
            enabled = e != null,
            onSave = { if (e != null) scope.launch { saveEnc(ctx, img, e, keepExif, false) } },
            onShare = { if (e != null) scope.launch { saveEnc(ctx, img, e, keepExif, true) } },
        )
    }
}
