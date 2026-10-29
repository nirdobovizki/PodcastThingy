package com.nbdtech.podcastthingy.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import com.nbdtech.podcastthingy.ui.icons.AppIcons
import com.nbdtech.podcastthingy.ui.theme.CoverPlaceholderDark
import com.nbdtech.podcastthingy.ui.theme.CoverPlaceholderLight
import com.nbdtech.podcastthingy.ui.theme.PlaceholderIcon
import java.io.File

private const val ICON_SIZE_FRACTION = 0.4f

/** The saved cover file when there is one, else the cover's URL, else null (the generic cover). */
fun coverModel(coverPath: String?, artworkUrl: String?): Any? = coverPath?.let { File(it) } ?: artworkUrl

/**
 * A cover image. [model] is a saved file, a URL, or null. The generic cover (a microphone on a dark square) shows
 * underneath, so it's what you see when there is no image, while it loads, and when it can't be loaded.
 */
@Composable
fun CoverArt(model: Any?, size: Dp, cornerRadius: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Brush.linearGradient(listOf(CoverPlaceholderLight, CoverPlaceholderDark))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            AppIcons.Microphone,
            contentDescription = null,
            modifier = Modifier.size(size * ICON_SIZE_FRACTION),
            tint = PlaceholderIcon,
        )
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
