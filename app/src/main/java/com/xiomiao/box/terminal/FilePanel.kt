package com.xiomiao.box.terminal

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.system.ErrnoException
import android.system.Os
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xiomiao.box.R
import com.xiomiao.box.audio.LocalUiSounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FileClip {
    var files by mutableStateOf<List<File>>(emptyList())
    var cut by mutableStateOf(false)
}

private val FolderTint = Color(0xFF8EC5FF)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilePanel(onCd: (String) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sounds = LocalUiSounds.current
    val cid = ContainerStore.currentId ?: ""
    val rootfs = remember(cid) { ContainerStore.rootfs(cid) }
    val home = remember(cid) { ContainerStore.home(cid) }

    if (!home.isDirectory) {
        Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.fm_no_rootfs),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    var dirPath by remember(cid) { mutableStateOf(TerminalManager.fileDir ?: home.path) }
    var entries by remember { mutableStateOf<List<FEntry>>(emptyList()) }
    var tick by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var menu by remember { mutableStateOf(false) }
    var deleteAsk by remember { mutableStateOf<List<FEntry>?>(null) }
    var propsOf by remember { mutableStateOf<FEntry?>(null) }
    var permAsk by remember { mutableStateOf(false) }

    fun go(path: String) {
        dirPath = path
        TerminalManager.fileDir = path
        selected = emptySet()
    }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    fun guestPath(f: File): String {
        val rel = f.relativeTo(rootfs).path
        return if (rel.isEmpty() || rel == ".") "/" else "/$rel"
    }

    fun shownPath(f: File): String {
        val g = guestPath(f)
        return when {
            g == "/root" -> "~"
            g.startsWith("/root/") -> "~" + g.removePrefix("/root")
            else -> g
        }
    }

    androidx.compose.runtime.LaunchedEffect(dirPath, tick) {
        val d = File(dirPath)
        if (!d.isDirectory) {
            go(home.path)
            return@LaunchedEffect
        }
        entries = withContext(Dispatchers.IO) { FileOps.list(d, rootfs) }
    }

    val dir = File(dirPath)
    val selectedEntries = entries.filter { it.name in selected }

    fun open(e: FEntry) {
        if (!e.isDir) return
        val target = if (e.isLink) FileOps.resolveLink(e.file, rootfs) else e.file
        if (target != null && target.isDirectory) go(target.path)
    }

    fun paste() {
        val clip = FileClip.files
        val cut = FileClip.cut
        scope.launch {
            val err = withContext(Dispatchers.IO) {
                try {
                    for (src in clip) {
                        if (FileOps.lstat(src) == null) continue
                        if (src.isDirectory && FileOps.isInside(dir, src)) error("self")
                        val dst = FileOps.uniqueTarget(dir, src.name)
                        if (cut) FileOps.move(src, dst) else FileOps.copyTree(src, dst)
                    }
                    null
                } catch (e: Exception) {
                    e.message ?: e.javaClass.simpleName
                }
            }
            if (err == null && cut) FileClip.files = emptyList()
            if (err != null) toast(ctx.getString(R.string.fm_error, err))
            tick++
        }
    }

    fun deleteNow(list: List<FEntry>) {
        selected = emptySet()
        scope.launch {
            withContext(Dispatchers.IO) { list.forEach { it.file.deleteRecursivelyNoFollow() } }
            tick++
        }
    }

    fun export(list: List<FEntry>) {
        selected = emptySet()
        scope.launch {
            val n = withContext(Dispatchers.IO) {
                try {
                    FileOps.exportToDownloads(ctx, list.map { it.file })
                } catch (_: Exception) {
                    0
                }
            }
            toast(if (n > 0) ctx.getString(R.string.fm_exported, n) else ctx.getString(R.string.fm_export_failed))
        }
    }

    fun makeSdLink() {
        val link = File(dir, "sdcard")
        if (FileOps.lstat(link) != null) {
            toast(ctx.getString(R.string.fm_sdlink_exists))
        } else {
            try {
                Os.symlink("/sdcard", link.path)
                toast(ctx.getString(R.string.fm_sdlink_done, shownPath(link)))
                tick++
            } catch (e: ErrnoException) {
                toast(ctx.getString(R.string.fm_error, e.message ?: "errno"))
            }
        }
        if (!Environment.isExternalStorageManager()) permAsk = true
    }

    Column(modifier.fillMaxSize()) {

        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val atRoot = dir.path == rootfs.path
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = !atRoot) {
                        sounds.tap()
                        dir.parentFile?.let { go(it.path) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.fm_up),
                    tint = Color.White.copy(alpha = if (atRoot) 0.3f else 1f),
                )
            }
            Text(
                shownPath(dir),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            )
            Box {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).clickable { sounds.tap(); menu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.MoreVert, stringResource(R.string.fm_menu_more), tint = Color.White)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.fm_menu_cd)) },
                        onClick = {
                            menu = false
                            if (TerminalManager.current == null) {
                                toast(ctx.getString(R.string.fm_no_session))
                            } else {
                                onCd(guestPath(dir))
                                toast(ctx.getString(R.string.fm_cd_sent))
                            }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.fm_menu_sdlink)) },
                        onClick = {
                            menu = false
                            makeSdLink()
                        },
                    )
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (entries.isEmpty()) {
                Text(
                    stringResource(R.string.fm_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(entries, key = { it.name }) { e ->
                        val isSel = e.name in selected
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(if (isSel) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                                .combinedClickable(
                                    onClick = {
                                        sounds.tap()
                                        if (selected.isNotEmpty()) {
                                            selected = if (isSel) selected - e.name else selected + e.name
                                        } else {
                                            open(e)
                                        }
                                    },
                                    onLongClick = {
                                        sounds.tap()
                                        selected = if (isSel) selected - e.name else selected + e.name
                                    },
                                )
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (e.isDir) TermIcons.Folder else TermIcons.File,
                                contentDescription = null,
                                tint = if (e.isDir) FolderTint else Color.White.copy(alpha = 0.75f),
                                modifier = Modifier.size(26.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    entrySubtitle(ctx, e),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (isSel) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        if (selected.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.fm_selected, selected.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ActionPill(stringResource(R.string.fm_copy), Modifier.weight(1f)) {
                        FileClip.files = selectedEntries.map { it.file }
                        FileClip.cut = false
                        toast(ctx.getString(R.string.fm_clip_copied, selectedEntries.size))
                        selected = emptySet()
                    }
                    ActionPill(stringResource(R.string.fm_cut), Modifier.weight(1f)) {
                        FileClip.files = selectedEntries.map { it.file }
                        FileClip.cut = true
                        toast(ctx.getString(R.string.fm_clip_cut, selectedEntries.size))
                        selected = emptySet()
                    }
                    ActionPill(stringResource(R.string.fm_delete), Modifier.weight(1f)) { deleteAsk = selectedEntries }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ActionPill(stringResource(R.string.fm_export), Modifier.weight(1f)) { export(selectedEntries) }
                    if (selectedEntries.size == 1) {
                        ActionPill(stringResource(R.string.fm_props), Modifier.weight(1f)) { propsOf = selectedEntries[0] }
                    }
                    ActionPill(stringResource(R.string.common_cancel), Modifier.weight(1f)) { selected = emptySet() }
                }
            }
        } else if (FileClip.files.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(
                        if (FileClip.cut) R.string.fm_clip_cut else R.string.fm_clip_copied,
                        FileClip.files.size,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.2f),
                )
                ActionPill(stringResource(R.string.fm_paste), Modifier.weight(1f)) { paste() }
                ActionPill(stringResource(R.string.fm_clear), Modifier.weight(1f)) { FileClip.files = emptyList() }
            }
        } else {
            Spacer(Modifier.height(6.dp))
        }
    }

    deleteAsk?.let { list ->
        TermDialog(
            title = stringResource(R.string.fm_delete_title, list.size),
            onDismiss = { deleteAsk = null },
            confirmText = stringResource(R.string.fm_delete),
            onConfirm = {
                deleteAsk = null
                deleteNow(list)
            },
        ) {
            Text(
                stringResource(R.string.fm_delete_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    propsOf?.let { e -> PropertiesDialog(e, { f -> guestPath(f) }) { propsOf = null } }

    if (permAsk) {
        TermDialog(
            title = stringResource(R.string.fm_perm_title),
            onDismiss = { permAsk = false },
            confirmText = stringResource(R.string.fm_perm_go),
            onConfirm = {
                permAsk = false
                val uri = Uri.parse("package:${ctx.packageName}")
                try {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, uri))
                } catch (_: ActivityNotFoundException) {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            },
        ) {
            Text(
                stringResource(R.string.fm_perm_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ActionPill(label: String, modifier: Modifier, onClick: () -> Unit) {
    val sounds = LocalUiSounds.current
    Box(
        modifier
            .height(40.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .clickable {
                sounds.tap()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun entrySubtitle(ctx: android.content.Context, e: FEntry): String {
    val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(e.mtime))
    val head = when {
        e.isLink -> "→ ${e.linkTarget ?: "?"}"
        e.isDir -> date
        else -> Formatter.formatShortFileSize(ctx, e.size) + " · " + date
    }
    return head
}

@Composable
private fun PropertiesDialog(e: FEntry, guestPath: (File) -> String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val size by produceState(-1L, e) {
        value = withContext(Dispatchers.IO) { if (e.isDir && !e.isLink) FileOps.treeSize(e.file) else e.size }
    }
    val st = remember(e) { FileOps.lstat(e.file) }
    val rows = buildList {
        add(stringResource(R.string.fm_prop_name) to e.name)
        add(stringResource(R.string.fm_prop_path) to guestPath(e.file))
        add(
            stringResource(R.string.fm_prop_type) to stringResource(
                when {
                    e.isLink -> R.string.fm_type_link
                    e.isDir -> R.string.fm_type_folder
                    else -> R.string.fm_type_file
                }
            )
        )
        if (e.linkTarget != null) add(stringResource(R.string.fm_prop_link) to e.linkTarget)
        add(
            stringResource(R.string.fm_prop_size) to
                if (size < 0) "…" else Formatter.formatFileSize(ctx, size) + " ($size B)"
        )
        add(
            stringResource(R.string.fm_prop_modified) to
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(e.mtime))
        )
        if (st != null) add(stringResource(R.string.fm_prop_perm) to FileOps.modeString(st))
    }
    TermDialog(title = stringResource(R.string.fm_props), onDismiss = onDismiss) {
        rows.forEach { (k, v) ->
            Column {
                Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(v, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
