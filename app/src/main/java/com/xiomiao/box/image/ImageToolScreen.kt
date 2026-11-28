package com.xiomiao.box.image

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xiomiao.box.R
import com.xiomiao.box.gps.ActionTile
import com.xiomiao.box.gps.GpsIcons
import com.xiomiao.box.gps.TileBlue
import com.xiomiao.box.gps.TileGreen
import com.xiomiao.box.gps.TileOrange
import com.xiomiao.box.gps.TileViolet
import com.xiomiao.box.ui.components.GlassCard
import com.xiomiao.box.ui.components.GlassIconButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Route { Home, Compress, Convert, Exif, Gif }

@Composable
fun ImageToolScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var img by remember { mutableStateOf<LoadedImage?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var route by remember { mutableStateOf(Route.Home) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            loading = true; failed = false
            scope.launch {
                val r = withContext(Dispatchers.IO) { ImageIo.load(ctx, uri) }
                loading = false
                if (r == null) failed = true else { img = r; route = Route.Home }
            }
        }
    }
    fun pick() = picker.launch(arrayOf("image/*"))

    BackHandler { if (route != Route.Home) route = Route.Home else onBack() }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(GpsIcons.Back, stringResource(R.string.common_back), { if (route != Route.Home) route = Route.Home else onBack() })
            Text(
                stringResource(
                    when (route) {
                        Route.Home -> R.string.tool_image_title
                        Route.Compress -> R.string.img_compress
                        Route.Convert -> R.string.img_convert
                        Route.Exif -> R.string.exif_title
                        Route.Gif -> R.string.gif_title
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 14.dp),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(
                targetState = route,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                label = "imgroute",
            ) { r ->
                val cur = img
                when {
                    r == Route.Compress && cur != null -> CompressPage(cur)
                    r == Route.Convert && cur != null -> ConvertPage(cur)
                    r == Route.Exif && cur != null -> ExifPage(cur)
                    r == Route.Gif && cur != null -> GifPage(cur)
                    cur == null -> PickCard(loading, failed, ::pick)
                    else -> ImageHome(cur, ::pick) { route = it }
                }
            }
        }
    }
}

@Composable
private fun PickCard(loading: Boolean, failed: Boolean, onPick: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        GlassCard(Modifier.fillMaxWidth().height(260.dp), cornerRadius = 36.dp, onClick = { if (!loading) onPick() }) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(ImageIcons.Image, null, tint = Color.White, modifier = Modifier.size(56.dp))
                Text(
                    stringResource(if (loading) R.string.img_working else R.string.img_pick_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 14.dp),
                )
                Text(
                    stringResource(if (failed) R.string.img_load_failed else R.string.img_pick_sub),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ImageHome(img: LoadedImage, onPick: () -> Unit, go: (Route) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        GlassCard(Modifier.fillMaxWidth(), cornerRadius = 28.dp) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Image(
                    img.preview.asImageBitmap(), null,
                    Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(20.dp)),
                    contentScale = ContentScale.Crop,
                )
                Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(img.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(
                            buildString {
                                append("${img.origW}×${img.origH}")
                                if (img.bytes > 0) { append(" · "); append(ImageIo.humanSize(img.bytes)) }
                                append(" · "); append(img.srcLabel)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onPick) { Text(stringResource(R.string.img_change)) }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionTile(
                icon = ImageIcons.Compress, color = TileBlue,
                title = stringResource(R.string.img_compress), subtitle = stringResource(R.string.img_compress_sub),
                modifier = Modifier.weight(1f), glass = true, onClick = { go(Route.Compress) },
            )
            ActionTile(
                icon = ImageIcons.Convert, color = TileGreen,
                title = stringResource(R.string.img_convert), subtitle = stringResource(R.string.img_convert_sub),
                modifier = Modifier.weight(1f), glass = true, onClick = { go(Route.Convert) },
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionTile(
                icon = ImageIcons.Info, color = TileOrange,
                title = stringResource(R.string.exif_title), subtitle = stringResource(R.string.exif_title_sub),
                modifier = Modifier.weight(1f), glass = true, onClick = { go(Route.Exif) },
            )
            ActionTile(
                icon = ImageIcons.Film, color = TileViolet,
                title = stringResource(R.string.gif_title), subtitle = stringResource(R.string.gif_sub),
                modifier = Modifier.weight(1f), glass = true, onClick = { go(Route.Gif) },
            )
        }
    }
}
