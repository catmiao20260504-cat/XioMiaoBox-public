package com.xiomiao.box.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xiomiao.box.R
import com.xiomiao.box.audio.LocalUiSounds
import com.xiomiao.box.data.AppViewModel
import com.xiomiao.box.glass.LocalGlassBackdrop
import com.xiomiao.box.glass.LocalGlassParams
import com.xiomiao.box.glass.LocalGlassQuality
import com.xiomiao.box.glass.BackdropProducer
import com.xiomiao.box.glass.glassSource
import com.xiomiao.box.glass.rememberGlassBackdropState
import com.xiomiao.box.tools.ToolRegistry
import com.xiomiao.box.ui.background.AppBackground
import com.xiomiao.box.ui.components.GlassIconButton
import com.xiomiao.box.data.resolveGlass
import com.xiomiao.box.ui.screens.HomeScreen
import com.xiomiao.box.ui.screens.SettingsScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val ID_SETTINGS = "settings"
private const val PARALLAX = 0.28f
private const val DIM_PER_LAYER = 0.18f
private const val FLING_VELOCITY = 700f

@Composable
fun AppRoot(vm: AppViewModel = viewModel()) {
    val settings by vm.settings.collectAsState()
    val wallpaper by vm.wallpaper.collectAsState()
    val backdrop = rememberGlassBackdropState()
    val scope = rememberCoroutineScope()

    var stackRaw by rememberSaveable { mutableStateOf("") }
    val stack = if (stackRaw.isEmpty()) emptyList() else stackRaw.split(",")

    val posState = remember { mutableFloatStateOf(stack.size.toFloat()) }
    var pos by posState
    var anim by remember { mutableStateOf<Job?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.importWallpaper(uri)
    }

    fun settleTo(target: Int, velocity: Float = 0f) {
        anim?.cancel()
        anim = scope.launch {
            animate(
                initialValue = pos,
                targetValue = target.toFloat(),
                initialVelocity = velocity,
                animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
            ) { v, _ -> pos = v }
            pos = target.toFloat()

            val cur = if (stackRaw.isEmpty()) emptyList() else stackRaw.split(",")
            if (cur.size > target) stackRaw = cur.take(target).joinToString(",")
        }
    }

    fun push(id: String) {
        if (stack.lastOrNull() == id) return
        anim?.cancel()
        stackRaw = (stack + id).joinToString(",")
        pos = (stack.size).toFloat()
        vm.sounds.page()
        settleTo(stack.size + 1)
    }

    fun pop() {
        if (stack.isEmpty()) return
        vm.sounds.page()
        settleTo(stack.size - 1)
    }

    BackHandler(enabled = stack.isNotEmpty()) { pop() }

    val glassParams = resolveGlass(settings).params
    backdrop.posState = posState
    backdrop.dimPerLayer = DIM_PER_LAYER
    BackdropProducer(
        state = backdrop,
        style = settings.background,
        animated = settings.animated,
        wallpaper = wallpaper,
        wallpaperDim = settings.wallpaperDim,
        density = LocalDensity.current.density,
    )

    CompositionLocalProvider(
        LocalAppSettings provides settings,
        LocalUpdateSettings provides vm::update,
        LocalGlassBackdrop provides backdrop,
        LocalGlassParams provides glassParams,
        LocalGlassQuality provides settings.quality,
        LocalUiSounds provides vm.sounds,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val widthPx = with(LocalDensity.current) { maxWidth.toPx() }

            val dragEnabled = stack.lastOrNull()?.let { ToolRegistry.byId(it)?.swipeBack } ?: true

            val dragState = rememberDraggableState { dx ->

                if (stackRaw.isEmpty() && dx < 0f) {
                    stackRaw = ID_SETTINGS
                    pos = 0f
                }
                val top = (if (stackRaw.isEmpty()) 0 else stackRaw.split(",").size).toFloat()
                pos = (pos - dx / widthPx).coerceIn(0f, top)
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .draggable(
                        enabled = dragEnabled,
                        state = dragState,
                        orientation = Orientation.Horizontal,
                        onDragStarted = { anim?.cancel() },
                        onDragStopped = { velocity ->
                            val top = if (stackRaw.isEmpty()) 0 else stackRaw.split(",").size
                            if (top == 0) {
                                pos = 0f
                            } else {
                                val goBack = when {
                                    velocity > FLING_VELOCITY -> true
                                    velocity < -FLING_VELOCITY -> false
                                    else -> pos < top - 0.5f
                                }
                                if (goBack) {
                                    vm.sounds.page()
                                    settleTo(top - 1, -velocity / widthPx)
                                } else {
                                    settleTo(top, -velocity / widthPx)
                                }
                            }
                        },
                    ),
            ) {

                Box(Modifier.fillMaxSize().glassSource(backdrop)) {
                    AppBackground(
                        style = settings.background,
                        animated = settings.animated,
                        wallpaper = wallpaper,
                        dim = settings.wallpaperDim,
                        modifier = Modifier.fillMaxSize(),
                    )

                    Box(
                        Modifier.fillMaxSize()
                            .background(Color.Black.copy(alpha = (DIM_PER_LAYER * pos).coerceIn(0f, 1f)))
                    )
                }

                val layerIds = listOf<String?>(null) + stack
                layerIds.forEachIndexed { i, id ->

                    val covered = (pos - i).coerceIn(0f, 1f)

                    val entered = if (i == 0) 1f else (pos - (i - 1)).coerceIn(0f, 1f)
                    val tx = (1f - entered) * widthPx - covered * PARALLAX * widthPx

                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {

                                val pNow = posState.floatValue
                                val cov = (pNow - i).coerceIn(0f, 1f)
                                val ent = if (i == 0) 1f else (pNow - (i - 1)).coerceIn(0f, 1f)
                                translationX = (1f - ent) * widthPx - cov * PARALLAX * widthPx

                                alpha = 1f - cov
                            }
                            .then(
                                if (i == 0) Modifier else Modifier

                                    .pointerInput(Unit) {
                                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                                    }
                            ),
                    ) {
                        if (id == null) {
                            HomeScreen(
                                onOpenTool = { tool -> push(tool.id) },
                                onOpenSettings = { push(ID_SETTINGS) },
                            )
                        } else if (id == ID_SETTINGS) {
                            SubPage(stringResource(R.string.settings_title), onBack = { pop() }) {
                                SettingsScreen(
                                    hasWallpaper = wallpaper != null,
                                    onOpenPage = { pid -> push(pid) },
                                    onPickWallpaper = {
                                        picker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onClearWallpaper = vm::clearWallpaper,
                                )
                            }
                        } else {
                            val page = ToolRegistry.byId(id)
                            val custom = page?.custom
                            if (page != null && custom != null) {
                                custom { pop() }
                            } else if (page != null) {
                                SubPage(stringResource(page.titleRes), onBack = { pop() }) { page.content() }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back), onBack)
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 14.dp),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
            content()
        }
    }
}
