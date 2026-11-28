package com.xiomiao.box.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xiomiao.box.R
import com.xiomiao.box.ui.components.GlassCard

private class Lib(val name: String, val license: String, val useRes: Int)

private val libs = listOf(
    Lib("Termux terminal-view / terminal-emulator", "Apache-2.0", R.string.lic_use_term),
    Lib("osmdroid", "Apache-2.0", R.string.lic_use_map),
    Lib("OpenStreetMap", "ODbL", R.string.lic_use_osm),
    Lib("Photon (komoot)", "Apache-2.0", R.string.lic_use_search),
    Lib("Inter", "SIL OFL 1.1", R.string.lic_use_font),
    Lib("Apache Commons Compress", "Apache-2.0", R.string.lic_use_archive),
    Lib("XZ for Java", "0BSD", R.string.lic_use_archive),
    Lib("AndroidX, Jetpack Compose", "Apache-2.0", R.string.lic_use_androidx),
    Lib("proot", "GPL-2.0+", R.string.lic_use_proot),
    Lib("Alpine Linux", "MIT, GPL, …", R.string.lic_use_alpine),
)

@Composable
fun LicensesTool() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (l in libs) {
            GlassCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(l.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        l.license + " · " + stringResource(l.useRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
