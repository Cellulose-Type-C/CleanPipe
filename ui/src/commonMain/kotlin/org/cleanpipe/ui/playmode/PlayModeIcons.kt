package org.cleanpipe.ui.playmode

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Bold Spotify-weight glyphs for Play Mode, drawn cleanly on a 24x24 viewport. */
internal object PlayModeIcons {
    val ChevronDown by lazy { stroke("M5 9l7 7 7-7", width = 2.35f) }
    val MoreHoriz by lazy {
        fill(
            "M5 12m-1.85 0a1.85 1.85 0 1 0 3.7 0a1.85 1.85 0 1 0 -3.7 0",
            "M12 12m-1.85 0a1.85 1.85 0 1 0 3.7 0a1.85 1.85 0 1 0 -3.7 0",
            "M19 12m-1.85 0a1.85 1.85 0 1 0 3.7 0a1.85 1.85 0 1 0 -3.7 0"
        )
    }
    val Plus by lazy { stroke("M12 4.5v15M4.5 12h15", width = 2.35f) }
    val Heart by lazy {
        stroke(
            "M20.8 5.6C18.5 3.3 14.8 3.7 12 6.5C9.2 3.7 5.5 3.3 3.2 5.6" +
                "C0.8 8 2 12 4 14L12 21L20 14C22 12 23.2 8 20.8 5.6Z",
            width = 2.25f
        )
    }
    val HeartFilled by lazy {
        fill(
            "M20.8 5.6C18.5 3.3 14.8 3.7 12 6.5C9.2 3.7 5.5 3.3 3.2 5.6" +
                "C0.8 8 2 12 4 14L12 21L20 14C22 12 23.2 8 20.8 5.6Z"
        )
    }
    val Shuffle by lazy {
        stroke(
            "M3 7h3.2c2 0 3.4 1.2 4.8 3.5l2 3c1.4 2.3 2.8 3.5 4.8 3.5H21",
            "M18 14l3 3-3 3",
            "M3 17h3.2c1.4 0 2.5-.6 3.5-1.8",
            "M14.3 8.8c1-1.2 2.1-1.8 3.5-1.8H21",
            "M18 4l3 3-3 3",
            width = 2.2f
        )
    }
    val Previous by lazy {
        fill(
            "M4.5 5H7.2V19H4.5Z",
            "M19.2 5.8C19.2 4.9 18.2 4.4 17.4 4.9L8.3 11.1C7.6 11.5 7.6 12.5 8.3 12.9L17.4 19.1C18.2 19.6 19.2 19.1 19.2 18.2Z"
        )
    }
    val Next by lazy {
        fill(
            "M4.8 5.8C4.8 4.9 5.8 4.4 6.6 4.9L15.7 11.1C16.4 11.5 16.4 12.5 15.7 12.9L6.6 19.1C5.8 19.6 4.8 19.1 4.8 18.2Z",
            "M16.8 5H19.5V19H16.8Z"
        )
    }
    val Play by lazy { fill("M6.5 4.2V19.8L20 12Z") }
    val Pause by lazy { fill("M6 4.5H10V19.5H6Z", "M14 4.5H18V19.5H14Z") }
    val Replay by lazy {
        fill(
            "M12 5V1L7 6l5 5V7c3.31 0 6 2.69 6 6s-2.69 6-6 6-6-2.69-6-6H4c0 4.42 3.58 8 8 8s8-3.58 " +
                "8-8-3.58-8-8-8z"
        )
    }
    val Repeat by lazy {
        stroke(
            "M4 9.5V7.5C4 5.6 5.6 4.5 7.5 4.5H20M17 1.8L20 4.5L17 7.2M20 14.5V16.5C20 18.4 18.4 19.5 16.5 19.5H4M7 16.8L4 19.5L7 22.2",
            width = 2.2f
        )
    }
    val RepeatOne by lazy {
        stroke(
            "M4 9.5V7.5C4 5.6 5.6 4.5 7.5 4.5H20M17 1.8L20 4.5L17 7.2M20 14.5V16.5C20 18.4 18.4 19.5 16.5 19.5H4M7 16.8L4 19.5L7 22.2",
            "M11 9.8L12.6 9V15",
            width = 2.2f
        )
    }
    val Cast by lazy {
        stroke(
            "M3 5H21V19H14",
            "M3 19.5A1.5 1.5 0 0 1 4.5 21",
            "M3 15A6 6 0 0 1 9 21",
            "M3 10.5A10.5 10.5 0 0 1 13.5 21",
            width = 2.2f
        )
    }
    val Lyrics by lazy {
        stroke(
            "M9.5 6.5a3.5 3.5 0 1 1 5 5l-5.8 5.8a1.8 1.8 0 0 1-2.6-2.6l5.8-5.8",
            "M13 18.5h7M15.5 14.5h4.5",
            width = 2.15f
        )
    }
    val Share by lazy {
        stroke(
            "M12 3.5v11.5",
            "M7.8 7.5L12 3.5l4.2 4",
            "M5 13.5v5a1.5 1.5 0 0 0 1.5 1.5h11a1.5 1.5 0 0 0 1.5-1.5v-5",
            width = 2.2f
        )
    }
    val Queue by lazy {
        stroke("M3.5 5.5H20.5M3.5 11.5H20.5M3.5 17.5H13M17 14.8L21 17.8L17 20.8", width = 2.2f)
    }
    val Speed by lazy {
        stroke("M4 18A9 9 0 1 1 20 18M12 13L17 8M8 19H16", width = 2.2f)
    }
    val Headphones by lazy {
        fill(
            "M4 13V11A8 8 0 0 1 20 11V13H18V11A6 6 0 0 0 6 11V13Z",
            "M3 12H7V20H3Z",
            "M17 12H21V20H17Z"
        )
    }
    val Radio by lazy {
        stroke(
            "M12 12m-1.6 0a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0",
            "M8.5 8.5a5 5 0 0 0 0 7",
            "M15.5 8.5a5 5 0 0 1 0 7",
            "M5.5 5.5a9.2 9.2 0 0 0 0 13",
            "M18.5 5.5a9.2 9.2 0 0 1 0 13",
            width = 2.15f
        )
    }
    val Jam by lazy {
        stroke(
            "M9 11a3 3 0 1 0 0-6a3 3 0 0 0 0 6z",
            "M16.5 11.5a2.5 2.5 0 1 0 0-5a2.5 2.5 0 0 0 0 5z",
            "M3.5 19c0-2.8 2.4-4.5 5.5-4.5s5.5 1.7 5.5 4.5",
            "M15 14.7c2.4.2 4.5 1.6 4.5 4.3",
            width = 2.15f
        )
    }
    val Copy by lazy {
        stroke(
            "M9 9h10v11H9z",
            "M5 15H4V5h10v1",
            width = 2.15f
        )
    }
    val QrCode by lazy {
        stroke(
            "M4 4h6v6H4z",
            "M14 4h6v6h-6z",
            "M4 14h6v6H4z",
            "M14 14h2v2h-2z",
            "M18 14h2v2h-2z",
            "M14 18h2v2h-2z",
            "M18 18h2v2h-2z",
            width = 2.0f
        )
    }
    val ArrowUp by lazy { stroke("M12 19V5M6 11l6-6 6 6", width = 2.2f) }
    val ArrowDown by lazy { stroke("M12 5v14M6 13l6 6 6-6", width = 2.2f) }
    val Lock by lazy {
        stroke(
            "M6 11h12v9H6z",
            "M8.5 11V8a3.5 3.5 0 0 1 7 0v3",
            width = 2.1f
        )
    }
    val Close by lazy { stroke("M6 6l12 12M18 6L6 18", width = 2.2f) }

    private fun stroke(vararg paths: String, width: Float = 2.2f): ImageVector =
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
        addOne: ImageVector.Builder.(List<PathNode>) -> Unit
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
