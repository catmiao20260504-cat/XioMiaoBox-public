package com.xiomiao.box.terminal

import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.draw.blur
import com.xiomiao.box.glass.LocalGlassParams
import com.xiomiao.box.ui.LocalAppSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import com.xiomiao.box.R
import com.xiomiao.box.ui.components.GlassButton
import com.xiomiao.box.ui.components.GlassCard
import com.xiomiao.box.ui.components.GlassIconButton

@Composable
fun TerminalScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val effectOn = LocalAppSettings.current.sidebarEffect
    val baseParams = LocalGlassParams.current
    var sidebar by remember { mutableStateOf(false) }
    val overlay = remember { com.xiomiao.box.glass.GlassOverlay() }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val progress by animateFloatAsState(if (sidebar) 1f else 0f, tween(260), label = "sidebar")

    val notifLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(Unit) {
        val prefs = ctx.getSharedPreferences("xio_term", Context.MODE_PRIVATE)
        if (android.os.Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked_notif", false) &&
            androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            prefs.edit().putBoolean("asked_notif", true).apply()
            notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    ContainerStore.ensureInit(ctx)
    val hasProot = remember { TerminalEnv.hasProot(ctx) }

    val needsSetup = hasProot && ContainerStore.containers.isEmpty()

    LaunchedEffect(needsSetup, ContainerStore.currentId, TerminalManager.sessions.size) {
        if (!needsSetup) TerminalManager.ensureSession(ctx)
    }

    val hostView = LocalView.current
    fun hideIme() {
        (ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(hostView.windowToken, 0)
        TerminalManager.view?.clearFocus()
    }

    DisposableEffect(Unit) { onDispose { hideIme() } }
    LaunchedEffect(sidebar) { TerminalManager.sidebarOpen = sidebar }
    val leave = { hideIme(); onBack() }

    BackHandler(enabled = sidebar) { sidebar = false }
    BackHandler(enabled = !sidebar) { leave() }

    val sideParams = if (effectOn) {
        baseParams.copy(extraBlurDp = 33f, tintColor = Color.Black, tintAlpha = 0.33f)
    } else {
        baseParams
    }

    fun openSidebar() {
        if (sidebar) return
        TerminalManager.sidebarOpen = true
        hideIme()
        if (effectOn) {
            val r = kotlin.math.sqrt(baseParams.blurDp * baseParams.blurDp + 33f * 33f)
            overlay.capture(ctx, r, density) { sidebar = true }
        } else {
            overlay.clear()
            sidebar = true
        }
    }
    LaunchedEffect(sidebar, progress) { if (!sidebar && progress < 0.001f) overlay.clear() }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
        ) {
            if (!needsSetup) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.Black)
                    ) {
                        TerminalHost(Modifier.fillMaxSize().padding(top = HEADER_H))
                        TerminalHeader(
                            onBack = leave,
                            onMenu = { openSidebar() },
                            modifier = Modifier.align(Alignment.TopStart),
                        )
                        if (!hasProot) {
                            Text(
                                stringResource(R.string.term_no_proot_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                        if (TerminalManager.resizingFont) {
                            Text(
                                "${TerminalManager.fontSp} sp",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White.copy(alpha = 0.18f))
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                            )
                        }
                    }
                    ExtraKeysBar(Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            } else {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    ContainerSetup(Modifier.fillMaxSize().padding(top = HEADER_H))
                    TerminalHeader(
                        onBack = leave,
                        onMenu = { openSidebar() },
                        modifier = Modifier.align(Alignment.TopStart).padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        TerminalSidebar(
            progress = progress,
            params = sideParams,
            overlay = overlay,
            onClose = { sidebar = false },
            onCd = { path ->
                val q = path.replace("'", "'\\''")
                TerminalManager.write("cd '$q'\n")
                sidebar = false
            },
        )
    }
}

private val HEADER_H = 60.dp

@Composable
private fun TerminalHeader(onBack: () -> Unit, onMenu: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back), onBack)
        Spacer(Modifier.width(8.dp))

        GlassCard(Modifier.weight(1f).height(44.dp).padding(horizontal = 0.dp), cornerRadius = 22.dp) {
            Box(Modifier.fillMaxSize().padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = TerminalManager.current?.let { TerminalManager.displayName(it) }
                        ?: stringResource(R.string.tool_terminal_title),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        GlassIconButton(TermIcons.Menu, stringResource(R.string.term_menu_desc), onMenu)
    }
}

private fun spToPx(c: Context, sp: Float): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, c.resources.displayMetrics).toInt()

@Composable
private fun TerminalHost(modifier: Modifier) {
    val ctx = LocalContext.current
    AndroidView(
        modifier = modifier.padding(horizontal = 6.dp),
        factory = { c ->
            TerminalManager.loadFont(c)
            TerminalView(c, null).also { v ->
                v.setTerminalViewClient(viewClient(c, v))
                v.setTextSize(spToPx(c, TerminalManager.fontSp))

                v.setTypeface(
                    try {
                        Typeface.createFromAsset(c.assets, "fonts/JetBrainsMono-Regular.ttf")
                    } catch (_: Exception) {
                        Typeface.MONOSPACE
                    }
                )
                v.isFocusable = true
                v.isFocusableInTouchMode = true

                v.setOnTouchListener(
                    FontGestureListener(
                        c,
                        currentSp = { TerminalManager.fontSp },
                        onSize = { sp ->
                            if (sp != TerminalManager.fontSp) {
                                TerminalManager.fontSp = sp
                                v.setTextSize(spToPx(c, sp))
                            }
                        },
                        onActive = { on ->
                            TerminalManager.resizingFont = on
                            if (!on) TerminalManager.saveFont(c)
                        },
                    )
                )
                TerminalManager.view = v
            }
        },
        update = { v ->
            val s = TerminalManager.current?.term
            if (s != null && v.currentSession !== s) {
                v.attachSession(s)
                v.onScreenUpdated()
                v.post {
                    if (!TerminalManager.sidebarOpen) {
                        v.requestFocus()
                        (ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                            .showSoftInput(v, InputMethodManager.SHOW_IMPLICIT)
                    }
                }
            }
        },
        onRelease = { v -> if (TerminalManager.view === v) TerminalManager.view = null },
    )
}

private fun viewClient(ctx: Context, view: TerminalView): TerminalViewClient =
    proxyOf(TerminalViewClient::class.java) { name, _ ->
        when (name) {
            "onSingleTapUp" -> {
                view.requestFocus()
                (ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                    .showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
                null
            }
            "shouldEnforceCharBasedInput" -> true
            "isTerminalViewSelected" -> true
            "shouldBackButtonBeMappedToEscape", "shouldUseCtrlSpaceWorkaround" -> false
            "readControlKey" -> TerminalManager.readCtrl()
            "readAltKey" -> TerminalManager.readAlt()
            "readShiftKey", "readFnKey" -> false
            "onCodePoint", "onKeyDown", "onKeyUp", "onLongPress" -> false
            "onScale" -> 1f
            else -> Pass
        }
    }
