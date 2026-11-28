package com.xiomiao.box.image

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

object ImageIcons {
    private fun line(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = PathParser().parsePathString(path).toNodes(),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()

    val Image by lazy { line("ImgImage", "M6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z M9 10a1.5 1.5 0 1 0 0-3 1.5 1.5 0 0 0 0 3z M4 17l5-5 4 4 3-3 4 4") }

    val Compress by lazy { line("ImgCompress", "M4 4l6 6 M10 5v5H5 M20 4l-6 6 M14 5v5h5 M4 20l6-6 M10 19v-5H5 M20 20l-6-6 M14 19v-5h5") }

    val Convert by lazy { line("ImgConvert", "M4 8h14 M14 4l4 4-4 4 M20 16H6 M10 12l-4 4 4 4") }

    val Film by lazy { line("ImgFilm", "M4 5h16v14H4z M8 5v14 M16 5v14 M4 9h4 M4 15h4 M16 9h4 M16 15h4") }

    val Info by lazy { line("ImgInfo", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z M12 11v6 M12 7.5v.5") }
    val Download by lazy { line("ImgDownload", "M12 4v11 M7 11l5 5 5-5 M5 20h14") }
}
