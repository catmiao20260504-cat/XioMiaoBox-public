package com.xiomiao.box.image

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import com.xiomiao.box.R
import com.xiomiao.box.ui.components.GlassButton
import com.xiomiao.box.ui.components.GlassCard
import com.xiomiao.box.ui.components.GlassDialog
import com.xiomiao.box.ui.components.GlassTextField
import com.xiomiao.box.ui.components.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LOC = "__loc__"

private fun labelRes(tag: String): Int = when (tag) {
    ExifInterface.TAG_MAKE -> R.string.exif_make
    ExifInterface.TAG_MODEL -> R.string.exif_model
    ExifInterface.TAG_LENS_MODEL -> R.string.exif_lens
    ExifInterface.TAG_SOFTWARE -> R.string.exif_software
    ExifInterface.TAG_DATETIME_ORIGINAL -> R.string.exif_taken
    ExifInterface.TAG_DATETIME -> R.string.exif_modified
    ExifInterface.TAG_ARTIST -> R.string.exif_artist
    ExifInterface.TAG_COPYRIGHT -> R.string.exif_copyright
    ExifInterface.TAG_IMAGE_DESCRIPTION -> R.string.exif_desc
    ExifInterface.TAG_USER_COMMENT -> R.string.exif_comment
    ExifInterface.TAG_EXPOSURE_TIME -> R.string.exif_exposure
    ExifInterface.TAG_F_NUMBER -> R.string.exif_fnumber
    ExifInterface.TAG_ISO_SPEED_RATINGS -> R.string.exif_iso
    ExifInterface.TAG_FOCAL_LENGTH -> R.string.exif_focal
    ExifInterface.TAG_FLASH -> R.string.exif_flash
    else -> R.string.exif_orientation
}

@Composable
fun ExifPage(img: LoadedImage) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<ExifEdit.Info?>(null) }
    var loaded by remember { mutableStateOf(false) }
    val edits = remember { mutableStateMapOf<String, String?>() }
    var loc by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var locChanged by remember { mutableStateOf(false) }
    var clearAll by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }
    val canEdit = ExifEdit.writable(img)

    LaunchedEffect(img) {
        info = withContext(Dispatchers.IO) { ExifEdit.read(ctx, img) }
        loc = info?.latLon
        loaded = true
    }

    fun value(tag: String): String? =
        if (clearAll) null else if (edits.containsKey(tag)) edits[tag] else info?.tags?.get(tag)
    val dirty = clearAll || edits.isNotEmpty() || locChanged

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!canEdit) {
                Text(
                    stringResource(R.string.exif_readonly_fmt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            if (loaded && info == null) {
                Text(stringResource(R.string.exif_none_found), style = MaterialTheme.typography.bodyMedium)
            }
            Group(R.string.exif_g_camera, listOf(ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_LENS_MODEL, ExifInterface.TAG_SOFTWARE), ::value, edits.keys, canEdit) { editing = it }
            Group(R.string.exif_g_shoot, listOf(ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_ISO_SPEED_RATINGS, ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FLASH), ::value, edits.keys, false) {}
            Group(R.string.exif_g_time, listOf(ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME), ::value, edits.keys, canEdit) { editing = it }
            Group(R.string.exif_g_author, listOf(ExifInterface.TAG_ARTIST, ExifInterface.TAG_COPYRIGHT, ExifInterface.TAG_IMAGE_DESCRIPTION, ExifInterface.TAG_USER_COMMENT), ::value, edits.keys, canEdit) { editing = it }

            SectionTitle(stringResource(R.string.exif_g_place), Modifier.padding(start = 4.dp, top = 6.dp))
            GlassCard(Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                val cur = if (clearAll) null else loc
                RowItem(
                    stringResource(R.string.exif_location),
                    cur?.let { ExifEdit.fmtLoc(it) },
                    locChanged || clearAll,
                    canEdit,
                ) { editing = LOC }
            }

            if (canEdit) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(stringResource(R.string.exif_clear_all), { clearAll = true }, Modifier.weight(1f))
                    GlassButton(
                        stringResource(R.string.exif_reset),
                        { clearAll = false; edits.clear(); loc = info?.latLon; locChanged = false },
                        Modifier.weight(1f),
                    )
                }
            }
        }

        SaveBar(
            enabled = canEdit && dirty,
            onSave = { scope.launch { exportExif(ctx, img, edits.toMap(), loc, locChanged, clearAll, false) } },
            onShare = { scope.launch { exportExif(ctx, img, edits.toMap(), loc, locChanged, clearAll, true) } },
        )
    }

    editing?.let { tag ->
        if (tag == LOC) {
            LocDialog(
                current = loc,
                onDismiss = { editing = null },
                onApply = { loc = it; locChanged = true; clearAll = false; editing = null },
                onClear = { loc = null; locChanged = true; editing = null },
            )
        } else {
            TextDialog(
                title = stringResource(labelRes(tag)),
                initial = value(tag).orEmpty(),
                datetime = tag == ExifInterface.TAG_DATETIME_ORIGINAL || tag == ExifInterface.TAG_DATETIME,
                onDismiss = { editing = null },
                onApply = { v -> clearAll = false; edits[tag] = v.trim().ifEmpty { null }; editing = null },
            )
        }
    }
}

