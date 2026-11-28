package com.xiomiao.box.terminal

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.xiomiao.box.R
import com.xiomiao.box.audio.LocalUiSounds
import com.xiomiao.box.glass.GlassParams
import com.xiomiao.box.glass.glass
import com.xiomiao.box.ui.components.GlassButton
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun TerminalSidebar(progress: Float, params: GlassParams, overlay: com.xiomiao.box.glass.GlassOverlay?, onClose: () -> Unit, onCd: (String) -> Unit) {
    if (progress < 0.001f) return

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val visibleW = minOf(maxWidth * 0.86f, 380.dp)
        val density = androidx.compose.ui.platform.LocalDensity.current
        val totalPx = with(density) { (visibleW + OVERSHOOT).toPx() }
        val overshootPx = with(density) { OVERSHOOT.toPx() }

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { onClose() } }
        )

        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(visibleW + OVERSHOOT)
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical))
                .padding(top = 8.dp, bottom = 8.dp)
                .offset { IntOffset((overshootPx + (1f - progress) * totalPx).roundToInt(), 0) }
                .glass(cornerRadius = 28.dp, params = params, overlay = overlay)
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            Box(Modifier.fillMaxSize().padding(end = OVERSHOOT)) {
                SidebarContent(onClose, onCd)
            }
        }
    }
}

private val OVERSHOOT = 28.dp

@Composable
private fun SidebarContent(onClose: () -> Unit, onCd: (String) -> Unit) {
    val pager = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    val sounds = LocalUiSounds.current
    val titles = listOf(stringResource(R.string.term_tab_sessions), stringResource(R.string.term_tab_files))

    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) {
    MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme()) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
            titles.forEachIndexed { i, t ->
                val sel = pager.currentPage == i
                Box(
                    Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = if (sel) 0.20f else 0.05f))
                        .clickable {
                            sounds.page()
                            scope.launch { pager.animateScrollToPage(i) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        t,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
            if (page == 0) SessionPage(onPicked = onClose) else FilePanel(onCd = onCd)
        }
    }
    }    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SessionPage(onPicked: () -> Unit) {
    val ctx = LocalContext.current
    val sounds = LocalUiSounds.current
    val cid = ContainerStore.currentId
    val sessions = TerminalManager.sessions.filter { it.containerId == cid }
    var renaming by remember { mutableStateOf<TermSession?>(null) }
    var switching by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            itemsIndexed(sessions, key = { _, s -> s.id }) { index, s ->
                val selected = s.id == TerminalManager.currentId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                        .combinedClickable(
                            onClick = {
                                sounds.tap()
                                TerminalManager.select(s)
                                onPicked()
                            },
                            onLongClick = {
                                sounds.tap()
                                renaming = s
                            },
                        )
                        .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "[${index + 1}] ${TerminalManager.displayName(s)}",
                        style = MaterialTheme.typography.titleSmall.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                    )
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).clickable {
                            sounds.tap()
                            TerminalManager.close(s)
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.term_close_session),
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        JobsList(Modifier.fillMaxWidth().padding(horizontal = 12.dp))
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        ) {
            GlassButton(
                text = ContainerStore.current?.name ?: stringResource(R.string.container_none),
                onClick = { switching = true },
                modifier = Modifier.weight(1f),
            )
            GlassButton(
                text = stringResource(R.string.term_new_session),
                onClick = {
                    TerminalManager.newSession(ctx)
                    onPicked()
                },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(2.dp))
    }

    if (switching) {
        ContainerSwitcher(onDismiss = { switching = false }, onSwitched = { switching = false; onPicked() })
    }

    renaming?.let { s ->
        var text by remember(s) { mutableStateOf(s.customName ?: "") }
        TermDialog(
            title = stringResource(R.string.term_rename_title),
            onDismiss = { renaming = null },
            confirmText = stringResource(R.string.common_ok),
            onConfirm = {
                s.customName = text.trim().ifEmpty { null }
                renaming = null
            },
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text(TerminalManager.displayName(s)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.term_rename_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
