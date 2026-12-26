// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Gallery's own icons, drawn for this app with one line width. */
object Glyphs {
    val Photo = glyph("M7 4h10a4 4 0 0 1 4 4v8a4 4 0 0 1 -4 4h-10a4 4 0 0 1 -4 -4v-8a4 4 0 0 1 4 -4zM4 17l5-5 4 4 3-3 4 4")
    val Video = glyph("M7 4.5h10a4 4 0 0 1 4 4v7a4 4 0 0 1 -4 4h-10a4 4 0 0 1 -4 -4v-7a4 4 0 0 1 4 -4z", "M10 9v6l5-3z")
    val Album = glyph("M6.5 8h7a3.5 3.5 0 0 1 3.5 3.5v6a3.5 3.5 0 0 1 -3.5 3.5h-7a3.5 3.5 0 0 1 -3.5 -3.5v-6a3.5 3.5 0 0 1 3.5 -3.5zM8 4h9a4 4 0 0 1 4 4v9")
    val Trash = glyph("M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13")
    val Glass = glyph("M4 11a7 7 0 1 0 14 0a7 7 0 1 0 -14 0zM16.5 16.5L21 21")
    val Set = glyph("M4 7h9M19 7h1M4 17h1M11 17h9M13 7a3 3 0 1 0 6 0a3 3 0 1 0 -6 0zM5 17a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z")
    val Back = glyph("M20 12H4M11 5l-7 7 7 7")
    val Close = glyph("M6 6l12 12M18 6L6 18")
    val Next = glyph("M9 5l7 7-7 7")
    val Check = glyph("M5 12.5l4.5 4.5L19 7.5")
    val Share = glyph("M12 15V4M7.5 8L12 3.5 16.5 8M5 13v4a3 3 0 0 0 3 3h8a3 3 0 0 0 3-3v-4")
    val Move = glyph("M3 8a3 3 0 0 1 3-3h3l2.5 3H18a3 3 0 0 1 3 3v5a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3zM9 13.5h6M12.5 11l2.5 2.5-2.5 2.5")
    val Plus = glyph("M6.5 8h7a3.5 3.5 0 0 1 3.5 3.5v6a3.5 3.5 0 0 1 -3.5 3.5h-7a3.5 3.5 0 0 1 -3.5 -3.5v-6a3.5 3.5 0 0 1 3.5 -3.5zM10 11.5v6M7 14.5h6M8 4h9a4 4 0 0 1 4 4v9")
    val Sun = glyph("M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0zM12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6l1.4 1.4M17 17l1.4 1.4M5.6 18.4L7 17M17 7l1.4-1.4")
    val Lock = glyph("M8 11h8a3 3 0 0 1 3 3v3.5a3 3 0 0 1 -3 3h-8a3 3 0 0 1 -3 -3v-3.5a3 3 0 0 1 3 -3zM8 11V8a4 4 0 0 1 8 0v3")
    val Spark = glyph("M12 4l1.9 5.1L19 11l-5.1 1.9L12 18l-1.9-5.1L5 11l5.1-1.9z")
    val Tip = glyph("M9 18h6M10 21h4M8 14.5a6 6 0 1 1 8 0c-.8.7-1 1.5-1 2.5H9c0-1-.2-1.8-1-2.5z")
    val File = glyph("M7 3h7l5 5v10a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3zM14 3v5h5")
    val Help = glyph("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0zM9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.7.3-1 .8-1 1.7M12 16.8v.1")
    val Info = glyph("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0zM12 11v5.5M12 7.7v.1")
    val Bug = glyph("M12 8h0a4.5 4.5 0 0 1 4.5 4.5v3a4.5 4.5 0 0 1 -4.5 4.5h0a4.5 4.5 0 0 1 -4.5 -4.5v-3a4.5 4.5 0 0 1 4.5 -4.5zM9 8a3 3 0 0 1 6 0M12 12v8M3.5 13h4M16.5 13h4M5 7l2.7 2.5M19 7l-2.7 2.5M5 20l2.9-2.5M19 20l-2.9-2.5")
    val Phone = glyph("M9 2.5h6a3 3 0 0 1 3 3v13a3 3 0 0 1 -3 3h-6a3 3 0 0 1 -3 -3v-13a3 3 0 0 1 3 -3zM10.5 18.5h3")
    val Play = glyph("", "M8 5v14l11-7z")
    val Pause = glyph("M8 5v14M16 5v14", width = 4f)
    val Sound = glyph("M4 10v4h3.5L12 18V6L7.5 10zM15.5 9a4 4 0 0 1 0 6M18 6.5a8 8 0 0 1 0 11")
    val Fback = glyph("M16 6l-8 6 8 6zM5 6v12")
    val Ffwd = glyph("M8 6l8 6-8 6zM19 6v12")
    val Frame = glyph("M4 8V6a2 2 0 0 1 2-2h2M16 4h2a2 2 0 0 1 2 2v2M20 16v2a2 2 0 0 1-2 2h-2M8 20H6a2 2 0 0 1-2-2v-2M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z")
    val Fit = glyph("M4 9V4h5M20 15v5h-5M4 4l6 6M20 20l-6-6")
    val Wand = glyph("M5 19L15 9M14 4v3M19 9h-3M18 5l-1.5 1.5M8 5v2M7 6h2")
    val Github = glyph("M9 19c-4 1.3-4-2-6-2.5M15 21v-3.5c0-1 .1-1.4-.5-2 2.8-.3 5.5-1.4 5.5-6a4.6 4.6 0 0 0-1.3-3.2 4.2 4.2 0 0 0-.1-3.2s-1-.3-3.5 1.3a12 12 0 0 0-6.2 0C6.5 2.8 5.4 3.1 5.4 3.1a4.2 4.2 0 0 0-.1 3.2A4.6 4.6 0 0 0 4 9.5c0 4.6 2.7 5.7 5.5 6-.6.6-.6 1.2-.5 2V21")
    val Heart = glyph("M12 20s-8-4.8-8-10.6A4.4 4.4 0 0 1 12 7a4.4 4.4 0 0 1 8 2.4C20 15.2 12 20 12 20z")
    val Pin = glyph("M9 3.5h6l-.8 6 3.3 3.5h-11L9.8 9.5zM12 13v7.5")
    val Pen = glyph("M5 19l1-4L16.5 4.5a2 2 0 0 1 3 3L9 18z")
    val Box = glyph("M4.5 9.5v7a3 3 0 0 0 3 3h9a3 3 0 0 0 3-3v-7M5 4.5h14a1.5 1.5 0 0 1 1.5 1.5v2a1.5 1.5 0 0 1 -1.5 1.5h-14a1.5 1.5 0 0 1 -1.5 -1.5v-2a1.5 1.5 0 0 1 1.5 -1.5zM10 13h4")
    val Unbox = glyph("M4.5 9.5v7a3 3 0 0 0 3 3h9a3 3 0 0 0 3-3v-7M5 4.5h14a1.5 1.5 0 0 1 1.5 1.5v2a1.5 1.5 0 0 1 -1.5 1.5h-14a1.5 1.5 0 0 1 -1.5 -1.5v-2a1.5 1.5 0 0 1 1.5 -1.5zM12 17v-4.5M9.8 14.5L12 12.3l2.2 2.2")
    val Pick = glyph("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0zM8.3 12.3l2.6 2.6 4.9-5.2")
    val Drag = glyph("M7 9l5-5 5 5M7 15l5 5 5-5")
    val Restore = glyph("M4 9h10a5.5 5.5 0 0 1 0 11H9M8 4.5L3.5 9 8 13.5")
    val HeartFull = glyph("", "M12 20s-8-4.8-8-10.6A4.4 4.4 0 0 1 12 7a4.4 4.4 0 0 1 8 2.4C20 15.2 12 20 12 20z")

    private fun glyph(line: String, fill: String = "", width: Float = 1.8f): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            if (fill.isNotEmpty()) addPath(PathParser().parsePathString(fill).toNodes(), fill = SolidColor(Color.Black))
            if (line.isNotEmpty()) addPath(
                PathParser().parsePathString(line).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
}
