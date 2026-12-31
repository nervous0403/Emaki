package com.emaki.core.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Folio line icons translated 1:1 from the prototype `folio.js` ICONS map.
 * All icons use a 24x24 viewport, 1.8 stroke width with round caps/joins, and are tinted by [Icon].
 */
object FolioIcons {
    val Menu: ImageVector by lazy { buildIcon("Menu", listOf(stroke("M4 7h16M4 12h16M4 17h10"))) }
    // iconName: menu
    val Search: ImageVector by lazy { buildIcon("Search", listOf(stroke("M4.4 11a6.6 6.6 0 1 0 13.2 0a6.6 6.6 0 1 0 -13.2 0z"), stroke("M15.9 15.9L20.5 20.5"))) }
    // iconName: search
    val Filter: ImageVector by lazy { buildIcon("Filter", listOf(stroke("M4 7h9M17.5 7H20M4 17h2.5M11 17h9"), stroke("M13 7a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0z"), stroke("M6.6 17a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0z"))) }
    // iconName: filter
    val Refresh: ImageVector by lazy { buildIcon("Refresh", listOf(stroke("M20 12a8 8 0 1 1-2.35-5.65"), stroke("M20 4.6V10h-5.4"))) }
    // iconName: refresh
    val More: ImageVector by lazy { buildIcon("More", listOf(fill("M10.3 5.4a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0z"), fill("M10.3 12a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0z"), fill("M10.3 18.6a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0z"))) }
    // iconName: more
    val MoreH: ImageVector by lazy { buildIcon("MoreH", listOf(fill("M3.7 12a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0z"), fill("M10.3 12a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0z"), fill("M16.9 12a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0z"))) }
    // iconName: moreH
    val Back: ImageVector by lazy { buildIcon("Back", listOf(stroke("M14.5 5.5L8 12l6.5 6.5"))) }
    // iconName: back
    val ChevR: ImageVector by lazy { buildIcon("ChevR", listOf(stroke("M9.5 6l6 6-6 6"))) }
    // iconName: chevR
    val ChevD: ImageVector by lazy { buildIcon("ChevD", listOf(stroke("M6 9.5l6 6 6-6"))) }
    // iconName: chevD
    val Close: ImageVector by lazy { buildIcon("Close", listOf(stroke("M6 6l12 12M18 6L6 18"))) }
    // iconName: close
    val Plus: ImageVector by lazy { buildIcon("Plus", listOf(stroke("M12 5v14M5 12h14"))) }
    // iconName: plus
    val Heart: ImageVector by lazy { buildIcon("Heart", listOf(fill("M12 20.2s-7.2-4.5-7.2-9.8A4.3 4.3 0 0 1 12 7.4a4.3 4.3 0 0 1 7.2 3c0 5.3-7.2 9.8-7.2 9.8z"))) }
    // iconName: heart
    val HeartLine: ImageVector by lazy { buildIcon("HeartLine", listOf(stroke("M12 20.2s-7.2-4.5-7.2-9.8A4.3 4.3 0 0 1 12 7.4a4.3 4.3 0 0 1 7.2 3c0 5.3-7.2 9.8-7.2 9.8z"))) }
    // iconName: heartLine
    val Download: ImageVector by lazy { buildIcon("Download", listOf(stroke("M12 4v10.5"), stroke("M7.8 11l4.2 4.2 4.2-4.2"), stroke("M5 19.5h14"))) }
    // iconName: download
    val Star: ImageVector by lazy { buildIcon("Star", listOf(fill("M12 3.6l2.55 5.2 5.75.84-4.16 4.05.98 5.72L12 16.7l-5.12 2.7.98-5.72L3.7 9.64l5.75-.84L12 3.6z"))) }
    // iconName: star
    val Pause: ImageVector by lazy { buildIcon("Pause", listOf(fill("M9.4 6h0.2a1.4 1.4 0 0 1 1.4 1.4v9.2a1.4 1.4 0 0 1 -1.4 1.4h-0.2a1.4 1.4 0 0 1 -1.4 -1.4v-9.2a1.4 1.4 0 0 1 1.4 -1.4z"), fill("M14.4 6h0.2a1.4 1.4 0 0 1 1.4 1.4v9.2a1.4 1.4 0 0 1 -1.4 1.4h-0.2a1.4 1.4 0 0 1 -1.4 -1.4v-9.2a1.4 1.4 0 0 1 1.4 -1.4z"))) }
    // iconName: pause
    val Play: ImageVector by lazy { buildIcon("Play", listOf(fill("M8 5.6v12.8L19 12L8 5.6z"))) }
    // iconName: play
    val Stop: ImageVector by lazy { buildIcon("Stop", listOf(fill("M9 7h6a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-6a2 2 0 0 1 -2 -2v-6a2 2 0 0 1 2 -2z"))) }
    // iconName: stop
    val Check: ImageVector by lazy { buildIcon("Check", listOf(stroke("M5 12.6l4.4 4.4L19 7.4"))) }
    // iconName: check
    val CheckSq: ImageVector by lazy { buildIcon("CheckSq", listOf(stroke("M8.5 4h7a4.5 4.5 0 0 1 4.5 4.5v7a4.5 4.5 0 0 1 -4.5 4.5h-7a4.5 4.5 0 0 1 -4.5 -4.5v-7a4.5 4.5 0 0 1 4.5 -4.5z"), stroke("M8.4 12.3l2.5 2.5 4.8-5"))) }
    // iconName: checkSq
    val Share: ImageVector by lazy { buildIcon("Share", listOf(stroke("M12 15V4.5"), stroke("M8 8.2l4-3.9 4 3.9"), stroke("M5.5 12.5V18a2 2 0 0 0 2 2h9a2 2 0 0 0 2-2v-5.5"))) }
    // iconName: share
    val Sort: ImageVector by lazy { buildIcon("Sort", listOf(stroke("M6.5 19V5M3.5 8l3-3 3 3M17.5 5v14M14.5 16l3 3 3-3"))) }
    // iconName: sort
    val Trash: ImageVector by lazy { buildIcon("Trash", listOf(stroke("M4.5 7h15M9.5 7V4.8h5V7M6.5 7l.9 12.2a1.6 1.6 0 0 0 1.6 1.5h6a1.6 1.6 0 0 0 1.6-1.5L17.5 7"), stroke("M10 11v5.5M14 11v5.5"))) }
    // iconName: trash
    val Folder: ImageVector by lazy { buildIcon("Folder", listOf(stroke("M4 7.5A2 2 0 0 1 6 5.5h4l2 2.4h6a2 2 0 0 1 2 2V17a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7.5z"))) }
    // iconName: folder
    val Shuffle: ImageVector by lazy { buildIcon("Shuffle", listOf(stroke("M4 7h3.2c4.2 0 5.6 10 9.8 10H20M4 17h3.2c1.7 0 2.9-1.7 4-3.7M20 7h-3c-1.7 0-2.9 1.7-4 3.7M17 4l3 3-3 3M17 14l3 3-3 3"))) }
    // iconName: shuffle
    val Jump: ImageVector by lazy { buildIcon("Jump", listOf(stroke("M5.5 6.2L12 12l-6.5 5.8V6.2z"), stroke("M13 6.2L19.5 12 13 17.8V6.2z"))) }
    // iconName: jump
    val List: ImageVector by lazy { buildIcon("List", listOf(stroke("M8.5 6.5h11M8.5 12h11M8.5 17.5h11"), fill("M3.6 6.5a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z"), fill("M3.6 12a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z"), fill("M3.6 17.5a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z"))) }
    // iconName: list
    val Grid: ImageVector by lazy { buildIcon("Grid", listOf(stroke("M5.8 4h3.4a1.8 1.8 0 0 1 1.8 1.8v3.4a1.8 1.8 0 0 1 -1.8 1.8h-3.4a1.8 1.8 0 0 1 -1.8 -1.8v-3.4a1.8 1.8 0 0 1 1.8 -1.8z"), stroke("M14.8 4h3.4a1.8 1.8 0 0 1 1.8 1.8v3.4a1.8 1.8 0 0 1 -1.8 1.8h-3.4a1.8 1.8 0 0 1 -1.8 -1.8v-3.4a1.8 1.8 0 0 1 1.8 -1.8z"), stroke("M5.8 13h3.4a1.8 1.8 0 0 1 1.8 1.8v3.4a1.8 1.8 0 0 1 -1.8 1.8h-3.4a1.8 1.8 0 0 1 -1.8 -1.8v-3.4a1.8 1.8 0 0 1 1.8 -1.8z"), stroke("M14.8 13h3.4a1.8 1.8 0 0 1 1.8 1.8v3.4a1.8 1.8 0 0 1 -1.8 1.8h-3.4a1.8 1.8 0 0 1 -1.8 -1.8v-3.4a1.8 1.8 0 0 1 1.8 -1.8z"))) }
    // iconName: grid
    val Bookmark: ImageVector by lazy { buildIcon("Bookmark", listOf(stroke("M7 4h10a1 1 0 0 1 1 1v15l-6-3.6L6 20V5a1 1 0 0 1 1-1z"))) }
    // iconName: bookmark
    val Clock: ImageVector by lazy { buildIcon("Clock", listOf(stroke("M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0z"), stroke("M12 7.6V12l3 2"))) }
    // iconName: clock
    val Trending: ImageVector by lazy { buildIcon("Trending", listOf(stroke("M4 16.5l5.2-5.2 3.6 3.2L19.5 7M14.5 7h5v5"))) }
    // iconName: trending
    val Trophy: ImageVector by lazy { buildIcon("Trophy", listOf(stroke("M7 4h10v5.5a5 5 0 0 1-10 0V4z"), stroke("M7 5.5H4.5v1.8A3.2 3.2 0 0 0 7.3 10M17 5.5h2.5v1.8a3.2 3.2 0 0 1-2.8 2.7M12 14.5V18M8.5 20h7"))) }
    // iconName: trophy
    val Gear: ImageVector by lazy { buildIcon("Gear", listOf(stroke("M8.9 12a3.1 3.1 0 1 0 6.2 0a3.1 3.1 0 1 0 -6.2 0z"), stroke("M12 3v2.8M12 18.2V21M3 12h2.8M18.2 12H21M5.6 5.6l2 2M16.4 16.4l2 2M18.4 5.6l-2 2M7.6 16.4l-2 2"))) }
    // iconName: gear
    val User: ImageVector by lazy { buildIcon("User", listOf(stroke("M8.2 8.2a3.8 3.8 0 1 0 7.6 0a3.8 3.8 0 1 0 -7.6 0z"), stroke("M4.8 20c.8-3.7 3.6-5.6 7.2-5.6s6.4 1.9 7.2 5.6"))) }
    // iconName: user
    val Sun: ImageVector by lazy { buildIcon("Sun", listOf(stroke("M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z"), stroke("M12 3v2.2M12 18.8V21M3 12h2.2M18.8 12H21M5.6 5.6l1.6 1.6M16.8 16.8l1.6 1.6M18.4 5.6l-1.6 1.6M7.2 16.8l-1.6 1.6"))) }
    // iconName: sun
    val Moon: ImageVector by lazy { buildIcon("Moon", listOf(stroke("M19.5 14.5A8 8 0 0 1 9.5 4.5a8.2 8.2 0 1 0 10 10z"))) }
    // iconName: moon
    val Edit: ImageVector by lazy { buildIcon("Edit", listOf(stroke("M14.5 5.5l4 4L8 20H4v-4L14.5 5.5z"), stroke("M12.5 7.5l4 4"))) }
    // iconName: edit
    val Eye: ImageVector by lazy { buildIcon("Eye", listOf(stroke("M3 12s3.4-6 9-6 9 6 9 6-3.4 6-9 6-9-6-9-6z"), stroke("M9.4 12a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0z"))) }
    // iconName: eye
    val Image: ImageVector by lazy { buildIcon("Image", listOf(stroke("M6.4 5h11.2a2.4 2.4 0 0 1 2.4 2.4v9.2a2.4 2.4 0 0 1 -2.4 2.4h-11.2a2.4 2.4 0 0 1 -2.4 -2.4v-9.2a2.4 2.4 0 0 1 2.4 -2.4z"), stroke("M7.4 10a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0z"), stroke("M4.5 16.5l4.6-4.2 3.6 3.2 2.8-2.3 4 3.6"))) }
    // iconName: image
    val Info: ImageVector by lazy { buildIcon("Info", listOf(stroke("M3.6 12a8.4 8.4 0 1 0 16.8 0a8.4 8.4 0 1 0 -16.8 0z"), stroke("M12 11v5"), fill("M10.9 7.9a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0z"))) }
    // iconName: info
    val Comment: ImageVector by lazy { buildIcon("Comment", listOf(stroke("M4.5 6.5a2 2 0 0 1 2-2h11a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H10l-4.5 3.5v-3.5h-1a1 1 0 0 1-1-1v-9z"))) }
    // iconName: comment
    val Lock: ImageVector by lazy { buildIcon("Lock", listOf(stroke("M7.2 10.5h9.6a2.2 2.2 0 0 1 2.2 2.2v5.1a2.2 2.2 0 0 1 -2.2 2.2h-9.6a2.2 2.2 0 0 1 -2.2 -2.2v-5.1a2.2 2.2 0 0 1 2.2 -2.2z"), stroke("M8 10.5V8a4 4 0 0 1 8 0v2.5"))) }
    // iconName: lock
    val Wifi: ImageVector by lazy { buildIcon("Wifi", listOf(stroke("M3.5 9.5a12.5 12.5 0 0 1 17 0M6.2 13a8.6 8.6 0 0 1 11.6 0M9 16.4a4.4 4.4 0 0 1 6 0"), fill("M10.8 19.4a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z"))) }
    // iconName: wifi
    val Glob: ImageVector by lazy { buildIcon("Glob", listOf(stroke("M3.6 12a8.4 8.4 0 1 0 16.8 0a8.4 8.4 0 1 0 -16.8 0z"), stroke("M3.6 12h16.8M12 3.6c2.6 2.4 3.8 5.3 3.8 8.4s-1.2 6-3.8 8.4c-2.6-2.4-3.8-5.3-3.8-8.4s1.2-6 3.8-8.4z"))) }
    // iconName: glob
    val Rss: ImageVector by lazy { buildIcon("Rss", listOf(stroke("M5.5 18.5h.01M5.5 12.5a6 6 0 0 1 6 6M5.5 6.5a12 12 0 0 1 12 12"))) }
    // iconName: rss
    val Tag: ImageVector by lazy { buildIcon("Tag", listOf(stroke("M4 11.2V5.2A1.2 1.2 0 0 1 5.2 4h6l8.8 8.8-7.2 7.2L4 11.2z"), fill("M7.1 8.4a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z"))) }
    // iconName: tag
    val Book: ImageVector by lazy { buildIcon("Book", listOf(stroke("M5 4.5h10.5a3 3 0 0 1 3 3V20H8a3 3 0 0 1-3-3V4.5z"), stroke("M5 17a3 3 0 0 1 3-3h10.5"))) }
    // iconName: book
    val Bright: ImageVector by lazy { buildIcon("Bright", listOf(stroke("M8.4 12a3.6 3.6 0 1 0 7.2 0a3.6 3.6 0 1 0 -7.2 0z"), stroke("M12 3.4v2M12 18.6v2M3.4 12h2M18.6 12h2M6 6l1.4 1.4M16.6 16.6L18 18M18 6l-1.4 1.4M7.4 16.6L6 18"))) }
    // iconName: bright
    val Sliders: ImageVector by lazy { buildIcon("Sliders", listOf(stroke("M4 7h10M18 7h2M4 17h2M10 17h10"), stroke("M14 7a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z"), stroke("M6 17a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z"))) }
    // iconName: sliders
    val Drag: ImageVector by lazy { buildIcon("Drag", listOf(fill("M7.6 7a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z"), fill("M13.6 7a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z"), fill("M7.6 12a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z"), fill("M13.6 12a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z"), fill("M7.6 17a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z"), fill("M13.6 17a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z"))) }
    // iconName: drag
    val Like: ImageVector by lazy { buildIcon("Like", listOf(fill("M7.5 11.2v8.3H4.6v-8.3h2.9z"), stroke("M7.5 11.2l3.6-6.2a1.8 1.8 0 0 1 2.9 1.6v3.4h3.7a1.8 1.8 0 0 1 1.8 2.1l-1 5.6a1.8 1.8 0 0 1-1.8 1.5H7.5"))) }
    // iconName: like
    val Upload: ImageVector by lazy { buildIcon("Upload", listOf(stroke("M12 15V4.5"), stroke("M8 8.2l4-3.9 4 3.9"), stroke("M5 19.5h14"))) }
    // iconName: upload
    val External: ImageVector by lazy { buildIcon("External", listOf(stroke("M13 5h6v6M19 5l-8 8M9 6H6a1.5 1.5 0 0 0-1.5 1.5v10.5A1.5 1.5 0 0 0 6 19.5h10.5A1.5 1.5 0 0 0 18 18v-3"))) }
    // iconName: external
    val ArrowL: ImageVector by lazy { buildIcon("ArrowL", listOf(stroke("M19 12H5M11 6l-6 6 6 6"))) }
    // iconName: arrowL
    val ArrowR: ImageVector by lazy { buildIcon("ArrowR", listOf(stroke("M5 12h14M13 6l6 6-6 6"))) }
    // iconName: arrowR
    val ArrowUp: ImageVector by lazy { buildIcon("ArrowUp", listOf(stroke("M12 19V5M6 11l6-6 6 6"))) }
    // iconName: arrowUp
    val ArrowDown: ImageVector by lazy { buildIcon("ArrowDown", listOf(stroke("M12 5v14M6 13l6 6 6-6"))) }
    // iconName: arrowDown
    val Thumb: ImageVector by lazy { buildIcon("Thumb", listOf(stroke("M7.5 11.2v8.3H4.6v-8.3h2.9z"), stroke("M7.5 11.2l3.6-6.2a1.8 1.8 0 0 1 2.9 1.6v3.4h3.7a1.8 1.8 0 0 1 1.8 2.1l-1 5.6a1.8 1.8 0 0 1-1.8 1.5H7.5"))) }
    // iconName: thumb

    private data class IconPath(val data: String, val filled: Boolean)

    private fun stroke(data: String) = IconPath(data, filled = false)

    private fun fill(data: String) = IconPath(data, filled = true)

    private fun buildIcon(name: String, paths: List<IconPath>): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            paths.forEach { path ->
                addPath(
                    pathData = addPathNodes(path.data),
                    fill = if (path.filled) SolidColor(Color.Black) else null,
                    stroke = if (path.filled) null else SolidColor(Color.Black),
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val all: List<ImageVector> by lazy {
        listOf(
            Menu, Search, Filter, Refresh, More, MoreH, Back, ChevR, ChevD, Close, Plus, Heart, HeartLine, Download, Star, Pause, Play, Stop, Check, CheckSq, Share, Sort, Trash, Folder, Shuffle, Jump, List, Grid, Bookmark, Clock, Trending, Trophy, Gear, User, Sun, Moon, Edit, Eye, Image, Info, Comment, Lock, Wifi, Glob, Rss, Tag, Book, Bright, Sliders, Drag, Like, Upload, External, ArrowL, ArrowR, ArrowUp, ArrowDown, Thumb,
        )
    }
}
