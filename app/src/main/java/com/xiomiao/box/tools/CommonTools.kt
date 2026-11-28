package com.xiomiao.box.tools

import android.os.Build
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xiomiao.box.R
import com.xiomiao.box.ui.components.GlassCard

@Composable
fun DeviceInfoTool() {
    val cfg = LocalConfiguration.current
    val density = LocalDensity.current
    val rows = listOf(
        stringResource(R.string.info_device) to "${Build.MANUFACTURER} ${Build.MODEL}",
        stringResource(R.string.info_android) to
            stringResource(R.string.info_android_value, Build.VERSION.RELEASE, Build.VERSION.SDK_INT),
        stringResource(R.string.info_screen) to
            stringResource(R.string.info_screen_value, cfg.screenWidthDp, cfg.screenHeightDp),
        stringResource(R.string.info_density) to
            stringResource(R.string.info_density_value, density.density, density.fontScale),
        stringResource(R.string.info_cpu) to Build.SUPPORTED_ABIS.joinToString(),
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((k, v) in rows) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(k, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(v)
                    }
                }
            }
        }
    }
}