@Composable
private fun Group(
    titleRes: Int, tags: List<String>, value: (String) -> String?, changed: Set<String>,
    editable: Boolean, onEdit: (String) -> Unit,
) {
    SectionTitle(stringResource(titleRes), Modifier.padding(start = 4.dp, top = 6.dp))
    GlassCard(Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
        Column {
            tags.forEach { t ->
                RowItem(
                    stringResource(labelRes(t)),
                    value(t)?.let { ExifEdit.pretty(t, it) },
                    t in changed,
                    editable,
                ) { onEdit(t) }
            }
        }
    }
}

@Composable
private fun RowItem(label: String, value: String?, changed: Boolean, editable: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .then(if (editable) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value ?: stringResource(R.string.exif_empty),
            style = MaterialTheme.typography.bodyLarge,
            color = if (changed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = if (value == null) 0.45f else 1f),
        )
    }
}

@Composable
private fun TextDialog(title: String, initial: String, datetime: Boolean, onDismiss: () -> Unit, onApply: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    GlassDialog(title = title, onDismiss = onDismiss) { close ->
        GlassTextField(text, { text = it }, Modifier.fillMaxWidth(), placeholder = if (datetime) "2026:11:27 10:30:00" else "")
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton(stringResource(R.string.common_cancel), close, Modifier.weight(1f))
            GlassButton(stringResource(R.string.common_ok), { onApply(text); close() }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun LocDialog(
    current: Pair<Double, Double>?, onDismiss: () -> Unit,
    onApply: (Pair<Double, Double>) -> Unit, onClear: () -> Unit,
) {
    var text by remember { mutableStateOf(current?.let { ExifEdit.fmtLoc(it) }.orEmpty()) }
    val parsed = ExifEdit.parseLatLon(text)
    GlassDialog(title = stringResource(R.string.exif_location), onDismiss = onDismiss) { close ->
        GlassTextField(text, { text = it }, Modifier.fillMaxWidth(), placeholder = "25.0330, 121.5654")
        Text(
            if (text.isNotBlank() && parsed == null) stringResource(R.string.exif_loc_bad)
            else if (parsed != null) ExifEdit.fmtLoc(parsed) else stringResource(R.string.exif_loc_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton(stringResource(R.string.exif_clear_loc), { onClear(); close() }, Modifier.weight(1f))
            GlassButton(stringResource(R.string.common_ok), { if (parsed != null) { onApply(parsed); close() } }, Modifier.weight(1f))
        }
    }
}

private suspend fun exportExif(
    ctx: android.content.Context, img: LoadedImage, edits: Map<String, String?>,
    loc: Pair<Double, Double>?, locChanged: Boolean, clearAll: Boolean, share: Boolean,
) {
    val fmt = img.srcFmt ?: return
    val bytes = withContext(Dispatchers.IO) { ExifEdit.export(ctx, img, edits, loc, locChanged, clearAll) }
    if (bytes == null) {
        Toast.makeText(ctx, ctx.getString(R.string.img_save_failed), Toast.LENGTH_LONG).show()
        return
    }
    if (share) {
        ImageIo.share(ctx, bytes, img.name, fmt)
    } else {
        val path = withContext(Dispatchers.IO) { ImageIo.saveToGallery(ctx, bytes, img.name, fmt) }
        Toast.makeText(
            ctx,
            if (path != null) ctx.getString(R.string.img_saved, path) else ctx.getString(R.string.img_save_failed),
            Toast.LENGTH_LONG,
        ).show()
    }
}
