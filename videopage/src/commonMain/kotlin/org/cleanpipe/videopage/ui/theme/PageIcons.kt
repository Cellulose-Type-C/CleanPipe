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
    val ChevronDown by lazy { stroke("M6 9l6 6 6-6", width = 2f) }
    val ChevronUp by lazy { stroke("M6 15l6-6 6 6", width = 2f) }
    val ChevronRight by lazy { stroke("M9 6l6 6-6 6", width = 2f) }
    val SeekBack by lazy { stroke("M12 5a7 7 0 1 1-6.6 4.7", "M5 4v5h5") }
    val SeekForward by lazy { stroke("M12 5a7 7 0 1 0 6.6 4.7", "M19 4v5h-5") }
    val Play by lazy { fill("M8.5 5.5v13l10.5-6.5z") }
    val Pause by lazy { fill("M7.5 5h2.2a0.8 0.8 0 0 1 0.8 0.8v12.4a0.8 0.8 0 0 1-0.8 0.8H7.5a0.8 0.8 0 0 1-0.8-0.8V5.8a0.8 0.8 0 0 1 0.8-0.8z", "M14.3 5h2.2a0.8 0.8 0 0 1 0.8 0.8v12.4a0.8 0.8 0 0 1-0.8 0.8h-2.2a0.8 0.8 0 0 1-0.8-0.8V5.8a0.8 0.8 0 0 1 0.8-0.8z") }
    val Replay by lazy { stroke("M4 12a8 8 0 1 0 2.4-5.7", "M4 4v5h5") }
    val Fullscreen by lazy { stroke("M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5") }
    val FullscreenExit by lazy { stroke("M9 4v5H4M20 9h-5V4M15 20v-5h5M4 15h5v5") }
    val ThumbUp by lazy {
        stroke("M7 10v10H4V10z", "M7 10l4-7c1.5 0 2.6 1.2 2.2 2.7L12.6 9H19a2 2 0 0 1 2 2.3l-1.2 6.9a2 2 0 0 1-2 1.8H7")
    }
    val ThumbDown by lazy {
        stroke("M17 14V4h3v10z", "M17 14l-4 7c-1.5 0-2.6-1.2-2.2-2.7L11.4 15H5a2 2 0 0 1-2-2.3l1.2-6.9a2 2 0 0 1 2-1.8H17")
    }
    val ThumbUpFilled by lazy {
        fill("M1 21h4V9H1v12zm22-11c0-1.1-.9-2-2-2h-6.31l.95-4.57.03-.32c0-.41-.17-.79-.44-1.06L14.17 1 7.59 7.59C7.22 7.95 7 8.45 7 9v10c0 1.1.9 2 2 2h9c.83 0 1.54-.5 1.84-1.22l3.02-7.05c.09-.23.14-.47.14-.73v-2z")
    }
    val ThumbDownFilled by lazy {
        fill("M15 3H6c-.83 0-1.54.5-1.84 1.22l-3.02 7.05c-.09.23-.14.47-.14.73v2c0 1.1.9 2 2 2h6.31l-.95 4.57-.03.32c0 .41.17.79.44 1.06L9.83 23l6.59-6.59c.36-.36.58-.86.58-1.41V5c0-1.1-.9-2-2-2zm4 0v12h4V3h-4z")
    }
    val Share by lazy { stroke("M14 4l6 6-6 6", "M20 10h-7a8 8 0 0 0-8 8v1") }
    val Headphones by lazy {
        stroke(
            "M4 15v-3a8 8 0 0 1 16 0v3",
            "M4.5 14h1.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1-1.5 1.5H4.5A1.5 1.5 0 0 1 3 19v-3.5A1.5 1.5 0 0 1 4.5 14z",
            "M18 14h1.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1-1.5 1.5H18a1.5 1.5 0 0 1-1.5-1.5v-3.5A1.5 1.5 0 0 1 18 14z"
        )
    }
    val Download by lazy {
        stroke(
            "M12 4.5v10",
            "M8.25 11l3.75 3.75L15.75 11",
            "M5 15.5V17a2.5 2.5 0 0 0 2.5 2.5h9A2.5 2.5 0 0 0 19 17v-1.5"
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
    val Bell by lazy { stroke("M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15z", "M10 20.5a2 2 0 0 0 4 0") }
    val BellOff by lazy {
        stroke("M8.5 5.6A6 6 0 0 1 18 11v4", "M6 9.5V16l-1.5 2H17", "M10 20.5a2 2 0 0 0 4 0", "M3 3l18 18")
    }
    val Close by lazy { stroke("M6 6l12 12M18 6L6 18", width = 2f) }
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
    val Check by lazy { stroke("M5 12.5l4.5 4.5L19 7.5", width = 2.2f) }
    val PlusCircle by lazy { stroke("M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18z", "M12 8v8M8 12h8", width = 2f) }
    val MinusCircle by lazy { stroke("M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18z", "M8 12h8", width = 2f) }
    val Elbow by lazy { stroke("M6 4v8a4 4 0 0 0 4 4h8", "M14 12l4 4-4 4", width = 2f) }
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

    private fun stroke(vararg paths: String, width: Float = 1.8f): ImageVector =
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
