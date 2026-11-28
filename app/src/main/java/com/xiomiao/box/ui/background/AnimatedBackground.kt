package com.xiomiao.box.ui.background

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.xiomiao.box.data.BackgroundStyle
import kotlin.math.cos
import kotlin.math.sin

internal class Blob(
    val color: Color,
    val cx: Float,
    val cy: Float,
    val radius: Float,
    val driftX: Float,
    val driftY: Float,
    val phase: Float,
)

internal class Palette(val base: Color, val blobs: List<Blob>)

internal fun paletteOf(style: BackgroundStyle): Palette = when (style) {
    BackgroundStyle.Aurora -> Palette(
        Color(0xFF070B18),
        listOf(
            Blob(Color(0xFF2EE6A6), 0.20f, 0.18f, 0.62f, 0.10f, 0.06f, 0.0f),
            Blob(Color(0xFF4C6DFF), 0.85f, 0.30f, 0.66f, 0.08f, 0.10f, 1.7f),
            Blob(Color(0xFFB04CFF), 0.30f, 0.72f, 0.70f, 0.12f, 0.07f, 3.1f),
            Blob(Color(0xFF19C3FF), 0.90f, 0.88f, 0.58f, 0.07f, 0.09f, 4.6f),
        ),
    )
    BackgroundStyle.Sunset -> Palette(
        Color(0xFF120912),
        listOf(
            Blob(Color(0xFFFF6A3D), 0.15f, 0.20f, 0.66f, 0.10f, 0.07f, 0.4f),
            Blob(Color(0xFFFF3D87), 0.88f, 0.26f, 0.62f, 0.08f, 0.09f, 2.0f),
            Blob(Color(0xFFFFB347), 0.35f, 0.78f, 0.70f, 0.11f, 0.06f, 3.5f),
            Blob(Color(0xFF8A3DFF), 0.92f, 0.85f, 0.56f, 0.07f, 0.08f, 5.0f),
        ),
    )
    BackgroundStyle.Custom -> paletteOf(BackgroundStyle.Aurora)
    BackgroundStyle.Ocean -> Palette(
        Color(0xFF04101A),
        listOf(
            Blob(Color(0xFF0FA3B1), 0.18f, 0.22f, 0.66f, 0.09f, 0.07f, 0.8f),
            Blob(Color(0xFF2563EB), 0.86f, 0.34f, 0.68f, 0.08f, 0.10f, 2.4f),
            Blob(Color(0xFF14B8A6), 0.32f, 0.80f, 0.72f, 0.11f, 0.06f, 3.9f),
            Blob(Color(0xFF6366F1), 0.90f, 0.90f, 0.56f, 0.07f, 0.08f, 5.3f),
        ),
    )
}

@Composable
fun AppBackground(
    style: BackgroundStyle,
    animated: Boolean,
    wallpaper: ImageBitmap?,
    dim: Float,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        if (style == BackgroundStyle.Custom && wallpaper != null) {
            Image(
                bitmap = wallpaper,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim.coerceIn(0f, 0.85f))))
        } else {
            AnimatedBackground(style, animated, Modifier.fillMaxSize())
        }
    }
}

@Composable
fun AnimatedBackground(
    style: BackgroundStyle,
    animated: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = remember(style) { paletteOf(style) }

    val phase = remember { mutableFloatStateOf(backgroundPhase()) }
    if (animated) {
        LaunchedEffect(Unit) {
            while (true) {
                withFrameNanos { phase.floatValue = backgroundPhase() }
            }
        }
    }

    Canvas(modifier) {

        drawBackgroundBlobs(palette, if (animated) phase.floatValue else 0f)
    }
}

private const val PERIOD_MS = 40_000L

fun backgroundPhase(): Float =
    ((android.os.SystemClock.uptimeMillis() % PERIOD_MS).toFloat() / PERIOD_MS) * (2f * Math.PI).toFloat()

internal fun DrawScope.drawBackgroundBlobs(palette: Palette, t: Float) {
    drawRect(palette.base)
    val w = size.width
    val h = size.height
    val unit = maxOf(w, h)
    for (b in palette.blobs) {
        val x = (b.cx + b.driftX * sin(t + b.phase)) * w
        val y = (b.cy + b.driftY * cos(t * 1.3f + b.phase)) * h
        val r = b.radius * unit
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(b.color.copy(alpha = 0.85f), b.color.copy(alpha = 0f)),
                center = Offset(x, y),
                radius = r,
            ),
            radius = r,
            center = Offset(x, y),
        )
    }
}
