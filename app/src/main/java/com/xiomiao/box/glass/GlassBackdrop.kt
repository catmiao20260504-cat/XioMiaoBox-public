package com.xiomiao.box.glass

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.xiomiao.box.data.BackgroundStyle
import com.xiomiao.box.ui.background.drawBackgroundBlobs
import com.xiomiao.box.ui.background.paletteOf
import com.xiomiao.box.ui.background.backgroundPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

internal const val BACKDROP_SCALE = 6

class BackdropFrame(
    val base: ImageBitmap,

    val blurred: Map<Int, ImageBitmap>,
)

class GlassBackdropState {
    internal var sourceCoordinates: LayoutCoordinates? = null
    var sizePx by mutableStateOf(IntSize.Zero)
        internal set

    var frame by mutableStateOf<BackdropFrame?>(null)
        internal set

    var posState: androidx.compose.runtime.FloatState? = null
    var dimPerLayer: Float = 0f

    val dimAlpha: Float get() = ((posState?.floatValue ?: 0f) * dimPerLayer).coerceIn(0f, 1f)

    internal val requested: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    internal val wake = Channel<Unit>(Channel.CONFLATED)

    fun request(key: Int) {
        if (requested.add(key)) wake.trySend(Unit)
    }
}

@Composable
fun rememberGlassBackdropState(): GlassBackdropState = remember { GlassBackdropState() }

val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdropState?> { null }

fun Modifier.glassSource(state: GlassBackdropState): Modifier = this.onGloballyPositioned {
    state.sourceCoordinates = it
    if (state.sizePx != it.size) state.sizePx = it.size
}

@Composable
fun BackdropProducer(
    state: GlassBackdropState,
    style: BackgroundStyle,
    animated: Boolean,
    wallpaper: ImageBitmap?,
    wallpaperDim: Float,
    density: Float,
) {
    val size = state.sizePx
    LaunchedEffect(state, style, animated, wallpaper, wallpaperDim, size, density) {
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        state.requested.clear()
        try {
            withContext(Dispatchers.Default) { produceLoop(state, style, animated, wallpaper, wallpaperDim, size, density) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {

            android.util.Log.e("XioGlass", "backdrop producer failed", e)
        }
    }
}

private suspend fun CoroutineScope.produceLoop(
    state: GlassBackdropState,
    style: BackgroundStyle,
    animated: Boolean,
    wallpaper: ImageBitmap?,
    wallpaperDim: Float,
    size: IntSize,
    density: Float,
) {
    val sw = (size.width / BACKDROP_SCALE).coerceAtLeast(1)
    val sh = (size.height / BACKDROP_SCALE).coerceAtLeast(1)
    val palette = paletteOf(style)
    val live = animated && !(style == BackgroundStyle.Custom && wallpaper != null)
    val cache = HashMap<Int, ImageBitmap>()

    val softWallpaper: ImageBitmap? = wallpaper?.let {
        val b = it.asAndroidBitmap()
        if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false).asImageBitmap() else it
    }

    while (isActive) {
        val img = ImageBitmap(sw, sh)
        val canvas = Canvas(img)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(sw.toFloat(), sh.toFloat())) {
            if (style == BackgroundStyle.Custom && softWallpaper != null) {
                drawWallpaperCrop(softWallpaper, wallpaperDim)
            } else {
                drawBackgroundBlobs(palette, if (live) backgroundPhase() else 0f)
            }
        }
        val raw = img.asAndroidBitmapSafe()

        val keys = state.requested.toList()
        val out = HashMap<Int, ImageBitmap>()
        for (k in keys) {
            val sigma = k / 2f * density / BACKDROP_SCALE
            out[k] = BlurMath.blur(raw, sigma).asImageBitmap()
        }
        cache.clear()
        cache.putAll(out)
        state.frame = BackdropFrame(img, out)

        if (live) delay(150) else state.wake.receive()
    }
}

private fun ImageBitmap.asAndroidBitmapSafe(): Bitmap = this.asAndroidBitmap()

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWallpaperCrop(img: ImageBitmap, dim: Float) {
    val dw = size.width
    val dh = size.height
    val scale = maxOf(dw / img.width, dh / img.height)
    val srcW = (dw / scale).toInt().coerceIn(1, img.width)
    val srcH = (dh / scale).toInt().coerceIn(1, img.height)
    drawImage(
        image = img,
        srcOffset = androidx.compose.ui.unit.IntOffset((img.width - srcW) / 2, (img.height - srcH) / 2),
        srcSize = IntSize(srcW, srcH),
        dstSize = IntSize(dw.toInt(), dh.toInt()),
        filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
    )
    drawRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = dim.coerceIn(0f, 0.85f)))
}
