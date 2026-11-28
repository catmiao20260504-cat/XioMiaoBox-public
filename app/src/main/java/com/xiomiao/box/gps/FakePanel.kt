package com.xiomiao.box.gps

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xiomiao.box.R
import com.xiomiao.box.terminal.TermDialog
import com.xiomiao.box.ui.components.GlassChoiceRow
import com.xiomiao.box.ui.components.GlassSliderRow
import com.xiomiao.box.ui.components.GlassSwitchRow
import com.xiomiao.box.ui.components.GlassTextField
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun FakePanel(
    picked: LL?,
    onGo: (LL) -> Unit,
    canRun: Boolean,
    requestPerm: () -> Unit,
    onRouteLoaded: (List<LL>) -> Unit = {},
) {
    val ctx = LocalContext.current
    val ms = MockState
    var speed by remember { mutableFloatStateOf(0f) }
    var jitter by remember { mutableFloatStateOf(3f) }
    val favs = remember { mutableStateListOf<Fav>().also { it.addAll(FakeFavs.list(ctx)) } }
    var guide by remember { mutableStateOf(false) }
    var addFav by remember { mutableStateOf(false) }
    val rs = RouteSim
    val route = rs.route
    var routeSpeed by remember { mutableFloatStateOf(5f) }
    var routeMult by remember { mutableFloatStateOf(1f) }
    var routeTimed by remember { mutableStateOf(false) }
    var routeLoop by remember { mutableStateOf(false) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val r = RouteParser.load(ctx, uri)
        if (r == null) {
            android.widget.Toast.makeText(ctx, R.string.route_bad, android.widget.Toast.LENGTH_SHORT).show()
        } else {
            RouteSim.stop()
            RouteSim.route = r
            routeTimed = r.times != null
            onRouteLoaded(r.pts)
        }
    }
    LaunchedEffect(routeSpeed, routeMult, routeTimed, routeLoop) {
        rs.speedMs = routeSpeed / 3.6; rs.mult = routeMult.toDouble(); rs.useTime = routeTimed; rs.loop = routeLoop
    }
    fun startRoute() {
        when {
            !canRun -> requestPerm()
            !Mock.canMock(ctx) -> guide = true
            else -> Mock.startRoute(ctx, jitter.toDouble())
        }
    }

    fun push() {
        val p = picked ?: return
        RouteSim.stop()
        Mock.update(p.lat, p.lon, speed.toDouble(), jitter.toDouble())
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(stringResource(R.string.fake_target_title), style = MaterialTheme.typography.titleMedium)
            Text(
                if (picked == null) stringResource(R.string.fake_target_none)
                else stringResource(R.string.fake_target, fmt(picked.lat), fmt(picked.lon)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (ms.active) {
            Text(
                stringResource(
                    if (ms.moving) R.string.fake_status_moving else R.string.fake_status_on,
                    fmt(ms.curLat), fmt(ms.curLon),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SheetCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                GlassSliderRow(
                    label = stringResource(R.string.fake_speed),
                    value = speed,
                    range = 0f..120f,
                    valueText = if (speed < 1f) stringResource(R.string.fake_teleport) else "${speed.roundToInt()} km/h",
                ) { v -> speed = v; if (ms.active) push() }
                GlassSliderRow(
                    label = stringResource(R.string.fake_jitter),
                    value = jitter,
                    range = 0f..30f,
                    valueText = "${jitter.roundToInt()} m",
                ) { v -> jitter = v; if (ms.active) push() }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!ms.active) {
                ActionTile(
                    icon = GpsIcons.Pin,
                    color = TileGreen,
                    title = stringResource(R.string.fake_start),
                    subtitle = stringResource(R.string.fake_tile_start_sub),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val p = picked
                        when {
                            p == null -> android.widget.Toast.makeText(ctx, R.string.fake_pick_hint, android.widget.Toast.LENGTH_SHORT).show()
                            !canRun -> requestPerm()
                            !Mock.canMock(ctx) -> guide = true
                            else -> Mock.start(ctx, p.lat, p.lon, speed.toDouble(), jitter.toDouble())
                        }
                    },
                )
            } else {
                ActionTile(
                    icon = GpsIcons.Locate,
                    color = TileBlue,
                    title = stringResource(R.string.fake_go_here),
                    modifier = Modifier.weight(1f),
                    onClick = { push() },
                )
                ActionTile(
                    icon = GpsIcons.Stop,
                    color = TileRed,
                    title = stringResource(R.string.fake_stop),
                    modifier = Modifier.weight(1f),
                    onClick = { Mock.stop(ctx) },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(stringResource(R.string.route_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.route_sub),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (route == null) {
            ActionTile(
                icon = GpsIcons.Plus,
                color = TileViolet,
                title = stringResource(R.string.route_import),
                subtitle = stringResource(R.string.route_import_sub),
                modifier = Modifier.fillMaxWidth(),
                onClick = { importer.launch(arrayOf("*/*")) },
            )
        } else {
            SheetCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(route.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(
                        buildString {
                            append(String.format(Locale.US, "%.2f km", route.total / 1000))
                            if (route.times != null) { append(" · "); append(fmtDur(route.durationMs)) }
                            append(" · "); append(stringResource(R.string.route_points, route.pts.size))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (route.times != null) {
                        GlassChoiceRow(
                            options = listOf(false to stringResource(R.string.route_mode_speed), true to stringResource(R.string.route_mode_time)),
                            selected = routeTimed, onSelect = { routeTimed = it },
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    if (routeTimed && route.times != null) {
                        GlassSliderRow(
                            label = stringResource(R.string.route_mult),
                            value = routeMult, range = 1f..20f,
                            valueText = "×${routeMult.roundToInt()}",
                        ) { v -> routeMult = v.roundToInt().toFloat() }
                    } else {
                        GlassSliderRow(
                            label = stringResource(R.string.fake_speed),
                            value = routeSpeed, range = 1f..120f,
                            valueText = "${routeSpeed.roundToInt()} km/h",
                        ) { v -> routeSpeed = v.roundToInt().toFloat() }
                    }
                    GlassSwitchRow(
                        label = stringResource(R.string.route_loop),
                        hint = stringResource(R.string.route_loop_sub),
                        checked = routeLoop, onChange = { routeLoop = it },
                    )
                    if (rs.on) {
                        Text(
                            if (rs.done) stringResource(R.string.route_done)
                            else stringResource(R.string.route_progress, (rs.progress * 100).roundToInt()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!rs.on) {
                    ActionTile(
                        icon = GpsIcons.Play, color = TileGreen,
                        title = stringResource(R.string.route_start),
                        subtitle = stringResource(R.string.route_start_sub),
                        modifier = Modifier.weight(1f), onClick = { startRoute() },
                    )
                    ActionTile(
                        icon = GpsIcons.Delete, color = TileRed,
                        title = stringResource(R.string.route_remove),
                        modifier = Modifier.weight(1f), onClick = { RouteSim.stop(); RouteSim.route = null },
                    )
                } else {
                    ActionTile(
                        icon = if (rs.paused) GpsIcons.Play else GpsIcons.Pause, color = TileOrange,
                        title = stringResource(if (rs.paused) R.string.route_resume else R.string.route_pause),
                        modifier = Modifier.weight(1f), enabled = !rs.done, onClick = { rs.paused = !rs.paused },
                    )
                    ActionTile(
                        icon = GpsIcons.Stop, color = TileRed,
                        title = stringResource(R.string.route_stop),
                        modifier = Modifier.weight(1f), onClick = { RouteSim.stop() },
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(stringResource(R.string.fake_favs), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.fake_favs_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            androidx.compose.material3.TextButton(onClick = { if (picked != null) addFav = true }) {
                Text(stringResource(R.string.fake_fav_add))
            }
        }
        for (f in favs.toList()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.1f))
                    .clickable { onGo(LL(f.lat, f.lon)) }
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(GpsIcons.Star, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(f.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                    Text(
                        "${fmt(f.lat)}, ${fmt(f.lon)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(
                    Modifier.size(44.dp).clickable {
                        favs.remove(f); FakeFavs.save(ctx, favs.toList())
                    },
                    contentAlignment = Alignment.Center,
                ) { Icon(GpsIcons.Delete, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (guide) {
        TermDialog(
            title = stringResource(R.string.fake_guide_title),
            onDismiss = { guide = false },
            confirmText = stringResource(R.string.fake_guide_open),
            onConfirm = {
                guide = false
                runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            },
        ) { Text(stringResource(R.string.fake_guide_msg), style = MaterialTheme.typography.bodyMedium) }
    }
    if (addFav && picked != null) {
        var name by remember { mutableStateOf("") }
        TermDialog(
            title = stringResource(R.string.fake_fav_add),
            onDismiss = { addFav = false },
            confirmText = stringResource(R.string.common_ok),
            onConfirm = {
                favs.add(Fav(name.trim().ifBlank { "${fmt(picked.lat)}, ${fmt(picked.lon)}" }, picked.lat, picked.lon))
                FakeFavs.save(ctx, favs.toList())
                addFav = false
            },
        ) { GlassTextField(name, { name = it }, Modifier.fillMaxWidth(), stringResource(R.string.fake_fav_name_hint)) }
    }
}

private fun fmt(d: Double) = String.format(Locale.US, "%.5f", d)

private fun fmtDur(ms: Long): String {
    val t = ms / 1000
    val h = t / 3600; val m = (t % 3600) / 60; val sec = t % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec) else String.format(Locale.US, "%d:%02d", m, sec)
}
