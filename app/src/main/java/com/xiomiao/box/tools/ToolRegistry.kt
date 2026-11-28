package com.xiomiao.box.tools

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Info
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.xiomiao.box.R
import com.xiomiao.box.gps.GpsIcons
import com.xiomiao.box.gps.GpsScreen
import com.xiomiao.box.image.ImageIcons
import com.xiomiao.box.image.ImageToolScreen
import com.xiomiao.box.terminal.TermIcons
import com.xiomiao.box.terminal.TerminalScreen

data class ToolDef(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val icon: ImageVector,
    val content: @Composable () -> Unit,

    val custom: (@Composable (onBack: () -> Unit) -> Unit)? = null,

    val swipeBack: Boolean = true,
)

object ToolRegistry {

    val tools: List<ToolDef> = listOf(
        ToolDef(
            id = "terminal",
            titleRes = R.string.tool_terminal_title,
            subtitleRes = R.string.tool_terminal_subtitle,
            icon = TermIcons.Terminal,
            content = {},
            custom = { onBack -> TerminalScreen(onBack) },
            swipeBack = false,
        ),
        ToolDef(
            id = "gps",
            titleRes = R.string.tool_gps_title,
            subtitleRes = R.string.tool_gps_subtitle,
            icon = GpsIcons.Pin,
            content = {},
            custom = { onBack -> GpsScreen(onBack) },
            swipeBack = false,
        ),
        ToolDef(
            id = "image",
            titleRes = R.string.tool_image_title,
            subtitleRes = R.string.tool_image_subtitle,
            icon = ImageIcons.Image,
            content = {},
            custom = { onBack -> ImageToolScreen(onBack) },
            swipeBack = false,
        ),
    )

    val settingsPages: List<ToolDef> = listOf(
        ToolDef(
            id = "glass_tuner",
            titleRes = R.string.page_glass_tuner_title,
            subtitleRes = R.string.page_glass_tuner_subtitle,
            icon = Icons.Filled.Build,
            content = { GlassTunerTool() },
        ),
        ToolDef(
            id = "device_info",
            titleRes = R.string.page_device_info_title,
            subtitleRes = R.string.page_device_info_subtitle,
            icon = Icons.Filled.Info,
            content = { DeviceInfoTool() },
        ),
        ToolDef(
            id = "licenses",
            titleRes = R.string.page_licenses_title,
            subtitleRes = R.string.page_licenses_subtitle,
            icon = Icons.Filled.Info,
            content = { LicensesTool() },
        ),
    )

    fun byId(id: String): ToolDef? = (tools + settingsPages).firstOrNull { it.id == id }
}
