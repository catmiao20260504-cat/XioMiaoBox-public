package com.xiomiao.box.gps

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.xiomiao.box.glass.LocalGlassBackdrop
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.lerp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.xiomiao.box.R
import com.xiomiao.box.ui.LocalAppSettings
import com.xiomiao.box.ui.components.GlassCard
import com.xiomiao.box.ui.components.GlassIconButton
import com.xiomiao.box.ui.components.GlassTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs

private fun hasLocPerm(ctx: Context) =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
private suspend fun currentFix(ctx: Context): LL? = withContext(Dispatchers.Main) {
    val lm = ctx.getSystemService(LocationManager::class.java)
    fun last(): Location? = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
    val p = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
    val fresh = if (p == null) null else withTimeoutOrNull(6000) {
        suspendCancellableCoroutine<Location?> { c ->
            val cs = CancellationSignal()
            c.invokeOnCancellation { cs.cancel() }
            runCatching { lm.getCurrentLocation(p, cs, ctx.mainExecutor) { c.resume(it) } }
                .onFailure { if (c.isActive) c.resume(null) }
        }
    }
    (fresh ?: last())?.let { LL(it.latitude, it.longitude) }
}

private fun fmtKm(m: Double) = if (m >= 1000) String.format(Locale.US, "%.2f km", m / 1000) else "${m.toInt()} m"

