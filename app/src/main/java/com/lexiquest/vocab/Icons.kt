package com.lexiquest.vocab

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/* Line icons (24×24 stroke paths, same set as the reference design). */
private val ICON_PATHS: Map<String, String> = mapOf(
    "flame" to "M12 3c1 3-2 4.5-2 7a4.5 4.5 0 0 0 9 0c0-1.5-.5-2.8-1.5-4C16.8 7.6 16 9 15 9.5 14.6 7 13.6 4.8 12 3ZM12 21a6.5 6.5 0 0 1-6.5-6.5c0-2 1-3.7 2.2-5.2C9 11 10 12 11 12.4 10.8 10 11.4 7.6 13 5.6c2.4 1.8 4.5 4.9 4.5 8.9A6.5 6.5 0 0 1 12 21Z",
    "star" to "m12 3 2.7 5.6 6.1.8-4.4 4.3 1 6.1-5.4-2.9-5.4 2.9 1-6.1L3.2 9.4l6.1-.8L12 3Z",
    "sun" to "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8ZM12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4",
    "moon" to "M20 14.5A8.5 8.5 0 1 1 9.5 4a7 7 0 0 0 10.5 10.5Z",
    "volume" to "M11 5 6.5 9H3v6h3.5L11 19V5ZM15 9.5a4 4 0 0 1 0 5M17.5 7a7.5 7.5 0 0 1 0 10",
    "gauge" to "M4 14a8 8 0 1 1 16 0M12 14l4-4M2 20h20",
    "check" to "m4 12.5 5 5L20 6.5",
    "x" to "M6 6l12 12M18 6 6 18",
    "trophy" to "M8 21h8M12 17v4M7 4h10v5a5 5 0 0 1-10 0V4ZM7 6H4a2 2 0 0 0 2 4h1M17 6h3a2 2 0 0 1-2 4h-1",
    "target" to "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18ZM12 7a5 5 0 1 0 0 10 5 5 0 0 0 0-10ZM12 11a1 1 0 1 0 0 2 1 1 0 0 0 0-2Z",
    "calendar" to "M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2ZM3 10h18M8 3v4M16 3v4",
    "award" to "M12 3a6 6 0 1 0 0 12 6 6 0 0 0 0-12Zm-3.5 11-2 7 5.5-3 5.5 3-2-7",
    "book" to "M4 19.5A2.5 2.5 0 0 1 6.5 17H20V4a2 2 0 0 0-2-2H6.5A2.5 2.5 0 0 0 4 4.5v15ZM4 19.5A2.5 2.5 0 0 0 6.5 22H20v-5",
    "layers" to "m12 2 9 5-9 5-9-5 9-5Zm-9 10 9 5 9-5m-18 5 9 5 9-5",
    "zap" to "M13 2 4.5 13.5H11L9.5 22 19 10h-6.5L13 2Z",
    "chart" to "M4 20V10M10 20V4M16 20v-7M22 20H2",
    "headphones" to "M4 15v-2a8 8 0 0 1 16 0v2M3 14h4v7H5a2 2 0 0 1-2-2v-5Zm18 0h-4v7h2a2 2 0 0 0 2-2v-5Z",
    "pencil" to "M17 3a2.8 2.8 0 1 1 4 4L8 20l-5 1 1-5L17 3Z",
    "keyboard" to "M4 6h16a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2ZM6 10h.01M10 10h.01M14 10h.01M18 10h.01M6 14h.01M18 14h.01M9 14h6",
    "shuffle" to "M16 3h5v5M4 20 21 3M21 16v5h-5M15 15l6 6M4 4l5 5",
    "timer" to "M12 5a8 8 0 1 0 0 16 8 8 0 0 0 0-16Zm0 4v4l2.5 2.5M9 2h6",
    "bulb" to "M9 18h6M10 21h4M12 3a6 6 0 0 1 3.5 10.9c-.7.5-1 1.2-1.1 2.1h-4.8c-.1-.9-.4-1.6-1.1-2.1A6 6 0 0 1 12 3Z",
    "sparkles" to "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8L12 3ZM19 15l.8 2.2L22 18l-2.2.8L19 21l-.8-2.2L16 18l2.2-.8L19 15Z",
    "arrow" to "M4 12h16m-6-6 6 6-6 6",
    "rotate" to "M21 12a9 9 0 1 1-2.6-6.4M21 3v6h-6",
    "skip" to "m5 4 10 8-10 8V4ZM19 5v14",
    "eye" to "M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7Zm10-3a3 3 0 1 0 0 6 3 3 0 0 0 0-6Z",
    "sprout" to "M12 21v-8M12 13c0-4 3-7 8-7 0 5-3 8-8 7ZM12 11C12 7.5 9.5 5 5 5c0 4.5 2.5 7 7 6Z",
    "tree" to "M12 22v-7M12 15 6 9h3L5 4h14l-4 5h3l-6 6Z",
    "mountain" to "m3 20 6-11 4 6 3-4 5 9H3Z",
    "rocket" to "M5 15c-1.5 1.2-2 5-2 5s3.8-.5 5-2M14 4c3-2 7-2 7-2s0 4-2 7l-8 8H7v-4l7-9Zm1 3a2 2 0 1 0 0 4 2 2 0 0 0 0-4Z",
    "crown" to "m3 8 4.5 4L12 5l4.5 7L21 8l-1.5 10h-15L3 8Z",
    "gem" to "M7 3h10l4 6-9 12L3 9l4-6ZM3 9h18M12 21 8.5 9 12 3l3.5 6L12 21",
    "globe" to "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18ZM3 12h18M12 3a15 15 0 0 1 0 18M12 3a15 15 0 0 0 0 18",
    "clock" to "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18Zm0 4v5l3 3",
    "heart" to "M12 20.5S4 15.5 4 9.8A4.6 4.6 0 0 1 12 6a4.6 4.6 0 0 1 8 3.8c0 5.7-8 10.7-8 10.7Z",
    "play" to "m6 4 14 8-14 8V4Z",
    "message" to "M21 12a8 8 0 0 1-8 8H4l2-3a8 8 0 1 1 15-5Z",
    "flag" to "M5 21V4h11l-2.5 4L16 12H5",
    "medal" to "M12 9a5 5 0 1 0 0 10 5 5 0 0 0 0-10ZM8.5 10 5.5 3h4L12 7l2.5-4h4l-3 7",
    "compass" to "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18Zm3.5 5.5-2 5-5 2 2-5 5-2Z",
    "shield" to "M12 3 5 5.5v5c0 5 3 8.5 7 10.5 4-2 7-5.5 7-10.5v-5L12 3Z",
    "wand" to "m6 21 12-12M15 4l.6 1.8L17.5 6.5l-1.9.7L15 9l-.6-1.8L12.5 6.5l1.9-.7L15 4ZM20 10l.4 1.1L21.5 11.5l-1.1.4L20 13l-.4-1.1-1.1-.4 1.1-.4L20 10Z",
    "search" to "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14Zm10 17-4.3-4.3",
    "graduation" to "m2 9 10-5 10 5-10 5L2 9ZM6 11.5V16c0 1.7 2.7 3 6 3s6-1.3 6-3v-4.5M22 9v5",
    "footprints" to "M7 4c1.7 0 3 2.2 3 5s-1.3 5-3 5-3-2.2-3-5 1.3-5 3-5Zm10 6c1.7 0 3 2.2 3 5s-1.3 5-3 5-3-2.2-3-5 1.3-5 3-5Z",
    "owl" to "M9 7.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5Zm6 0a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5ZM5 4c-1 5 0 13 7 17 7-4 8-12 7-17-2 1.5-4.5 2-7 2s-5-.5-7-2Z",
    "comet" to "M15 11a4 4 0 1 0 0 8 4 4 0 0 0 0-8ZM11 11 3 3M14 8 8 2M8 14 2 8",
    "home" to "m3 10.5 9-7.5 9 7.5M5 9.5V21h14V9.5M9.5 21v-6h5v6",
    "scan" to "M3 7V5a2 2 0 0 1 2-2h2M17 3h2a2 2 0 0 1 2 2v2M21 17v2a2 2 0 0 1-2 2h-2M7 21H5a2 2 0 0 1-2-2v-2",
    "dict" to "M12 6c-2-1.5-5-2-8-2v14c3 0 6 .5 8 2 2-1.5 5-2 8-2V4c-3 0-6 .5-8 2Zm0 0v14",
    "plus" to "M12 5v14M5 12h14",
    "bell" to "M18 16v-5a6 6 0 1 0-12 0v5l-2 3h16l-2-3ZM10 21a2.2 2.2 0 0 0 4 0",
    "back" to "M20 12H4m6-6-6 6 6 6",
    "briefcase" to "M4 7h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2ZM9 7V5a3 3 0 0 1 3-3h0a3 3 0 0 1 3 3v2M2 13h20"
)

private val iconCache = mutableMapOf<String, ImageVector>()

fun lqIconVector(name: String): ImageVector = iconCache.getOrPut(name) {
    val path = ICON_PATHS[name] ?: ICON_PATHS.getValue("star")
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = PathParser().parsePathString(path).toNodes(),
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round
    ).build()
}

@Composable
fun LqIcon(
    name: String,
    tint: Color,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    val vector = remember(name) { lqIconVector(name) }
    Icon(
        imageVector = vector,
        contentDescription = null,
        tint = tint,
        modifier = modifier.size(size)
    )
}
