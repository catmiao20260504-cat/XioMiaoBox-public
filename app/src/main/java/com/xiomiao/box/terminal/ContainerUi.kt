package com.xiomiao.box.terminal

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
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
import com.xiomiao.box.ui.components.GlassButton

@Composable
fun ContainerCatalog(modifier: Modifier = Modifier, onDone: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val picked = remember { mutableStateOf(setOf<String>()) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            ContainerOps.importArchive(ctx, uri)
            onDone?.invoke()
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Distros.all.forEach { d ->
            val on = d.id in picked.value
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = if (on) 0.16f else 0.06f))
                    .clickable { picked.value = if (on) picked.value - d.id else picked.value + d.id }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = on, onCheckedChange = null)
                Text(d.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).padding(start = 10.dp))
                Text(d.approxSize, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        GlassButton(
            stringResource(R.string.catalog_install),
            onClick = {
                Distros.all.filter { it.id in picked.value }.forEach { ContainerOps.install(ctx, it) }
                picked.value = emptySet()
                onDone?.invoke()
            },
            modifier = Modifier.fillMaxWidth(),
        )
        GlassButton(
            stringResource(R.string.catalog_import),
            onClick = { importer.launch(arrayOf("*/*")) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun stepText(step: JobStep): String = stringResource(
    when (step) {
        JobStep.Queued -> R.string.job_step_queued
        JobStep.Download -> R.string.job_step_download
        JobStep.Verify -> R.string.job_step_verify
        JobStep.Extract -> R.string.job_step_extract
        JobStep.Configure -> R.string.job_step_config
        JobStep.Copy -> R.string.job_step_copy
        JobStep.Pack -> R.string.job_step_pack
        JobStep.Delete -> R.string.job_step_delete
    }
)

@Composable
fun JobsList(modifier: Modifier = Modifier) {
    val jobs = ContainerOps.jobs
    if (jobs.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        jobs.toList().forEach { j ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(j.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (j.error != null || j.note != null) {
                        Box(
                            Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).clickable { ContainerOps.dismiss(j) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.job_dismiss),
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                val err = j.error
                val note = j.note
                when {
                    err != null -> Text(
                        stringResource(R.string.job_failed, err),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFF8A80),
                    )
                    note != null -> Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> {
                        Text(stepText(j.step), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (j.step == JobStep.Queued || j.step == JobStep.Configure || j.step == JobStep.Delete) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(progress = { j.progress }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ContainerSetup(modifier: Modifier = Modifier) {
    LazyColumn(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(stringResource(R.string.container_setup_title), style = MaterialTheme.typography.titleLarge) }
        item { ContainerCatalog() }
        item { JobsList() }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContainerSwitcher(onDismiss: () -> Unit, onSwitched: () -> Unit) {
    val ctx = LocalContext.current
    val sounds = LocalUiSounds.current
    var adding by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf<Container?>(null) }

    TermDialog(title = stringResource(R.string.container_title), onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ContainerStore.containers.toList().forEach { c ->
                val selected = c.id == ContainerStore.currentId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = if (selected) 0.18f else 0.06f))
                        .combinedClickable(
                            onClick = {
                                sounds.tap()
                                TerminalManager.switchContainer(ctx, c.id)
                                onSwitched()
                            },
                            onLongClick = { sounds.tap(); managing = c },
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(
                                Distros.byId(c.distro)?.title ?: c.distro,
                                c.version.takeIf { it.isNotEmpty() },
                                if (c.exposeHome) stringResource(R.string.container_exposed_tag) else null,
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (selected) Text("●", color = Color(0xFF7CE0A6))
                }
            }
            JobsList(Modifier.padding(top = 4.dp))
            GlassButton(
                stringResource(R.string.container_new),
                onClick = { adding = true },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
    }

    if (adding) {
        TermDialog(title = stringResource(R.string.container_new), onDismiss = { adding = false }) {
            ContainerCatalog(onDone = { adding = false })
        }
    }
    managing?.let { c -> ContainerActions(c, onDismiss = { managing = null }) }
}

@Composable
private fun ContainerActions(c: Container, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    @Composable
    fun Item(text: String, onClick: () -> Unit) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) { Text(text, style = MaterialTheme.typography.bodyLarge) }
    }

    if (!renaming && !deleting) {
        TermDialog(title = c.name, onDismiss = onDismiss) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Item(stringResource(R.string.container_rename)) { renaming = true }
                Item(stringResource(R.string.container_copy)) { ContainerOps.copy(ctx, c); onDismiss() }
                Item(stringResource(R.string.container_export)) { ContainerOps.export(ctx, c); onDismiss() }
                Item(stringResource(if (c.exposeHome) R.string.container_unexpose else R.string.container_expose)) {
                    ContainerOps.setExposeHome(ctx, c, !c.exposeHome); onDismiss()
                }
                Item(stringResource(R.string.container_delete)) { deleting = true }
            }
        }
    }
    if (renaming) {
        var text by remember(c) { mutableStateOf(c.name) }
        TermDialog(
            title = stringResource(R.string.container_rename),
            onDismiss = onDismiss,
            confirmText = stringResource(R.string.common_ok),
            onConfirm = { ContainerOps.rename(c, text); onDismiss() },
        ) {
            OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
    if (deleting) {
        TermDialog(
            title = stringResource(R.string.container_delete),
            onDismiss = onDismiss,
            confirmText = stringResource(R.string.container_delete),
            onConfirm = { ContainerOps.delete(ctx, c); onDismiss() },
        ) {
            Text(stringResource(R.string.container_delete_msg, c.name), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