@Composable
fun GpsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val s = LocalAppSettings.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var perm by remember { mutableStateOf(hasLocPerm(ctx)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        perm = hasLocPerm(ctx)
    }
    val askPerm = {
        launcher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.POST_NOTIFICATIONS,
            ),
        )
    }

    val cam = remember { MapCam() }
    val backdrop = LocalGlassBackdrop.current
    val savedCam = remember { GpsSnap.loadCam(ctx) }
    var snapshot by remember { mutableStateOf(GpsSnap.bitmap) }
    var mapAllowed by remember { mutableStateOf(false) }
    var coverGone by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (snapshot == null) snapshot = withContext(Dispatchers.IO) { GpsSnap.loadBitmap(ctx) }

        snapshotFlow {
            val p = backdrop?.posState?.floatValue ?: 1f
            p >= 0.999f && abs(p - p.roundToInt()) < 0.002f
        }.first { it }
        delay(80)
        mapAllowed = true
        delay(550)
        coverGone = true
    }
    fun leave() {
        if (leaving) return
        leaving = true
        cam.map?.let { GpsSnap.capture(ctx, it); snapshot = GpsSnap.bitmap }
        scope.launch { delay(40); onBack() }
    }
    var picked by remember { mutableStateOf<LL?>(null) }
    var viewing by remember { mutableStateOf<Track?>(null) }
    var viewPoints by remember { mutableStateOf<List<LL>>(emptyList()) }
    var bottomPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) { if (!perm) askPerm() }
    LaunchedEffect(perm, mapAllowed) {
        if (perm && mapAllowed && savedCam == null) {
            val f = currentFix(ctx) ?: return@LaunchedEffect
            cam.goTo(f.lat, f.lon, 16.0, bottomPx)
        }
    }

    LaunchedEffect(viewing?.id) {
        val t = viewing
        if (t == null) { viewPoints = emptyList(); return@LaunchedEffect }
        val pts = withContext(Dispatchers.IO) { TrackStore.readPoints(ctx, t.id).map { LL(it.lat, it.lon) } }
        viewPoints = pts
        cam.fit(pts, bottomPx)
    }

    val live = RecorderState.points.toList()
    LaunchedEffect(live.size) {
        if (RecorderState.status == RecStatus.Recording) live.lastOrNull()?.let { cam.moveTo(it.lat, it.lon) }
    }

    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searchBusy by remember { mutableStateOf(false) }
    var searchMsg by remember { mutableStateOf<String?>(null) }
    fun runSearch() {
        val q = query.trim()
        if (q.isEmpty()) return
        scope.launch {
            searchBusy = true; searchMsg = null
            val r = Geocoder.search(q, cam.centerLat, cam.centerLon)
            results = r
            searchMsg = if (r.isEmpty()) ctx.getString(R.string.gps_search_none) else null
            searchBusy = false
        }
    }
    fun closeSearch() { searching = false; results = emptyList(); searchMsg = null }

    BackHandler(enabled = searching) { closeSearch() }
    BackHandler(enabled = !searching) { leave() }

    val pager = rememberPagerState { 2 }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val topBar = with(density) { WindowInsets.statusBars.getTop(density).toDp() } + 64.dp
        val navPx = WindowInsets.navigationBars.getBottom(density).toFloat()
        val collapsedPx = with(density) { 88.dp.toPx() } + navPx
        val midPx = with(density) { (maxHeight * 0.5f).toPx() }
        val fullPx = with(density) { (maxHeight - topBar).toPx() }
        val anchors = listOf(collapsedPx, midPx, fullPx)
        val panel = remember { Animatable(midPx) }
        LaunchedEffect(midPx) { bottomPx = midPx }

        fun goto(target: Float, velocityY: Float = 0f) {
            scope.launch {
                panel.animateTo(target, spring(dampingRatio = 0.68f, stiffness = 260f, visibilityThreshold = 0.5f))
                bottomPx = target.coerceAtMost(midPx)
            }
        }
        fun settle(velocityY: Float) {

            val projected = panel.value - velocityY * 0.22f
            goto(anchors.minByOrNull { abs(it - projected) } ?: midPx)
        }

        if (mapAllowed && !leaving) {
            XMap(
                cam = cam,
                myLocation = perm,
                lines = buildList {
                    if (viewPoints.size >= 2) add(MapLine(viewPoints, Color(0xFF2F80ED)))
                    if (live.size >= 2) add(MapLine(live, Color(0xFFFF7A1A)))
                    RouteSim.route?.let { add(MapLine(it.pts, Color(0xFF30B94D))) }
                },
                marker = if (RouteSim.on) LL(MockState.curLat, MockState.curLon) else picked,
                initial = savedCam,
                modifier = Modifier.fillMaxSize(),
                onMapClick = { if (pager.currentPage == 1 && !searching) picked = it },
            )
        }

        val coverAlpha by animateFloatAsState(if (coverGone && !leaving) 0f else 1f, tween(if (leaving) 0 else 300), label = "cover")
        if (coverAlpha > 0.01f) {
            Box(Modifier.fillMaxSize().alpha(coverAlpha).background(Color(0xFFF2EFE9))) {
                val bmp = snapshot
                if (bmp != null) {
                    Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Text(
                        stringResource(R.string.gps_map_loading),
                        Modifier.align(Alignment.Center),
                        color = Color(0x99000000),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        val panelDp = with(density) { panel.value.coerceIn(collapsedPx * 0.85f, fullPx * 1.03f).toDp() }
        GlassCard(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(panelDp).padding(horizontal = 6.dp),
            cornerRadius = 36.dp,
        ) {
            Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { dy ->
                                scope.launch { panel.snapTo((panel.value - dy).coerceIn(collapsedPx * 0.85f, fullPx * 1.03f)) }
                            },
                            onDragStopped = { v -> settle(v) },
                        )
                        .clickable(
                            indication = null,
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        ) { if (panel.value < midPx - 4f) goto(midPx) }
                        .padding(top = 8.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.width(44.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.5f)),
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val page = pager.currentPage
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(if (page == 0) R.string.gps_tab_logger else R.string.gps_tab_fake),
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                if (page == 0) when (RecorderState.status) {
                                    RecStatus.Idle -> stringResource(R.string.gps_sub_idle)
                                    RecStatus.Recording -> stringResource(R.string.gps_sub_rec, fmtKm(RecorderState.distance))
                                    RecStatus.Paused -> stringResource(R.string.gps_sub_paused, fmtKm(RecorderState.distance))
                                } else if (RouteSim.on) stringResource(R.string.fake_sub_route, (RouteSim.progress * 100).toInt())
                                else if (MockState.active) stringResource(
                                    R.string.fake_sub_on,
                                    String.format(Locale.US, "%.5f", MockState.targetLat),
                                    String.format(Locale.US, "%.5f", MockState.targetLon),
                                ) else stringResource(R.string.fake_sub_off),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Row(Modifier.padding(end = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (i in 0..1) {
                                Box(
                                    Modifier
                                        .size(if (page == i) 10.dp else 8.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = if (page == i) 0.95f else 0.35f))
                                        .clickable { scope.launch { pager.animateScrollToPage(i) } },
                                )
                            }
                        }
                        if (panel.value > collapsedPx + 8f) {
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f))
                                    .clickable { goto(collapsedPx) },
                                contentAlignment = Alignment.Center,
                            ) { Icon(GpsIcons.Close, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
                        }
                    }
                }
                val fadePx = with(density) { 70.dp.toPx() }
                HorizontalPager(
                    pager,
                    Modifier.weight(1f).fillMaxWidth().graphicsLayer {
                        alpha = ((panel.value - collapsedPx) / fadePx).coerceIn(0f, 1f)
                    },
                ) { page ->
                    if (page == 0) {
                        LoggerPanel(
                            precision = s.gpsPrecision,
                            viewing = viewing,
                            onView = { viewing = it },
                            onRecorded = {},
                            canRecord = perm,
                            requestPerm = askPerm,
                        )
                    } else {
                        FakePanel(
                            picked = picked,
                            onGo = { p ->
                                picked = p
                                cam.goTo(p.lat, p.lon, 16.0, bottomPx)
                            },
                            canRun = perm,
                            requestPerm = askPerm,
                            onRouteLoaded = { cam.fit(it, bottomPx) },
                        )
                    }
                }
            }
        }

        val nearMid = (1f - abs(panel.value - midPx) / with(density) { 48.dp.toPx() }).coerceIn(0f, 1f)
        if (nearMid > 0.01f) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = panelDp + 10.dp)
                    .alpha(nearMid),
            ) {
                GlassIconButton(GpsIcons.Locate, stringResource(R.string.gps_locate), {
                    if (!perm) askPerm() else scope.launch {
                        currentFix(ctx)?.let { cam.goTo(it.lat, it.lon, 16.0, bottomPx) }
                    }
                })
            }
        }

        val expand by animateFloatAsState(if (searching) 1f else 0f, spring(dampingRatio = 0.82f, stiffness = 380f), label = "search")
        val focus = remember { FocusRequester() }
        LaunchedEffect(searching) { if (searching) { delay(220); runCatching { focus.requestFocus() } } }
        Column(Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val full = maxWidth - 52.dp
                GlassIconButton(GpsIcons.Back, stringResource(R.string.common_back), { if (searching) closeSearch() else leave() })
                GlassCard(
                    Modifier.align(Alignment.TopEnd).width(lerp(44.dp, full, expand.coerceIn(0f, 1f))),
                    cornerRadius = 22.dp,
                ) {
                    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (expand > 0.05f) {
                            GlassTextField(
                                value = query,
                                onValueChange = { query = it },
                                placeholder = stringResource(R.string.gps_search_hint),
                                imeAction = ImeAction.Search,
                                onImeAction = { runSearch() },
                                modifier = Modifier.weight(1f).alpha(expand.coerceIn(0f, 1f)).focusRequester(focus),
                                filled = false,
                            )
                        } else {
                            Box(Modifier.weight(1f))
                        }
                        CapIcon(GpsIcons.Search) { if (searching) runSearch() else searching = true }
                    }
                }
            }
            if (searching && (results.isNotEmpty() || searchBusy || searchMsg != null)) {
                GlassCard(Modifier.fillMaxWidth().padding(top = 8.dp), cornerRadius = 24.dp) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        if (searchBusy) Text(stringResource(R.string.gps_searching), Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
                        searchMsg?.let { Text(it, Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium) }
                        for (p in results.take(6)) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        picked = LL(p.lat, p.lon)
                                        closeSearch()
                                        cam.goTo(p.lat, p.lon, 16.0, bottomPx)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                            ) {
                                Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                                if (p.sub.isNotBlank()) Text(
                                    p.sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}
