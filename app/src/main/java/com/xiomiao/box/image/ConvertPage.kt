package com.xiomiao.box.image

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xiomiao.box.R
import com.xiomiao.box.ui.components.GlassCard
import com.xiomiao.box.ui.components.GlassChoiceRow
import com.xiomiao.box.ui.components.GlassSliderRow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun ConvertPage(img: LoadedImage) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var fmt by remember { mutableStateOf(if (img.srcFmt == OutFmt.Webp) OutFmt.Jpeg else OutFmt.Webp) }
    var quality by remember { mutableFloatStateOf(90f) }
    var bgIdx by remember { mutableStateOf(0) }
    val bg = when (bgIdx) {
        1 -> 0xFF000000.toInt()
        2 -> 0xFF808080.toInt()
        else -> 0xFFFFFFFF.toInt()
    }
    val st = rememberEncoded(img, fmt, quality.roundToInt(), 1f, bg)
    val e = st.result

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.Black.copy(alpha = 0.28f)),
        ) {
            Image((e?.preview ?: img.preview).asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }

        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            if (e != null) {
                val orig = img.bytes
                Text(
                    if (orig > 0) stringResource(R.string.img_sizes, ImageIo.humanSize(orig), ImageIo.humanSize(e.data.size.toLong()))
                    else ImageIo.humanSize(e.data.size.toLong()),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    "${img.srcLabel} → ${e.fmt.label} · " + stringResource(R.string.img_dims, e.w, e.h),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(stringResource(R.string.img_working), style = MaterialTheme.typography.titleLarge)
            }
        }

        GlassCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.img_format), style = MaterialTheme.typography.bodyLarge)
                GlassChoiceRow(
                    options = OutFmt.values().map { it to it.label },
                    selected = fmt,
                    onSelect = { fmt = it },
                )
                if (fmt.lossy) {
                    GlassSliderRow(
                        label = stringResource(R.string.img_quality),
                        value = quality,
                        range = 1f..100f,
                        valueText = "${quality.roundToInt()}",
                    ) { v -> quality = v }
                }
                if (img.hasAlpha && (fmt == OutFmt.Jpeg || fmt == OutFmt.Bmp)) {
                    Text(stringResource(R.string.img_bg), style = MaterialTheme.typography.bodyLarge)
                    GlassChoiceRow(
                        options = listOf(
                            0 to stringResource(R.string.img_bg_white),
                            1 to stringResource(R.string.img_bg_black),
                            2 to stringResource(R.string.img_bg_gray),
                        ),
                        selected = bgIdx,
                        onSelect = { bgIdx = it },
                    )
                }
            }
        }

        SaveBar(
            enabled = e != null,
            onSave = { if (e != null) scope.launch { saveEnc(ctx, img, e, true, false) } },
            onShare = { if (e != null) scope.launch { saveEnc(ctx, img, e, true, true) } },
        )
    }
}
