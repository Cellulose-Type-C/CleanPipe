package org.cleanpipe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The icons of the new screens, drawn from the same 24×24 paths as the design mockups. Stroke
 * icons are tinted by `Icon(tint = …)` like any other vector.
 */
object UiIcons {
    val Back by lazy { stroke("M19 12H5M11 6l-6 6 6 6") }
    val Close by lazy { stroke("M6 6l12 12M18 6L6 18") }
    val Search by lazy { stroke("M11 4.5a6.5 6.5 0 1 1 0 13a6.5 6.5 0 1 1 0-13z", "M16 16l4.5 4.5") }
    val Chevron by lazy { stroke("M9 6l6 6-6 6") }
    val Plus by lazy { stroke("M12 5v14M5 12h14") }
    val Check by lazy { stroke("M5 12.5l4.5 4.5L19 7.5", width = 1.65f) }
    val Play by lazy { fill("M7 4.5v15l13-7.5z") }
    val PlayOutline by lazy { stroke("M7 4.8L19.2 12L7 19.2Z", width = 1.65f) }
    val Sliders by lazy {
        stroke(
            "M4 8h4M12 8h8M8 6.2a1.8 1.8 0 1 1 0 3.6a1.8 1.8 0 1 1 0-3.6z",
            "M4 16h10M18 16h2M16 14.2a1.8 1.8 0 1 1 0 3.6a1.8 1.8 0 1 1 0-3.6z",
            width = 1.65f
        )
    }
    val Pause by lazy { fill("M7 5H10V19H7Z", "M14 5H17V19H14Z") }
    val Next by lazy { fill("M6 5L16 12L6 19Z", "M17 5H20V19H17Z") }
    val ThumbUp by lazy {
        stroke(
            "M7 21V10l4-7h2a2 2 0 0 1 2 2v5h4.5a2 2 0 0 1 2 2l-1.5 6.5a2 2 0 0 1-2 1.5H9a2 2 0 0 1-2-2z",
            "M2 9h3v12H2z",
            width = 1.65f
        )
    }
    val ThumbUpFilled by lazy {
        fill("M1 21h4V9H1v12zm22-11c0-1.1-.9-2-2-2h-6.31l.95-4.57.03-.32c0-.41-.17-.79-.44-1.06L14.17 1 7.59 7.59C7.22 7.95 7 8.45 7 9v10c0 1.1.9 2 2 2h9c.83 0 1.54-.5 1.84-1.22l3.02-7.05c.09-.23.14-.47.14-.73v-2z")
    }
    val ThumbDown by lazy {
        stroke(
            "M7 3v11l4 7h2a2 2 0 0 0 2-2v-5h4.5a2 2 0 0 0 2-2l-1.5-6.5A2 2 0 0 0 18 4H9a2 2 0 0 0-2 2z",
            "M2 3h3v12H2z",
            width = 1.65f
        )
    }
    val ThumbDownFilled by lazy {
        fill("M15 3H6c-.83 0-1.54.5-1.84 1.22l-3.02 7.05c-.09.23-.14.47-.14.73v2c0 1.1.9 2 2 2h6.31l-.95 4.57-.03.32c0 .41.17.79.44 1.06L9.83 23l6.59-6.59c.36-.36.58-.86.58-1.41V5c0-1.1-.9-2-2-2zm4 0v12h4V3h-4z")
    }
    val Shuffle by lazy {
        stroke(
            "M3 7h3.5c3 0 4.5 2 6 5s3 5 6 5H21M21 17l-2.5-2.5M21 17l-2.5 2.5M3 17h3.5c1.4 0 2.5-.6 3.4-1.6" +
                "M13.5 8.6C14.4 7.6 15.5 7 17 7h4M21 7l-2.5-2.5M21 7l-2.5 2.5"
        )
    }
    val Repeat by lazy {
        stroke(
            "M17 2.5l3.5 3.5L17 9.5",
            "M3.5 11v-1a4 4 0 0 1 4-4h13",
            "M7 21.5l-3.5-3.5L7 14.5",
            "M20.5 13v1a4 4 0 0 1-4 4h-13"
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
            "M18 13a3 3 0 1 1 0 6a3 3 0 1 1 0-6z",
            width = 1.65f
        )
    }
    val Bookmark by lazy {
        stroke(
            "M18.5 20.2L12 15.8L5.5 20.2V5.5C5.5 4.4 6.4 3.5 7.5 3.5H16.5C17.6 3.5 18.5 4.4 18.5 5.5V20.2Z",
            width = 1.65f
        )
    }
    val Folder by lazy {
        stroke(
            "M3 6.5A2 2 0 0 1 5 4.5H9.2C9.8 4.5 10.4 4.8 10.8 5.3L12 7H19A2 2 0 0 1 21 9V17.5A2 2 0 0 1 19 19.5H5A2 2 0 0 1 3 17.5V6.5Z",
            width = 1.65f
        )
    }
    val Background by lazy {
        stroke(
            "M4 15v-3a8 8 0 0 1 16 0v3",
            "M4.5 14h1.5a1.5 1.5 0 0 1 1.5 1.5V19A1.5 1.5 0 0 1 6 20.5H4.5A1.5 1.5 0 0 1 3 19v-3.5A1.5 1.5 0 0 1 4.5 14z",
            "M18 14h1.5a1.5 1.5 0 0 1 1.5 1.5V19a1.5 1.5 0 0 1-1.5 1.5H18a1.5 1.5 0 0 1-1.5-1.5v-3.5A1.5 1.5 0 0 1 18 14z",
            width = 1.65f
        )
    }
    val Popup by lazy { stroke("M4 6h16v12H4z", "M12 11h6v5h-6z", width = 1.65f) }
    val AddToQueue by lazy { stroke("M4 6h12M4 11h12M4 16h7", "M18 13v7M14.5 16.5h7", width = 1.65f) }
    val Save by lazy { stroke("M5 4h14v17l-7-4.5L5 21z", width = 1.65f) }
    val Share by lazy { stroke("M14 4l6 6-6 6", "M20 10h-7a8 8 0 0 0-8 8v1", width = 1.65f) }
    val Remove by lazy { stroke("M5 7h14", "M10 7V4.5h4V7", "M7 7l1 13h8l1-13", width = 1.65f) }
    val Edit by lazy { stroke("M4 20h4L19 9l-4-4L4 16z", "M13.5 6.5l4 4", width = 1.65f) }
    val Cover by lazy { stroke("M4 5h16v14H4z", "M4 16l5-5 4 4 2-2 5 5", width = 1.65f) }
    val Subscriptions by lazy {
        stroke(
            "M5 6h14M7 3.5h10",
            "M4 9h16a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1z",
            "M10.5 12.5v4.5l4-2.25z",
            width = 1.6f
        )
    }
    val AddChannel by lazy {
        stroke("M9 5.5a3.5 3.5 0 1 1 0 7a3.5 3.5 0 1 1 0-7z", "M3 20a6 6 0 0 1 12 0", "M18 8v6M15 11h6", width = 1.6f)
    }
    val Offline by lazy {
        stroke(
            "M3 9a14 14 0 0 1 18 0M6 12.5a9.5 9.5 0 0 1 12 0M9.2 16a5 5 0 0 1 5.6 0",
            "M12 19.5v.1",
            "M4 4l16 16"
        )
    }
    val Error by lazy { stroke("M12 3l9.5 16.5h-19z", "M12 10v4.5", "M12 17.2v.3") }
    val Settings by lazy {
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
            "M12 9a3 3 0 1 1 0 6a3 3 0 1 1 0-6z",
            width = 1.65f
        )
    }
    val About by lazy { stroke("M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18z", "M12 11v5.5", "M12 7.6v.1") }
    val People by lazy {
        stroke("M9 5.2a3.3 3.3 0 1 1 0 6.6a3.3 3.3 0 1 1 0-6.6z", "M3 19a6 6 0 0 1 12 0", "M16.5 5.5a3.3 3.3 0 0 1 0 6M18.5 19a6 6 0 0 0-2.5-4.9")
    }
    val Unsubscribe by lazy { stroke("M9 5.2a3.3 3.3 0 1 1 0 6.6a3.3 3.3 0 1 1 0-6.6z", "M3 19a6 6 0 0 1 12 0", "M16 11h6", width = 1.65f) }
    val Bell by lazy { stroke("M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15z", "M10 20.5a2 2 0 0 0 4 0") }
    val BellFilled by lazy {
        build(arrayOf("M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15z")) { data ->
            addPath(
                pathData = data,
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
            addPath(
                pathData = PathParser().parsePathString("M10 20.5a2 2 0 0 0 4 0").toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
    }
    val Compass by lazy { stroke("M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18z", "M15.6 8.4l-2.1 5.1-5.1 2.1 2.1-5.1z", width = 1.65f) }
    val ImportExport by lazy { stroke("M8 4v12M4.5 12.5L8 16l3.5-3.5M16 20V8M12.5 11.5L16 8l3.5 3.5") }
    val Refresh by lazy { stroke("M20 12a8 8 0 1 1-2.4-5.7", "M20 4v5h-5") }
    val FileDownload by lazy { stroke("M14 3H7a1 1 0 0 0-1 1v16a1 1 0 0 0 1 1h10a1 1 0 0 0 1-1V7z", "M14 3v4h4", "M12 11v6M9.5 14.5L12 17l2.5-2.5") }
    val Upload by lazy { stroke("M12 15V4", "M7 8.5l5-5 5 5", "M5 14v5a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-5") }
    val Link by lazy { stroke("M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1", "M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1") }
    val History by lazy { stroke("M3.5 12a8.5 8.5 0 1 0 2.6-6.1L3.5 8.5", "M3.5 4v4.5H8", "M12 7.5V12l3 2") }
    val Clock by lazy { stroke("M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18z", "M12 7.5V12l3 2", width = 1.65f) }
    val PlaylistStack by lazy { stroke("M3 6h12M3 11h12M3 16h7", "M18 12v6", "M15 15l3-3 3 3") }
    val More by lazy {
        fill(
            "M12 3.2a1.8 1.8 0 1 1 0 3.6a1.8 1.8 0 1 1 0-3.6z",
            "M12 10.2a1.8 1.8 0 1 1 0 3.6a1.8 1.8 0 1 1 0-3.6z",
            "M12 17.2a1.8 1.8 0 1 1 0 3.6a1.8 1.8 0 1 1 0-3.6z"
        )
    }
    val MoreHoriz by lazy {
        fill(
            "M5.5 10.3a1.7 1.7 0 1 1 0 3.4a1.7 1.7 0 1 1 0-3.4z",
            "M12 10.3a1.7 1.7 0 1 1 0 3.4a1.7 1.7 0 1 1 0-3.4z",
            "M18.5 10.3a1.7 1.7 0 1 1 0 3.4a1.7 1.7 0 1 1 0-3.4z"
        )
    }
    val ExternalLink by lazy {
        stroke("M14 4h6v6", "M20 4l-9 9", "M19 13v6a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1h6")
    }
    val Person by lazy {
        stroke("M12 4.5a3.5 3.5 0 1 1 0 7a3.5 3.5 0 1 1 0-7z", "M5 20a7 7 0 0 1 14 0")
    }
    val ChevronDown by lazy { stroke("M6 9.5l6 6 6-6") }
    val Globe by lazy {
        stroke(
            "M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18z",
            "M3.6 9h16.8M3.6 15h16.8",
            "M12 3a14 14 0 0 1 0 18a14 14 0 0 1 0-18z",
            width = 1.6f
        )
    }

    private fun stroke(vararg paths: String, width: Float = 1.7f): ImageVector =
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

    private inline fun build(paths: Array<out String>, addOne: ImageVector.Builder.(List<PathNode>) -> Unit): ImageVector {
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
