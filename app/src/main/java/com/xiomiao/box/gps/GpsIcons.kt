package com.xiomiao.box.gps

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

object GpsIcons {
    private fun line(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = PathParser().parsePathString(path).toNodes(),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()

    val Pin by lazy { line("GpsPin", "M12 21C12 21 5 14.6 5 9.5a7 7 0 0 1 14 0C19 14.6 12 21 12 21z M12 7.2a2.4 2.4 0 1 0 0 4.8 2.4 2.4 0 0 0 0-4.8z") }
    val Search by lazy { line("GpsSearch", "M10.5 4a6.5 6.5 0 1 0 0 13 6.5 6.5 0 0 0 0-13z M15.3 15.3L20 20") }
    val Back by lazy { line("GpsBack", "M19 12H5 M11 6l-6 6 6 6") }
    val Close by lazy { line("GpsClose", "M6 6l12 12 M18 6L6 18") }

    val Locate by lazy { line("GpsLocate", "M20 4L4 11l7 2 2 7z") }
    val Play by lazy { line("GpsPlay", "M8 5l11 7-11 7z") }
    val Pause by lazy { line("GpsPause", "M9 5v14 M15 5v14") }
    val Stop by lazy { line("GpsStop", "M7 7h10v10H7z") }
    val Delete by lazy { line("GpsDelete", "M4 7h16 M9 7V4h6v3 M6 7l1 13h10l1-13") }
    val Share by lazy { line("GpsShare", "M12 15V4 M8 8l4-4 4 4 M5 13v6h14v-6") }
    val Star by lazy { line("GpsStar", "M12 3l2.7 5.8 6.3.7-4.7 4.3 1.3 6.2L12 16.9 6.4 20l1.3-6.2L3 9.5l6.3-.7z") }
    val List by lazy { line("GpsList", "M5 6h14 M5 12h14 M5 18h14") }
    val Plus by lazy { line("GpsPlus", "M12 5v14 M5 12h14") }
}
