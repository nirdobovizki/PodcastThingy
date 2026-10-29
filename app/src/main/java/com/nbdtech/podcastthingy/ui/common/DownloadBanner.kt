package com.nbdtech.podcastthingy.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.download.DownloadProgress
import com.nbdtech.podcastthingy.ui.icons.AppIcons
import com.nbdtech.podcastthingy.ui.theme.BannerBackground
import com.nbdtech.podcastthingy.ui.theme.BannerTrack

private const val FULL_PERCENT = 100f

// Shown while a download run is going: at the top of the Player, at the bottom of other screens.
@Composable
fun DownloadBanner(progress: DownloadProgress, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val label = if (progress.checkingFeeds) {
        stringResource(R.string.banner_checking_feeds, progress.current, progress.total, progress.podcastTitle)
    } else {
        stringResource(R.string.banner_downloading, progress.current, progress.total, progress.podcastTitle)
    }
    val percent = progress.percent
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(BannerBackground, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.DownloadNow, contentDescription = null, Modifier.size(18.dp), tint = colors.primary)
            Text(
                text = label,
                color = colors.onBackground,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
            )
            if (percent != null) {
                Text(stringResource(R.string.banner_percent, percent), color = colors.onSurfaceVariant, fontSize = 12.sp)
            }
        }
        val barModifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .height(4.dp)
        when {
            // While checking feeds the bar shows feeds done so far.
            progress.checkingFeeds -> LinearProgressIndicator(
                progress = { (progress.current - 1).toFloat() / progress.total },
                modifier = barModifier,
                color = colors.primary,
                trackColor = BannerTrack,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            percent != null -> LinearProgressIndicator(
                progress = { percent / FULL_PERCENT },
                modifier = barModifier,
                color = colors.primary,
                trackColor = BannerTrack,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            // The file size isn't known.
            else -> LinearProgressIndicator(
                modifier = barModifier,
                color = colors.primary,
                trackColor = BannerTrack,
                gapSize = 0.dp,
            )
        }
    }
}
