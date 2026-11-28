package com.xiomiao.box.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xiomiao.box.R
import com.xiomiao.box.gps.GpsIcons
import com.xiomiao.box.ui.components.GlassButton
import com.xiomiao.box.ui.components.GlassCard
import com.xiomiao.box.ui.components.GlassChoiceRow
import com.xiomiao.box.ui.components.GlassSliderRow
import com.xiomiao.box.ui.components.GlassSwitchRow
import com.xiomiao.box.ui.components.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

private const val MAX_FRAMES = 30

private class GifFrame(val id: Long, val bmp: Bitmap, val thumb: Bitmap)

private var nextId = 1L

private suspend fun loadFrame(ctx: android.content.Context, uri: Uri): GifFrame? = withContext(Dispatchers.IO) {
    runCatching {
        val b = ImageIo.decode(ctx, uri, 720)
        val k = 160f / maxOf(b.width, b.height)
        val t = Bitmap.createScaledBitmap(b, (b.width * k).roundToInt().coerceAtLeast(1), (b.height * k).roundToInt().coerceAtLeast(1), true)
        GifFrame(nextId++, b, t)
    }.getOrNull()
}

private fun fitFrame(src: Bitmap, w: Int, h: Int, crop: Boolean): Bitmap {
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    c.drawColor(AColor.BLACK)
    val k = if (crop) maxOf(w.toFloat() / src.width, h.toFloat() / src.height) else minOf(w.toFloat() / src.width, h.toFloat() / src.height)
    val m = Matrix()
    m.postScale(k, k)
    m.postTranslate((w - src.width * k) / 2f, (h - src.height * k) / 2f)
    c.drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}

