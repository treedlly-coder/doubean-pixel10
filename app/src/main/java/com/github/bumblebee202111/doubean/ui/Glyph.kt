package com.github.bumblebee202111.doubean.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Local 24-unit symbols. Parse each path once, only if that symbol is used. */
internal object Glyph {
    private fun symbol(name: String, data: String, filled: Boolean = false, mirror: Boolean = false) = lazy {
        val ink = SolidColor(Color.Black)
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror)
            .addPath(
                pathData = PathParser().parsePathString(data).toNodes(),
                pathFillType = PathFillType.EvenOdd,
                fill = if (filled) ink else null,
                stroke = if (filled) null else ink,
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
            ).build()
    }

    private const val circle = "M12 2.3a9.7 9.7 0 1 0 0 19.4a9.7 9.7 0 1 0 0 -19.4Z"
    private const val star = "M12 2L15 8.45L22 9.4L16.85 14.3L18.17 21.4L12 17.91L5.83 21.4L7.15 14.3L2 9.4L9 8.45Z"
    val Star by symbol("Star", star, filled = true)
    val StarBorder by symbol("StarBorder", star)
    val Explore by symbol("Explore", circle + "M17 7L13.9 13.9L7 17L10.1 10.1ZM12 12h0.01")
    val Person by symbol("Person", "M12 3a4 4 0 1 0 0 8a4 4 0 1 0 0 -8ZM4 20c0 -4.1 3.8 -6 8 -6s8 1.9 8 6q0 1 -1 1H5q-1 0 -1 -1Z")
    val Search by symbol("Search", "M10.3 3a7.3 7.3 0 1 0 0 14.6a7.3 7.3 0 1 0 0 -14.6M15.6 15.6L21 21")
    val Tune by symbol("Tune", "M3 7h4m5 0h9M3 17h9m5 0h4M9.5 4.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5M14.5 14.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5")
    val BookmarkBorder by symbol("Bookmark", "M5.5 21V5q0 -2 2 -2h9q2 0 2 2v16L12 16.6Z")
    val Close by symbol("Close", "M5.5 5.5l13 13M18.5 5.5l-13 13")
    val ArrowBack by symbol("Back", "M20 12H4m7 -7l-7 7l7 7", mirror = true)
    val ArrowForward by symbol("Forward", "M4 12h16m-7 -7l7 7l-7 7", mirror = true)
    val ChevronRight by symbol("Next", "M9 5.5l6.5 6.5L9 18.5", mirror = true)
    val ExpandMore by symbol("Expand", "M5.5 9l6.5 6.5L18.5 9")
    val ExpandLess by symbol("Collapse", "M5.5 15l6.5 -6.5L18.5 15")
    val OpenInNew by symbol("Open", "M10 4H5Q3 4 3 6V19Q3 21 5 21H18Q20 21 20 19V14M14 3H21V10M21 3L10 14", mirror = true)
    val Refresh by symbol("Refresh", "M20 9a8.4 8.4 0 1 0 0 6M20 4v5h-5")
    val Share by symbol("Share", "M6 9.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5M18 2.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5M18 16.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0 -5M8.2 10.7l7.6 -4.4M8.2 13.3l7.6 4.4")
    val Lock by symbol("Lock", "M6 10H18Q20 10 20 12V19Q20 21 18 21H6Q4 21 4 19V12Q4 10 6 10ZM8 10V7a4 4 0 0 1 8 0v3M12 15v2")
    val Info by symbol("Info", circle + "M12 11v5.7M12 7.4v.2")
    val Verified by symbol("Verified", "M12 2l3 2 3.7 .3L20 8l2 4 -2 4 -1.3 3.7L15 20l-3 2 -3 -2 -3.7 -.3L4 16l-2 -4 2 -4 1.3 -3.7L9 4ZM7.8 12l2.8 2.8 5.6 -5.6")
    val Settings by symbol("Settings", "M10 2h4l.7 2.7 2 .9 2.5 -1.1 2.1 3.6 -2 2.1v3.6l2 2.1 -2.1 3.6 -2.5 -1.1 -2 .9L14 22h-4l-.7 -2.7 -2 -.9 -2.5 1.1 -2.1 -3.6 2 -2.1v-3.6l-2 -2.1 2.1 -3.6 2.5 1.1 2 -.9ZM12 8.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0 -7")
    val EmojiEvents by symbol("Award", "M6 3H18V9a6 6 0 0 1 -12 0ZM6 5H2v2q0 5 5 5M18 5h4v2q0 5 -5 5M12 15v5M8 21h8")
    val Movie by symbol("Movie", "M3 4h18v14q0 2 -2 2H5q-2 0 -2 -2ZM3 9h18M6 4l3 5m3 -5l3 5m3 -5l3 5")
    val MenuBook by symbol("Book", "M12 6Q7 3 2 5V19Q7 17 12 20Q17 17 22 19V5Q17 3 12 6V20", mirror = true)
    val AutoStories by symbol("Pages", "M12 20L2 17V5l10 3v12l10 -3V5l-6 2M16 3v10")
    val List by symbol("Contents", "M3 6h.5M3 12h.5M3 18h.5M8 6h13M8 12h13M8 18h13", mirror = true)
    val ViewList by symbol("Rows", "M3 4h4v5H3ZM3 15h4v5H3ZM11 5h10M11 8h7M11 16h10M11 19h7", mirror = true)
    val GridView by symbol("Grid", "M3 3h7v7H3ZM14 3h7v7h-7ZM3 14h7v7H3ZM14 14h7v7h-7Z")
}
