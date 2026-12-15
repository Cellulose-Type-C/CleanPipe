package org.cleanpipe.ui.playmode

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The player's own glyphs, drawn from the same 24x24 paths as the design. */
internal object PlayModeIcons {
    val ChevronDown by lazy { stroke("M5 9l7 7 7-7", width = 1.8f) }
    val Heart by lazy {
        stroke(
            "M20.8 5.6C18.5 3.3 14.8 3.7 12 6.5C9.2 3.7 5.5 3.3 3.2 5.6" +
                "C0.8 8 2 12 4 14L12 21L20 14C22 12 23.2 8 20.8 5.6Z",
            width = 1.8f
        )
    }
    val HeartFilled by lazy {
        fill(
            "M20.8 5.6C18.5 3.3 14.8 3.7 12 6.5C9.2 3.7 5.5 3.3 3.2 5.6" +
                "C0.8 8 2 12 4 14L12 21L20 14C22 12 23.2 8 20.8 5.6Z"
        )
    }
    val Previous by lazy {
        fill("M5 5H7V19H5Z", "M19 6Q19 5 18 5.7L9.5 11Q8 12 9.5 13L18 18.3Q19 19 19 18Z")
    }
    val Next by lazy { fill("M6 5L16 12L6 19Z", "M17 5H20V19H17Z") }
    val Play by lazy { fill("M5 4V20L19 12Z") }
    val Pause by lazy { fill("M7 5H10V19H7Z", "M14 5H17V19H14Z") }
    val Replay by lazy {
        fill(
            "M12 5V1L7 6l5 5V7c3.31 0 6 2.69 6 6s-2.69 6-6 6-6-2.69-6-6H4c0 4.42 3.58 8 8 8s8-3.58 " +
                "8-8-3.58-8-8-8z"
        )
    }
    val Repeat by lazy {
        stroke(
            "M4 9V7C4 5 6 4 8 4H20M17 1L20 4L17 7M20 15V17C20 19 18 20 16 20H4M7 17L4 20L7 23",
            width = 1.8f
        )
    }
    val RepeatOne by lazy {
        stroke(
            "M4 9V7C4 5 6 4 8 4H20M17 1L20 4L17 7M20 15V17C20 19 18 20 16 20H4M7 17L4 20L7 23",
            "M11 9.5L12.5 9V15",
            width = 1.8f
        )
    }
    val Cast by lazy {
        stroke(
            "M3 5H21V19H14",
            "M3 19.5A1.5 1.5 0 0 1 4.5 21",
            "M3 15A6 6 0 0 1 9 21",
            "M3 10.5A10.5 10.5 0 0 1 13.5 21",
            width = 1.8f
        )
    }
    val Queue by lazy {
        stroke("M4 5H20M4 11H20M4 17H13M17 15L21 18L17 21", width = 1.8f)
    }
    val Speed by lazy {
        stroke("M4 18A9 9 0 1 1 20 18M12 13L17 8M8 19H16", width = 1.8f)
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
            "M12 12m-1.5 0a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0",
            "M8.5 8.5a5 5 0 0 0 0 7",
            "M15.5 8.5a5 5 0 0 1 0 7",
            "M5.5 5.5a9.2 9.2 0 0 0 0 13",
            "M18.5 5.5a9.2 9.2 0 0 1 0 13",
            width = 1.75f
        )
    }
    val Jam by lazy {
        stroke(
            "M9 11a3 3 0 1 0 0-6a3 3 0 0 0 0 6z",
            "M16.5 11.5a2.5 2.5 0 1 0 0-5a2.5 2.5 0 0 0 0 5z",
            "M3.5 19c0-2.8 2.4-4.5 5.5-4.5s5.5 1.7 5.5 4.5",
            "M15 14.7c2.4.2 4.5 1.6 4.5 4.3",
            width = 1.75f
        )
    }
    val Copy by lazy {
        stroke(
            "M9 9h10v11H9z",
            "M5 15H4V5h10v1",
            width = 1.75f
        )
    }

    private fun stroke(vararg paths: String, width: Float = 2f): ImageVector =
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
