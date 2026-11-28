package com.xiomiao.box.gps

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xiomiao.box.R
import com.xiomiao.box.terminal.TermDialog
import com.xiomiao.box.ui.components.GlassButton
import com.xiomiao.box.ui.components.GlassTextField
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private fun modeLabelRes(m: TravelMode) = when (m) {
    TravelMode.Walk -> R.string.gps_mode_walk
    TravelMode.Run -> R.string.gps_mode_run
    TravelMode.Bike -> R.string.gps_mode_bike
    TravelMode.Car -> R.string.gps_mode_car
    TravelMode.Transit -> R.string.gps_mode_transit
    TravelMode.Other -> R.string.gps_mode_other
}

private fun fmtDist(m: Double) = if (m >= 1000) String.format(Locale.US, "%.2f km", m / 1000) else "${m.roundToInt()} m"
private fun fmtDur(ms: Long): String {
    val s = ms / 1000
    return String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color.White.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.1f))
            .border(1.dp, Color.White.copy(alpha = if (selected) 0.7f else 0.25f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) { Text(text, style = MaterialTheme.typography.bodyMedium) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoggerPanel(
    precision: Int,
    viewing: Track?,
    onView: (Track?) -> Unit,
    onRecorded: () -> Unit,
    canRecord: Boolean,
    requestPerm: () -> Unit,
) {
    val ctx = LocalContext.current
    val st = RecorderState
    val tracks = remember { mutableStateListOf<Track>().also { it.addAll(TrackStore.list(ctx)) } }
    fun refresh() { tracks.clear(); tracks.addAll(TrackStore.list(ctx)) }

    var now by remember { mutableStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(st.status) {
        while (st.status == RecStatus.Recording) {
            now = android.os.SystemClock.elapsedRealtime()
            delay(1000)
        }
    }

    var confirmStop by remember { mutableStateOf(false) }
    var pausedByStop by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var exportTrack by remember { mutableStateOf<Track?>(null) }
    var deleteTrack by remember { mutableStateOf<Track?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (st.status == RecStatus.Idle) {
            ActionTile(
                icon = GpsIcons.Play,
                color = TileViolet,
                title = stringResource(R.string.gps_rec_start),
                subtitle = stringResource(R.string.gps_tile_start_sub),
                modifier = Modifier.fillMaxWidth(),
                onClick = { if (canRecord) Recorder.start(ctx, precision) else requestPerm() },
            )
        } else {
            SheetCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Stat(fmtDur(st.elapsed(now)), stringResource(R.string.gps_stat_time))
                    Stat(fmtDist(st.distance), stringResource(R.string.gps_stat_distance))
                    Stat("${st.points.size}", stringResource(R.string.gps_stat_points))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val recording = st.status == RecStatus.Recording
                ActionTile(
                    icon = if (recording) GpsIcons.Pause else GpsIcons.Play,
                    color = TileOrange,
                    title = stringResource(if (recording) R.string.gps_rec_pause else R.string.gps_rec_resume),
                    modifier = Modifier.weight(1f),
                    onClick = { if (recording) Recorder.pause(ctx) else Recorder.resume(ctx) },
                )
                ActionTile(
                    icon = GpsIcons.Stop,
                    color = TileRed,
                    title = stringResource(R.string.gps_rec_stop),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        pausedByStop = recording
                        if (recording) Recorder.pause(ctx)
                        confirmStop = true
                    },
                )
            }
        }

        if (viewing != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.gps_viewing, viewing.name),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                )
                TextButton(onClick = { onView(null) }) { Text(stringResource(R.string.gps_close_view)) }
            }
        }

        if (st.status == RecStatus.Idle) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(stringResource(R.string.gps_history), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.gps_history_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (tracks.isNotEmpty()) {
                TrackList(
                    tracks = tracks,
                    viewingId = viewing?.id,
                    onTap = { onView(if (viewing?.id == it.id) null else it) },
                    onExport = { exportTrack = it },
                    onDelete = { deleteTrack = it },
                    onReorder = { from, to ->
                        val t = tracks.removeAt(from)
                        tracks.add(to, t)
                        TrackStore.saveAll(ctx, tracks.toList())
                    },
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmStop) {
        TermDialog(
            title = stringResource(R.string.gps_stop_confirm_title),
            onDismiss = {
                confirmStop = false
                if (pausedByStop) Recorder.resume(ctx)
            },
            confirmText = stringResource(R.string.gps_rec_stop),
            onConfirm = { confirmStop = false; editing = true },
        ) {
            Text(stringResource(R.string.gps_stop_confirm_msg), style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (editing) {
        var name by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())) }
        var mode by remember { mutableStateOf(TravelMode.Walk) }
        var tagText by remember { mutableStateOf("") }
        TermDialog(
            title = stringResource(R.string.gps_save_title),
            onDismiss = { editing = false; if (pausedByStop) Recorder.resume(ctx) },
            confirmText = stringResource(R.string.gps_save),
            onConfirm = {
                val tags = tagText.split(',', '，', ' ', '、').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                Recorder.finish(ctx, name.trim().ifBlank { "track" }, mode, tags)
                Recorder.clearLive()
                editing = false
                refresh()
                onRecorded()
            },
        ) {
            GlassTextField(name, { name = it }, Modifier.fillMaxWidth(), stringResource(R.string.gps_name_hint))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (m in TravelMode.values()) Chip(stringResource(modeLabelRes(m)), mode == m) { mode = m }
            }
            GlassTextField(tagText, { tagText = it }, Modifier.fillMaxWidth(), stringResource(R.string.gps_tags_hint))
            TextButton(onClick = {
                Recorder.discard(ctx); Recorder.clearLive(); editing = false; refresh()
            }) { Text(stringResource(R.string.gps_discard)) }
        }
    }
    exportTrack?.let { t ->
        TermDialog(title = stringResource(R.string.gps_export_title), onDismiss = { exportTrack = null }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (kml in listOf(false, true)) {
                    GlassButton(
                        text = if (kml) "KML" else "GPX",
                        onClick = {
                            val path = TrackStore.export(ctx, t, kml)
                            exportTrack = null
                            Toast.makeText(
                                ctx,
                                if (path != null) ctx.getString(R.string.gps_exported, path) else ctx.getString(R.string.gps_export_failed),
                                Toast.LENGTH_LONG,
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
    deleteTrack?.let { t ->
        TermDialog(
            title = stringResource(R.string.gps_delete_title),
            onDismiss = { deleteTrack = null },
            confirmText = stringResource(R.string.gps_delete),
            onConfirm = {
                TrackStore.delete(ctx, t.id)
                if (viewing?.id == t.id) onView(null)
                deleteTrack = null
                refresh()
            },
        ) { Text(stringResource(R.string.gps_delete_msg, t.name), style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TrackList(
    tracks: List<Track>,
    viewingId: String?,
    onTap: (Track) -> Unit,
    onExport: (Track) -> Unit,
    onDelete: (Track) -> Unit,
    onReorder: (from: Int, to: Int) -> Unit,
) {
    val rowH = 68.dp
    val gap = 8.dp
    val step = with(LocalDensity.current) { (rowH + gap).toPx() }
    val haptic = LocalHapticFeedback.current
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    fun target(): Pair<Int, Int> {
        val from = tracks.indexOfFirst { it.id == dragId }
        if (from < 0) return -1 to -1
        return from to (from + (dragOffset / step).roundToInt()).coerceIn(0, tracks.lastIndex)
    }

    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        val (from, to) = target()
        tracks.forEachIndexed { i, t ->
            key(t.id) {
                val dragging = t.id == dragId
                val shift = when {
                    dragging -> dragOffset
                    dragId != null && from < to && i in (from + 1)..to -> -step
                    dragId != null && from > to && i in to until from -> step
                    else -> 0f
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(rowH)
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = shift
                            if (dragging) { scaleX = 1.03f; scaleY = 1.03f }
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (t.id == viewingId) Color.White.copy(alpha = 0.26f)
                            else Color.White.copy(alpha = if (dragging) 0.22f else 0.1f),
                        )
                        .clickable { onTap(t) }
                        .pointerInput(t.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragId = t.id; dragOffset = 0f
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDrag = { change, d -> change.consume(); dragOffset += d.y },
                                onDragEnd = {
                                    val (f, tt) = target()
                                    dragId = null; dragOffset = 0f
                                    if (f >= 0 && f != tt) onReorder(f, tt)
                                },
                                onDragCancel = { dragId = null; dragOffset = 0f },
                            )
                        }
                        .padding(start = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(t.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                        Text(
                            buildString {
                                append(SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(t.createdAt)))
                                append(" · "); append(fmtDist(t.distance))
                                append(" · "); append(fmtDur(t.durationMs))
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        if (t.tags.isNotEmpty()) {
                            Text(
                                t.tags.joinToString(" ") { "#$it" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                    RowIcon(GpsIcons.Share) { onExport(t) }
                    RowIcon(GpsIcons.Delete) { onDelete(t) }
                }
            }
        }
    }
}

@Composable
private fun RowIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}
