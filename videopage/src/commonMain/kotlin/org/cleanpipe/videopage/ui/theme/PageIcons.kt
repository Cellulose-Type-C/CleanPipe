package org.cleanpipe.videopage.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The page's icons, drawn from the same 24×24 stroke paths as the design mockup. Stroke icons are
 * tinted by `Icon(tint = …)` like any other vector.
 */
internal object PageIcons {
    val ChevronDown by lazy { stroke("M6 9l6 6 6-6", width = 1.7f) }
    val ChevronUp by lazy { stroke("M6 15l6-6 6 6", width = 1.7f) }
    val ChevronRight by lazy { stroke("M9 6l6 6-6 6", width = 1.7f) }
    val SeekBack by lazy { stroke("M12 5a7 7 0 1 1-6.6 4.7", "M5 4v5h5") }
    val SeekForward by lazy { stroke("M12 5a7 7 0 1 0 6.6 4.7", "M19 4v5h-5") }
    val Play by lazy { fill("M8.5 5.5v13l10.5-6.5z") }
    val Pause by lazy { fill("M7.5 5h2.2a0.8 0.8 0 0 1 0.8 0.8v12.4a0.8 0.8 0 0 1-0.8 0.8H7.5a0.8 0.8 0 0 1-0.8-0.8V5.8a0.8 0.8 0 0 1 0.8-0.8z", "M14.3 5h2.2a0.8 0.8 0 0 1 0.8 0.8v12.4a0.8 0.8 0 0 1-0.8 0.8h-2.2a0.8 0.8 0 0 1-0.8-0.8V5.8a0.8 0.8 0 0 1 0.8-0.8z") }
    val Replay by lazy { stroke("M4 12a8 8 0 1 0 2.4-5.7", "M4 4v5h5") }
    val Fullscreen by lazy { stroke("M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5") }
    val FullscreenExit by lazy { stroke("M9 4v5H4M20 9h-5V4M15 20v-5h5M4 15h5v5") }
    val ThumbUp by lazy {
        stroke(
            "M3 10.5h3.5V20H3z",
            "M6.5 10.5L10.8 4.4a1.5 1.5 0 0 1 2.7 1.2L12.6 10h5.9a1.8 1.8 0 0 1 1.8 2.1l-1.1 6.1a2 2 0 0 1-2 1.8H6.5",
            width = 1.5f
        )
    }
    val ThumbDown by lazy {
        stroke(
            "M21 13.5h-3.5V4H21z",
            "M17.5 13.5L13.2 19.6a1.5 1.5 0 0 1-2.7-1.2L11.4 14H5.5a1.8 1.8 0 0 1-1.8-2.1l1.1-6.1a2 2 0 0 1 2-1.8H17.5",
            width = 1.5f
        )
    }
    val ThumbUpFilled by lazy {
        fill("M1 21h4V9H1v12zm22-11c0-1.1-.9-2-2-2h-6.31l.95-4.57.03-.32c0-.41-.17-.79-.44-1.06L14.17 1 7.59 7.59C7.22 7.95 7 8.45 7 9v10c0 1.1.9 2 2 2h9c.83 0 1.54-.5 1.84-1.22l3.02-7.05c.09-.23.14-.47.14-.73v-2z")
    }
    val ThumbDownFilled by lazy {
        fill("M15 3H6c-.83 0-1.54.5-1.84 1.22l-3.02 7.05c-.09.23-.14.47-.14.73v2c0 1.1.9 2 2 2h6.31l-.95 4.57-.03.32c0 .41.17.79.44 1.06L9.83 23l6.59-6.59c.36-.36.58-.86.58-1.41V5c0-1.1-.9-2-2-2zm4 0v12h4V3h-4z")
    }
    val Share by lazy {
        fill(
            "M15 5.63L20.66 12L15 18.37V14h-1c-3.96 0-7.14 1-9.75 3.09c1.84-4.07 5.11-6.4 9.89-7.1l0.86-0.13V5.63z" +
                "M14 3v6C6.22 10.13 3.11 15.33 2 21c2.78-3.97 6.44-6 12-6v6l8-9l-8-9z"
        )
    }
    val Headphones by lazy {
        stroke(
            "M4 15v-3a8 8 0 0 1 16 0v3",
            "M4.5 14h1.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1-1.5 1.5H4.5A1.5 1.5 0 0 1 3 19v-3.5A1.5 1.5 0 0 1 4.5 14z",
            "M18 14h1.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1-1.5 1.5H18a1.5 1.5 0 0 1-1.5-1.5v-3.5A1.5 1.5 0 0 1 18 14z"
        )
    }
    val Download by lazy {
        stroke(
            "M12 4v11.5",
            "M7.5 11.5L12 16l4.5-4.5",
            "M5 19.5h14",
            width = 1.5f
        )
    }
    val Music by lazy {
        stroke(
            "M9 18V5l12-2v13",
            "M6 15a3 3 0 1 1 0 6a3 3 0 1 1 0-6z",
            "M18 13a3 3 0 1 1 0 6a3 3 0 1 1 0-6z"
        )
    }
    val PlaylistAdd by lazy { stroke("M4 6h12M4 11h12M4 16h7", "M18 13v7M14.5 16.5h7") }
    val More by lazy {
        fill(
            "M5.5 10.2a1.8 1.8 0 1 1 0 3.6a1.8 1.8 0 1 1 0-3.6z",
            "M12 10.2a1.8 1.8 0 1 1 0 3.6a1.8 1.8 0 1 1 0-3.6z",
            "M18.5 10.2a1.8 1.8 0 1 1 0 3.6a1.8 1.8 0 1 1 0-3.6z"
        )
    }
    val Bell by lazy {
        stroke(
            "M12 3v1.2",
            "M6 16v-5a6 6 0 0 1 12 0v5l1.8 2H4.2L6 16z",
            "M10 20a2 2 0 0 0 4 0",
            width = 1.5f
        )
    }
    val BellOff by lazy {
        stroke(
            "M12 3v1.2",
            "M9.2 4.7A6 6 0 0 1 18 11v4.2",
            "M6.2 9.4V16l-2 2h12.8",
            "M10 20a2 2 0 0 0 4 0",
            "M3.5 3.5l17 17",
            width = 1.5f
        )
    }
    val CommentsChevron by lazy { stroke("M6 9l6 6 6-6", width = 1.5f) }
    val Close by lazy { stroke("M6 6l12 12M18 6L6 18", width = 1.7f) }
    val Captions by lazy {
        stroke(
            "M6 5h12a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3z",
            "M10.4 10.3a2.3 2.3 0 1 0 0 3.4",
            "M16.6 10.3a2.3 2.3 0 1 0 0 3.4"
        )
    }
    val Gear by lazy {
        stroke(
            "M12.22 2h-0.44a2 2 0 0 0-2 2v0.18a2 2 0 0 1-1 1.73l-0.43 0.25a2 2 0 0 1-2 0l-0.15-0.08" +
                "a2 2 0 0 0-2.73 0.73l-0.22 0.38a2 2 0 0 0 0.73 2.73l0.15 0.1a2 2 0 0 1 1 1.72" +
                "v0.51a2 2 0 0 1-1 1.74l-0.15 0.09a2 2 0 0 0-0.73 2.73l0.22 0.38" +
                "a2 2 0 0 0 2.73 0.73l0.15-0.08a2 2 0 0 1 2 0l0.43 0.25a2 2 0 0 1 1 1.73" +
                "V20a2 2 0 0 0 2 2h0.44a2 2 0 0 0 2-2v-0.18a2 2 0 0 1 1-1.73l0.43-0.25" +
                "a2 2 0 0 1 2 0l0.15 0.08a2 2 0 0 0 2.73-0.73l0.22-0.39" +
                "a2 2 0 0 0-0.73-2.73l-0.15-0.08a2 2 0 0 1-1-1.74v-0.5" +
                "a2 2 0 0 1 1-1.74l0.15-0.09a2 2 0 0 0 0.73-2.73l-0.22-0.38" +
                "a2 2 0 0 0-2.73-0.73l-0.15 0.08a2 2 0 0 1-2 0l-0.43-0.25" +
                "a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
            "M12 9a3 3 0 1 1 0 6a3 3 0 1 1 0-6z"
        )
    }
    val Check by lazy { stroke("M5 12.5l4.5 4.5L19 7.5", width = 1.85f) }
    val PlusCircle by lazy { stroke("M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18z", "M12 8v8M8 12h8", width = 1.7f) }
    val MinusCircle by lazy { stroke("M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18z", "M8 12h8", width = 1.7f) }
    val Elbow by lazy { stroke("M6 4v8a4 4 0 0 0 4 4h8", "M14 12l4 4-4 4", width = 1.7f) }
    val Heart by lazy { fill("M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z") }
    val Pin by lazy { stroke("M9 4h6l-1 6 3 3H7l3-3z", "M12 13v7") }
    val Verified by lazy { fill("M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm-1.4 14.2L6.8 12.4l1.4-1.4 2.4 2.4 5.2-5.2 1.4 1.4-6.6 6.6z") }
    val OpenExternal by lazy { stroke("M14 4h6v6", "M20 4l-9 9", "M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5") }
    val Loop by lazy { stroke("M17 2l4 4-4 4", "M3 11V9a4 4 0 0 1 4-4h14", "M7 22l-4-4 4-4", "M21 13v2a4 4 0 0 1-4 4H3") }
    val Ambient by lazy {
        stroke(
            "M12 3v2M12 19v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M3 12h2M19 12h2M4.93 19.07l1.41-1.41M17.66 6.34l1.41-1.41",
            "M12 8a4 4 0 1 1 0 8a4 4 0 0 1 0-8z"
        )
    }
    val StableVolume by lazy { stroke("M4 10v4M8 7v10M12 4v16M16 7v10M20 10v4") }
    val SleepTimer by lazy { stroke("M21 12.79A9 9 0 1 1 11.21 3a7 7 0 0 0 9.79 9.79z") }
    val Popup by lazy { stroke("M4 6h16v12H4z", "M12 11h6v5h-6z") }
    val Link by lazy { stroke("M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1", "M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1") }
    val Retry by lazy { stroke("M20 12a8 8 0 1 1-2.4-5.7", "M20 4v5h-5") }

    private fun stroke(vararg paths: String, width: Float = 1.6f): ImageVector =
        build(paths) { data ->
            addPath(
                pathData = data,
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }

    private fun fill(vararg paths: String): ImageVector =
        build(paths) { data -> addPath(pathData = data, fill = SolidColor(Color.Black)) }

    private inline fun build(
        paths: Array<out String>,
        addOne: ImageVector.Builder.(List<androidx.compose.ui.graphics.vector.PathNode>) -> Unit
    ): ImageVector {
        val builder = ImageVector.Builder(
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        paths.forEach { builder.addOne(PathParser().parsePathString(it).toNodes()) }
        return builder.build()
    }
}
