package com.xiomiao.box.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.xiomiao.box.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class Enc(val data: ByteArray, val preview: Bitmap, val w: Int, val h: Int, val fmt: OutFmt)

class EncState(val result: Enc?, val busy: Boolean)

@Composable
fun rememberEncoded(img: LoadedImage, fmt: OutFmt, quality: Int, scale: Float, bg: Int): EncState {
    var result by remember { mutableStateOf<Enc?>(null) }
    var busy by remember { mutableStateOf(true) }
    LaunchedEffect(img, fmt, quality, scale, bg) {
        busy = true
        delay(180)
        val r = withContext(Dispatchers.Default) {
            runCatching {
                val b = ImageIo.scaleBy(img.full, scale)
                val data = ImageIo.encode(b, fmt, quality, bg)
                Enc(data, previewOf(data, b.width, b.height), b.width, b.height, fmt)
            }.getOrNull()
        }
        if (r != null) result = r
        busy = false
    }
    return EncState(result, busy)
}

private fun previewOf(data: ByteArray, w: Int, h: Int): Bitmap {
    var sample = 1
    while (maxOf(w, h) / (sample * 2) >= 1280) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(data, 0, data.size, opts)
}

@Composable
fun ComparePreview(before: Bitmap, after: Bitmap?, modifier: Modifier = Modifier) {
    var frac by remember { mutableFloatStateOf(0.5f) }
    BoxWithConstraints(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Black.copy(alpha = 0.28f))
            .pointerInput(Unit) {
                detectTapGestures { o -> frac = (o.x / size.width).coerceIn(0f, 1f) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> frac = (o.x / size.width).coerceIn(0f, 1f) },
                ) { change, _ ->
                    change.consume()
                    frac = (change.position.x / size.width).coerceIn(0f, 1f)
                }
            },
    ) {
        Image((after ?: before).asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    clipRect(left = 0f, top = 0f, right = size.width * frac, bottom = size.height) {
                        this@drawWithContent.drawContent()
                    }
                },
        ) {
            Image(before.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        val xDp = maxWidth * frac
        Box(Modifier.offset(x = xDp - 1.5.dp).width(3.dp).fillMaxHeight().background(Color.White))
        Box(
            Modifier
                .offset(x = xDp - 18.dp)
                .align(Alignment.CenterStart)
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.92f)),
            contentAlignment = Alignment.Center,
        ) { Text("⇆", color = Color.Black) }
        Tag(stringResource(R.string.img_before), Modifier.align(Alignment.BottomStart))
        Tag(stringResource(R.string.img_after), Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun Tag(text: String, modifier: Modifier) {
    Text(
        text,
        modifier
            .padding(10.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.5f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelMedium,
        color = Color.White,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SaveBar(enabled: Boolean, onSave: () -> Unit, onShare: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(RoundedCornerShape(27.dp))
            .background(Color.White.copy(alpha = 0.24f))
            .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(27.dp))
            .combinedClickable(
                enabled = enabled,
                onClick = onSave,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onShare()
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Icon(ImageIcons.Download, null, tint = Color.White, modifier = Modifier.size(22.dp))
        Text(stringResource(R.string.img_save), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleMedium)
    }
}

suspend fun saveEnc(ctx: Context, img: LoadedImage, e: Enc, keepExif: Boolean, share: Boolean) {
    val bytes = withContext(Dispatchers.IO) {
        if (keepExif) ImageIo.withExif(ctx, img.uri, e.data, e.fmt, e.w, e.h) else e.data
    }
    if (share) {
        ImageIo.share(ctx, bytes, img.name, e.fmt)
    } else {
        val path = withContext(Dispatchers.IO) { ImageIo.saveToGallery(ctx, bytes, img.name, e.fmt) }
        Toast.makeText(
            ctx,
            if (path != null) ctx.getString(R.string.img_saved, path) else ctx.getString(R.string.img_save_failed),
            Toast.LENGTH_LONG,
        ).show()
    }
}
