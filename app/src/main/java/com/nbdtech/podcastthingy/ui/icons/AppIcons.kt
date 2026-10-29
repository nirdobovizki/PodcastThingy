package com.nbdtech.podcastthingy.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// Path data matches the icons on the design canvas (24x24 viewport).
object AppIcons {

    val Podcasts: ImageVector = strokeIcon(
        "Podcasts",
        1.8f,
        "M5,3.5h4a1.5,1.5 0 0 1 1.5,1.5v4a1.5,1.5 0 0 1 -1.5,1.5h-4a1.5,1.5 0 0 1 -1.5,-1.5v-4a1.5,1.5 0 0 1 1.5,-1.5z",
        "M15,3.5h4a1.5,1.5 0 0 1 1.5,1.5v4a1.5,1.5 0 0 1 -1.5,1.5h-4a1.5,1.5 0 0 1 -1.5,-1.5v-4a1.5,1.5 0 0 1 1.5,-1.5z",
        "M5,13.5h4a1.5,1.5 0 0 1 1.5,1.5v4a1.5,1.5 0 0 1 -1.5,1.5h-4a1.5,1.5 0 0 1 -1.5,-1.5v-4a1.5,1.5 0 0 1 1.5,-1.5z",
        "M15,13.5h4a1.5,1.5 0 0 1 1.5,1.5v4a1.5,1.5 0 0 1 -1.5,1.5h-4a1.5,1.5 0 0 1 -1.5,-1.5v-4a1.5,1.5 0 0 1 1.5,-1.5z",
    )

    val DownloadNow: ImageVector = strokeIcon(
        "DownloadNow",
        1.9f,
        "M12,4v11M12,15L7.5,10.5M12,15L16.5,10.5M5,19.5h14",
    )

    val Settings: ImageVector = strokeIcon(
        "Settings",
        1.6f,
        "M12,15.5a3.5,3.5 0 1 0 0,-7a3.5,3.5 0 0 0 0,7z",
        "M19.4,13.5a7.5,7.5 0 0 0 0,-3l1.7,-1.3l-1.5,-2.6l-2,0.6a7.6,7.6 0 0 0 -2.6,-1.5l-0.3,-2.1h-3l-0.3,2.1a7.6,7.6 0 0 0 -2.6,1.5l-2,-0.6l-1.5,2.6L6,10.5a7.5,7.5 0 0 0 0,3l-1.7,1.3l1.5,2.6l2,-0.6c0.75,0.66 1.63,1.17 2.6,1.5l0.3,2.1h3l0.3,-2.1a7.6,7.6 0 0 0 2.6,-1.5l2,0.6l1.5,-2.6l-1.7,-1.3z",
    )

    val Back: ImageVector = strokeIcon("Back", 2f, "M15,5L7,12L15,19")

    val Add: ImageVector = strokeIcon("Add", 2.4f, "M12,5v14M5,12h14")

    val Search: ImageVector = strokeIcon(
        "Search",
        1.8f,
        "M11,4a7,7 0 1 0 0,14a7,7 0 1 0 0,-14z",
        "M20,20L15.7,15.7",
    )

    val Check: ImageVector = strokeIcon("Check", 2.2f, "M5,12L10,17L19,6")

    val Warning: ImageVector = strokeIcon(
        "Warning",
        1.6f,
        "M12,9v4M12,17h0.01",
        "M10.3,3.9L2.7,17.1A1.5,1.5 0 0 0 4,19.3h16a1.5,1.5 0 0 0 1.3,-2.2L13.7,3.9a1.5,1.5 0 0 0 -2.6,0z",
    )

    val MarkNotPlayed: ImageVector = strokeIcon(
        "MarkNotPlayed",
        1.8f,
        "M4,12a8,8 0 1 0 2.4,-5.7",
        "M4,4v4.5h4.5",
    )

    /** The generic cover for podcasts and episodes without one. */
    val Microphone: ImageVector = strokeIcon(
        "Microphone",
        1.5f,
        "M12,15a3.5,3.5 0 0 0 3.5,-3.5V6a3.5,3.5 0 0 0 -7,0v5.5A3.5,3.5 0 0 0 12,15z",
        "M6.5,11a5.5,5.5 0 0 0 11,0M12,18.5V21",
    )

    val EmptyQueue: ImageVector = strokeIcon("EmptyQueue", 1.8f, "M4,7h16M4,12h16M4,17h9")

    val MoreOptions: ImageVector = fillIcon(
        "MoreOptions",
        "M12,3.2a1.8,1.8 0 1 0 0,3.6a1.8,1.8 0 1 0 0,-3.6z",
        "M12,10.2a1.8,1.8 0 1 0 0,3.6a1.8,1.8 0 1 0 0,-3.6z",
        "M12,17.2a1.8,1.8 0 1 0 0,3.6a1.8,1.8 0 1 0 0,-3.6z",
    )

    val NotInterested: ImageVector = fillIcon(
        "NotInterested",
        "M3,5v14l7,-7z",
        "M11,5v14l7,-7z",
        "M19,5h2v14h-2z",
    )

    private fun strokeIcon(name: String, strokeWidth: Float, vararg paths: String): ImageVector {
        val builder = newBuilder(name)
        for (path in paths) {
            builder.addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }

    private fun fillIcon(name: String, vararg paths: String): ImageVector {
        val builder = newBuilder(name)
        for (path in paths) {
            builder.addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
        }
        return builder.build()
    }

    private fun newBuilder(name: String) = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )
}
