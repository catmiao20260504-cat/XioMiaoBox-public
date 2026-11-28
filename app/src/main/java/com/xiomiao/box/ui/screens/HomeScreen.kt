package com.xiomiao.box.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xiomiao.box.R
import com.xiomiao.box.tools.ToolDef
import com.xiomiao.box.tools.ToolRegistry
import com.xiomiao.box.ui.components.GlassCard
import com.xiomiao.box.ui.components.GlassIconButton
import com.xiomiao.box.ui.components.PageHeader

@Composable
fun HomeScreen(
    onOpenTool: (ToolDef) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val tools = ToolRegistry.tools
    val resources = LocalContext.current.resources
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp

    Column(Modifier.fillMaxSize()) {
        PageHeader(
            title = stringResource(R.string.app_name),
            subtitle = if (tools.isEmpty()) {
                stringResource(R.string.home_subtitle_empty)
            } else {
                tools.joinToString("、") { resources.getString(it.titleRes) }
            },
        ) {
            GlassIconButton(Icons.Filled.Settings, stringResource(R.string.settings_title), onOpenSettings)
        }

        if (tools.isEmpty()) {
            EmptyState(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomInset,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(tools, key = { it.id }) { tool ->
                    ToolTile(tool, onClick = { onOpenTool(tool) })
                }
            }
        }
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth(), cornerRadius = 28.dp) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.home_empty_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.home_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ToolTile(tool: ToolDef, onClick: () -> Unit) {
    GlassCard(
        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
        cornerRadius = 28.dp,
        onClick = onClick,
    ) {
        Column(
            Modifier.fillMaxSize().padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(tool.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(tool.titleRes),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(tool.subtitleRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
