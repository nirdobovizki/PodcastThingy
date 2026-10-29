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

    // A standard gear: 8 teeth around a round center hole.
    val Settings: ImageVector = strokeIcon(
        "Settings",
        1.6f,
        "M9.91,4.69L10.26,2.15L13.74,2.15L14.09,4.69A7.6,7.6 0 0 1 15.68,5.35L17.74,3.81L20.19,6.26L18.65,8.32" +
            "A7.6,7.6 0 0 1 19.31,9.91L21.85,10.26L21.85,13.74L19.31,14.09A7.6,7.6 0 0 1 18.65,15.68L20.19,17.74" +
            "L17.74,20.19L15.68,18.65A7.6,7.6 0 0 1 14.09,19.31L13.74,21.85L10.26,21.85L9.91,19.31" +
            "A7.6,7.6 0 0 1 8.32,18.65L6.26,20.19L3.81,17.74L5.35,15.68A7.6,7.6 0 0 1 4.69,14.09L2.15,13.74" +
            "L2.15,10.26L4.69,9.91A7.6,7.6 0 0 1 5.35,8.32L3.81,6.26L6.26,3.81L8.32,5.35A7.6,7.6 0 0 1 9.91,4.69z",
        "M12,8.8a3.2,3.2 0 1 0 0,6.4a3.2,3.2 0 1 0 0,-6.4z",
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

    val Close: ImageVector = strokeIcon("Close", 2f, "M6,6L18,18M18,6L6,18")

    /** An arrow down onto a line: bringing something into the app. */
    val Import: ImageVector = strokeIcon("Import", 1.8f, "M12,15V4M12,15L7.5,10.5M12,15L16.5,10.5M5,19.5h14")

    /** An arrow up from a line: sending something out of the app. */
    val Export: ImageVector = strokeIcon("Export", 1.8f, "M12,4v11M12,4L7.5,8.5M12,4L16.5,8.5M5,19.5h14")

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

    val Play: ImageVector = fillIcon("Play", "M7,5v14l13,-7z")

    val Pause: ImageVector = fillIcon("Pause", "M6,5h4v14h-4z", "M14,5h4v14h-4z")

    val PreviousEpisode: ImageVector = fillIcon("PreviousEpisode", "M4,5h2.6v14h-2.6z", "M20,5v14L8,12z")

    val NextEpisode: ImageVector = fillIcon("NextEpisode", "M4,5v14l12,-7z", "M17.4,5h2.6v14h-2.6z")

    val SkipBack: ImageVector = strokeIcon("SkipBack", 1.8f, "M5,12a7,7 0 1 0 2.2,-5.1", "M4,4v4h4")

    val SkipForward: ImageVector = strokeIcon("SkipForward", 1.8f, "M19,12a7,7 0 1 1 -2.2,-5.1", "M20,4v4h-4")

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