@Composable
fun GifPage(first: LoadedImage) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val frames = remember { mutableStateListOf<GifFrame>() }
    var loading by remember { mutableStateOf(true) }
    var interval by remember { mutableFloatStateOf(0.5f) }
    var longSide by remember { mutableIntStateOf(480) }
    var crop by remember { mutableStateOf(true) }
    var loop by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf<ByteArray?>(null) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var resultInfo by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (frames.isEmpty()) loadFrame(ctx, first.uri)?.let { frames.add(it) }
        loading = false
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            loading = true
            val room = MAX_FRAMES - frames.size
            if (uris.size > room) Toast.makeText(ctx, ctx.getString(R.string.gif_max), Toast.LENGTH_SHORT).show()
            for (u in uris.take(room)) loadFrame(ctx, u)?.let { frames.add(it) }
            loading = false
        }
    }

    val base = frames.firstOrNull()
    val ratio = if (base != null) base.bmp.width.toFloat() / base.bmp.height else 1f
    val outW = if (ratio >= 1f) longSide else (longSide * ratio).roundToInt().coerceAtLeast(2)
    val outH = if (ratio >= 1f) (longSide / ratio).roundToInt().coerceAtLeast(2) else longSide
    val ids = frames.map { it.id }

    LaunchedEffect(ids, interval, longSide, crop, loop) { result = null; progress = null }

    var preview by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    LaunchedEffect(ids, longSide, crop) {
        val s = minOf(longSide, 360)
        val pw = if (ratio >= 1f) s else (s * ratio).roundToInt().coerceAtLeast(2)
        val ph = if (ratio >= 1f) (s / ratio).roundToInt().coerceAtLeast(2) else s
        val src = frames.toList()
        preview = withContext(Dispatchers.Default) { src.map { fitFrame(it.bmp, pw, ph, crop) } }
    }
    var cur by remember { mutableIntStateOf(0) }
    LaunchedEffect(preview, interval) {
        while (preview.isNotEmpty()) {
            delay((interval * 1000).toLong().coerceAtLeast(30))
            cur = (cur + 1) % preview.size
        }
    }
    val shown = if (preview.isEmpty()) 0 else cur % preview.size

    fun generate() {
        val src = frames.toList()
        if (src.isEmpty() || progress != null) return
        progress = 0
        scope.launch {
            val data = withContext(Dispatchers.Default) {
                runCatching {
                    val bos = ByteArrayOutputStream()
                    val gw = GifWriter(bos, outW, outH, loop)
                    val cs = (interval * 100).roundToInt()
                    src.forEachIndexed { i, f ->
                        val b = fitFrame(f.bmp, outW, outH, crop)
                        val px = IntArray(outW * outH)
                        b.getPixels(px, 0, outW, 0, 0, outW, outH)
                        b.recycle()
                        gw.addFrame(px, cs)
                        progress = i + 1
                    }
                    gw.finish()
                    bos.toByteArray()
                }.getOrNull()
            }
            if (data == null) {
                Toast.makeText(ctx, ctx.getString(R.string.img_save_failed), Toast.LENGTH_LONG).show()
                progress = null
            } else {
                result = data
                resultInfo = "GIF · ${ImageIo.humanSize(data.size.toLong())} · ${outW}×${outH}"
                progress = null
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(24.dp)).background(Color.Black.copy(alpha = 0.28f)),
                contentAlignment = Alignment.Center,
            ) {
                if (preview.isNotEmpty()) {
                    Image(preview[shown].asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                } else {
                    Text(stringResource(R.string.img_working), style = MaterialTheme.typography.bodyMedium)
                }
            }

            FrameTrack(
                frames = frames,
                current = shown,
                loading = loading,
                canAdd = frames.size < MAX_FRAMES,
                onAdd = { picker.launch(arrayOf("image/*")) },
                onSwap = { a, b -> val t = frames[a]; frames[a] = frames[b]; frames[b] = t },
                onRemove = { if (frames.size > 1) frames.removeAt(it) },
            )
            Text(
                "${frames.size} / $MAX_FRAMES",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            GlassCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassSliderRow(
                        label = stringResource(R.string.gif_interval),
                        value = interval,
                        range = 0.05f..2f,
                        valueText = String.format(java.util.Locale.US, "%.2f s", interval),
                    ) { v -> interval = (v * 20).roundToInt() / 20f }
                    Text(stringResource(R.string.gif_size), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
                    GlassChoiceRow(
                        options = listOf(240 to "240", 360 to "360", 480 to "480", 720 to "720"),
                        selected = longSide, onSelect = { longSide = it },
                    )
                    Text(stringResource(R.string.gif_fit), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
                    GlassChoiceRow(
                        options = listOf(true to stringResource(R.string.gif_fit_crop), false to stringResource(R.string.gif_fit_full)),
                        selected = crop, onSelect = { crop = it },
                    )
                    GlassSwitchRow(
                        label = stringResource(R.string.gif_loop),
                        checked = loop, onChange = { loop = it },
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
            }

            val p = progress
            GlassButton(
                text = when {
                    p != null -> stringResource(R.string.gif_encoding, p, frames.size)
                    result != null -> stringResource(R.string.gif_regen)
                    else -> stringResource(R.string.gif_make)
                },
                onClick = { generate() },
                modifier = Modifier.fillMaxWidth(),
            )
            if (result != null) {
                Text(resultInfo, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp))
            }
        }

        SaveBar(
            enabled = result != null,
            onSave = {
                val d = result ?: return@SaveBar
                scope.launch {
                    val path = withContext(Dispatchers.IO) { ImageIo.saveRaw(ctx, d, "xio-miao-gif", "gif", "image/gif") }
                    Toast.makeText(
                        ctx,
                        if (path != null) ctx.getString(R.string.img_saved, path) else ctx.getString(R.string.img_save_failed),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
            onShare = { result?.let { ImageIo.shareRaw(ctx, it, "xio-miao-gif", "gif", "image/gif") } },
        )
    }
}

@Composable
private fun FrameTrack(
    frames: List<GifFrame>, current: Int, loading: Boolean, canAdd: Boolean,
    onAdd: () -> Unit, onSwap: (Int, Int) -> Unit, onRemove: (Int) -> Unit,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val itemDp = 72.dp
    val step = with(density) { (itemDp + 8.dp).toPx() }
    val itemPx = with(density) { itemDp.toPx() }
    val edge = with(density) { 36.dp.toPx() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var viewportW by remember { mutableIntStateOf(0) }
    var dragId by remember { mutableStateOf<Long?>(null) }
    var dragOff by remember { mutableFloatStateOf(0f) }
    val latest by rememberUpdatedState(frames)

    Row0(Modifier.fillMaxWidth().onSizeChanged { viewportW = it.width }.horizontalScroll(scroll)) {
        frames.forEachIndexed { i, f ->
            key(f.id) {
                val dragging = dragId == f.id
                Box(
                    Modifier
                        .size(itemDp)
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationX = if (dragging) dragOff else 0f }
                        .scale(if (dragging) 1.08f else 1f)
                        .clip(RoundedCornerShape(16.dp))
                        .border(
                            BorderStroke(if (i == current) 2.dp else 1.dp, Color.White.copy(alpha = if (i == current) 0.95f else 0.35f)),
                            RoundedCornerShape(16.dp),
                        )
                        .pointerInput(f.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { dragId = f.id; dragOff = 0f },
                                onDrag = { change, amt ->
                                    change.consume()
                                    dragOff += amt.x
                                    var idx = latest.indexOfFirst { it.id == f.id }
                                    if (idx < 0) return@detectDragGesturesAfterLongPress
                                    while (dragOff > step / 2 && idx < latest.size - 1) { onSwap(idx, idx + 1); idx++; dragOff -= step }
                                    while (dragOff < -step / 2 && idx > 0) { onSwap(idx, idx - 1); idx--; dragOff += step }
                                    val pos = idx * step + dragOff - scroll.value
                                    val d = when {
                                        pos < edge -> -16f
                                        pos + itemPx > viewportW - edge -> 16f
                                        else -> 0f
                                    }
                                    if (d != 0f) scope.launch { val before = scroll.value; scroll.scrollBy(d); dragOff += scroll.value - before }
                                },
                                onDragEnd = { dragId = null; dragOff = 0f },
                                onDragCancel = { dragId = null; dragOff = 0f },
                            )
                        },
                ) {
                    Image(f.thumb.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Text(
                        "${i + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.align(Alignment.BottomStart).padding(5.dp)
                            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(8.dp)).padding(horizontal = 5.dp),
                    )
                    if (frames.size > 1) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f)).clickable { onRemove(i) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(GpsIcons.Close, null, tint = Color.White, modifier = Modifier.size(12.dp)) }
                    }
                }
            }
        }
        if (canAdd) {
            GlassCard(Modifier.size(itemDp), cornerRadius = 16.dp, onClick = { if (!loading) onAdd() }) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(GpsIcons.Plus, null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
            }
        }
    }
}

@Composable
private fun Row0(modifier: Modifier, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}
