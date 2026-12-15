package org.cleanpipe.search.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The screen's icons, drawn from the same 24×24 stroke paths as the design mockup. Stroke icons
 * are tinted by `Icon(tint = …)` like any other vector.
 */
internal object SearchIcons {
    val Back by lazy { stroke("M19 12H5M11 6l-6 6 6 6") }
    val Close by lazy { stroke("M6 6l12 12M18 6L6 18") }
    val Mic by lazy {
        stroke("M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3z", "M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21")
    }
    val History by lazy { stroke("M3.5 12a8.5 8.5 0 1 0 2.6-6.1L3.5 8.5", "M3.5 4v4.5H8", "M12 7.5V12l3 2") }
    val Search by lazy { stroke("M11 4.5a6.5 6.5 0 1 1 0 13a6.5 6.5 0 1 1 0-13z", "M16 16l4.5 4.5") }
    val Insert by lazy { stroke("M17 17L7 7M7 15V7h8") }
    val Filters by lazy {
        stroke(
            "M4 7h9M17 7h3M4 17h3M11 17h9",
            "M15 5a2 2 0 1 1 0 4a2 2 0 1 1 0-4z",
            "M9 15a2 2 0 1 1 0 4a2 2 0 1 1 0-4z"
        )
    }
    val PlaylistStack by lazy { stroke("M3 6h12M3 11h12M3 16h7", "M18 12v6", "M15 15l3-3 3 3") }
    val NoResults by lazy {
        stroke("M11 4.5a6.5 6.5 0 1 1 0 13a6.5 6.5 0 1 1 0-13z", "M16 16l4.5 4.5", "M9 9l4 4M13 9l-4 4", width = 1.8f)
    }
    val Error by lazy { stroke("M12 3l9.5 16.5h-19z", "M12 10v4.5", "M12 17.2v.3") }
    val Retry by lazy { stroke("M20 12a8 8 0 1 1-2.4-5.7", "M20 4v5h-5") }
    val Verified by lazy { stroke("M5 12.5l4.5 4.5L19 7.5", width = 2.0f) }
    val More by lazy {
        fill(
            "M12 3.2a1.8 1.8 0 1 1 0 3.6a1.8 1.8 0 1 1 0-3.6z",
            "M12 10.2a1.8 1.8 0 1 1 0 3.6a1.8 1.8 0 1 1 0-3.6z",
            "M12 17.2a1.8 1.8 0 1 1 0 3.6a1.8 1.8 0 1 1 0-3.6z"
        )
    }
    val MoreHoriz by lazy {
        fill(
            "M5 10.3a1.7 1.7 0 1 1 0 3.4a1.7 1.7 0 1 1 0-3.4z",
            "M12 10.3a1.7 1.7 0 1 1 0 3.4a1.7 1.7 0 1 1 0-3.4z",
            "M19 10.3a1.7 1.7 0 1 1 0 3.4a1.7 1.7 0 1 1 0-3.4z"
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
