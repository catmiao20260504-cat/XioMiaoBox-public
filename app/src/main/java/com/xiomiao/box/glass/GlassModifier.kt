package com.xiomiao.box.glass

import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Composable
fun Modifier.glass(
    cornerRadius: Dp = 24.dp,
    params: GlassParams = LocalGlassParams.current,
    quality: GlassQuality = LocalGlassQuality.current,
    backdrop: GlassBackdropState? = LocalGlassBackdrop.current,
    overlay: GlassOverlay? = null,
): Modifier = this then GlassElement(backdrop, cornerRadius, params, quality, overlay)

private data class GlassElement(
    val backdrop: GlassBackdropState?,
    val cornerRadius: Dp,
    val params: GlassParams,
    val quality: GlassQuality,
    val overlay: GlassOverlay?,
) : ModifierNodeElement<GlassNode>() {
    override fun create() = GlassNode(backdrop, cornerRadius, params, quality, overlay)

    override fun update(node: GlassNode) {
        node.backdrop = backdrop
        node.cornerRadius = cornerRadius
        node.params = params
        node.quality = quality
        node.overlay = overlay
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glass"
    }
}

private class GlassNode(
    var backdrop: GlassBackdropState?,
    var cornerRadius: Dp,
    var params: GlassParams,
    var quality: GlassQuality,
    var overlay: GlassOverlay?,
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {

    private var coordinates: LayoutCoordinates? = null

    private var shader: RuntimeShader? = null
    private var bitmapShader: BitmapShader? = null
    private var shaderBitmap: android.graphics.Bitmap? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val matrix = Matrix()
    private var loggedOnce = false

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates

        invalidateDraw()
    }

    override fun onDetach() {
        coordinates = null
        shader = null
        bitmapShader = null
        shaderBitmap = null
    }

    override fun ContentDrawScope.draw() {
        val w = size.width
        val h = size.height
        if (w > 0f && h > 0f) drawGlassBody(w, h)
        drawContent()
    }

    private fun ContentDrawScope.drawGlassBody(w: Float, h: Float) {
        val p = params
        val radiusPx = minOf(cornerRadius.toPx(), minOf(w, h) / 2f)
        val path = Path().apply {
            addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(radiusPx)))
        }

        val bd = backdrop
        val src = bd?.sourceCoordinates
        val own = coordinates
        val attached = own != null && own.isAttached

        clipPath(path) {
            var drawn = false
            if (quality != GlassQuality.Flat && attached && own != null) {
                val ov = overlay?.image
                if (ov != null) {

                    drawBitmapBackdrop(ov, own.positionInWindow(), w, h, radiusPx)
                    drawn = true
                } else if (bd != null && src != null && src.isAttached) {
                    val frame = bd.frame
                    if (frame != null) {
                        val total = sqrt(p.blurDp * p.blurDp + p.extraBlurDp * p.extraBlurDp)
                        val key = (total * 2f).roundToInt()
                        val dim = bd.dimAlpha
                        val bmp = if (key <= 0) frame.base else (frame.blurred[key] ?: run { bd.request(key); nearest(frame, key) })
                        drawBitmapBackdrop(bmp, src.localPositionOf(own, Offset.Zero), w, h, radiusPx)

                        if (dim > 0.001f) drawRect(Color.Black.copy(alpha = dim))
                        drawn = true
                    }
                }
            }
            if (!drawn) {

                drawRect(Color(0xFF1B2238).copy(alpha = 0.78f))
            }
            drawRect(p.tintColor.copy(alpha = p.tintAlpha))
            if (p.sheen > 0f) {
                drawRect(
                    Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = p.sheen), Color.Transparent),
                        startY = 0f,
                        endY = h * 0.55f,
                    )
                )
            }

            val a = p.borderAlpha
            drawPath(
                path = path,
                brush = Brush.linearGradient(
                    0f to Color.White.copy(alpha = a),
                    0.45f to Color.White.copy(alpha = a * 0.12f),
                    0.55f to Color.White.copy(alpha = a * 0.12f),
                    1f to Color.White.copy(alpha = a * 0.5f),
                    start = Offset.Zero,
                    end = Offset(w, h),
                ),
                style = Stroke(width = 2.4.dp.toPx()),
            )
        }
    }

    private fun nearest(frame: BackdropFrame, key: Int): ImageBitmap =
        frame.blurred.keys.minByOrNull { kotlin.math.abs(it - key) }?.let { frame.blurred[it] } ?: frame.base

    private fun DrawScope.drawBitmapBackdrop(bmp: ImageBitmap, origin: Offset, w: Float, h: Float, radiusPx: Float) {
        val p = params
        val s = BACKDROP_SCALE.toFloat()
        val full = quality == GlassQuality.Full && p.refraction > 0.001f

        if (!loggedOnce) {
            loggedOnce = true
            android.util.Log.i("XioGlass", "draw: quality=$quality full=$full bmp=${bmp.width}x${bmp.height} elem=${w.toInt()}x${h.toInt()} origin=$origin")
        }

        if (!full) {
            withTransform({
                translate(left = -origin.x, top = -origin.y)
                scale(scaleX = s, scaleY = s, pivot = Offset.Zero)
            }) {
                drawImage(bmp, filterQuality = FilterQuality.Low)
            }
            return
        }

        val ab = bmp.asAndroidBitmap()
        val sh = shader ?: RuntimeShader(GLASS_AGSL).also { shader = it }
        var bs = bitmapShader
        if (bs == null || shaderBitmap !== ab) {
            bs = BitmapShader(ab, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            bs.filterMode = BitmapShader.FILTER_MODE_LINEAR
            bitmapShader = bs
            shaderBitmap = ab
        }

        matrix.reset()
        matrix.setScale(s, s)
        matrix.postTranslate(-origin.x, -origin.y)
        bs.setLocalMatrix(matrix)

        val edgePx = p.edgeDp.dp.toPx()
        sh.setInputShader("content", bs)
        sh.setFloatUniform("uSize", w, h)
        sh.setFloatUniform("uMargin", 0f)
        sh.setFloatUniform("uRadius", radiusPx)
        sh.setFloatUniform("uEdge", maxOf(edgePx, 1f))
        sh.setFloatUniform("uStrength", p.refraction)
        sh.setFloatUniform("uDispersion", p.dispersion)
        sh.setFloatUniform("uSaturation", p.saturation)
        sh.setFloatUniform("uRim", p.rimLight)
        paint.shader = sh
        drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, w, h, paint) }
    }
}
