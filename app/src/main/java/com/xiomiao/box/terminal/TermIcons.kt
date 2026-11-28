package com.xiomiao.box.terminal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

object TermIcons {
    private fun icon(name: String, path: String, evenOdd: Boolean = false): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = PathParser().parsePathString(path).toNodes(),
            fill = SolidColor(Color.Black),
            pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
        ).build()

    val Menu: ImageVector by lazy {
        icon("TermMenu", "M4 5h16v2H4z M9.33 11H20v2H9.33z M14.67 17H20v2h-5.33z")
    }

    val Terminal: ImageVector by lazy {
        icon(
            "TermTerminal",
            "M4 4h16a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z " +
                "M4 6h16v12H4z " +
                "M6.6 8.6L7.8 7.4L12.4 12L7.8 16.6L6.6 15.4L10 12z " +
                "M13 15h5v1.4h-5z",
            evenOdd = true,
        )
    }

    val Folder: ImageVector by lazy {
        icon("TermFolder", "M10 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2h-8l-2-2z")
    }

    val File: ImageVector by lazy {
        icon("TermFile", "M6 2c-1.1 0-1.99.9-1.99 2L4 20c0 1.1.89 2 1.99 2H18c1.1 0 2-.9 2-2V8l-6-6H6zm7 7V3.5L18.5 9H13z")
    }
}
