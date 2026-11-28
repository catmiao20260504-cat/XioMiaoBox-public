package com.xiomiao.box.ui.components

import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.xiomiao.box.glass.GlassOverlay
import com.xiomiao.box.glass.LocalGlassParams
import com.xiomiao.box.glass.glass
import com.xiomiao.box.ui.LocalAppSettings
import kotlinx.coroutines.launch

@Composable
fun GlassDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val ctx = LocalContext.current
    val settings = LocalAppSettings.current
    val spec = com.xiomiao.box.data.resolveGlass(settings)
    val density = LocalDensity.current.density
    val overlay = remember { GlassOverlay() }
    var ready by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        overlay.capture(ctx, spec.dialogGlassBlurDp, density, spec.dialogBackBlurDp) { ready = true }
    }
    if (!ready) return

    val anim = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { anim.animateTo(1f, tween(200)) }
    val close: () -> Unit = {
        scope.launch {
            anim.animateTo(0f, tween(140))
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {

        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.apply {
                setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setDimAmount(0f)
                setBackgroundDrawableResource(android.R.color.transparent)
                attributes = attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
            }
        }

        val panelParams = LocalGlassParams.current.copy(
            tintColor = spec.dialogTint,
            tintAlpha = spec.dialogTintAlpha,
            extraBlurDp = 0f,
        )

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { close() } },
        ) {

            overlay.light?.let { img ->
                Image(
                    bitmap = img,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    filterQuality = FilterQuality.Low,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = anim.value },
                )
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = anim.value }
                    .background(Color.Black.copy(alpha = spec.dialogDim.coerceIn(0f, 0.85f)))
            )

            Box(
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = anim.value
                        val sc = 0.94f + 0.06f * anim.value
                        scaleX = sc
                        scaleY = sc
                    }

                    .pointerInput(Unit) { detectTapGestures { } }
                    .glass(cornerRadius = 28.dp, params = panelParams, backdrop = null, overlay = overlay)
                    .padding(22.dp),
            ) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    MaterialTheme(colorScheme = darkColorScheme()) {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(title, style = MaterialTheme.typography.titleLarge)
                            content(close)
                        }
                    }
                }
            }
        }
    }
}
