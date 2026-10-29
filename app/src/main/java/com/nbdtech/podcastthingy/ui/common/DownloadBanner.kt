package com.nbdtech.podcastthingy.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.nbdtech.podcastthingy.data.download.DownloadResult
import com.nbdtech.podcastthingy.data.download.DownloadRules
import com.nbdtech.podcastthingy.data.download.NightlyOutcome
import com.nbdtech.podcastthingy.ui.icons.AppIcons
import com.nbdtech.podcastthingy.ui.theme.BannerBackground
import com.nbdtech.podcastthingy.ui.theme.BannerTrack
import com.nbdtech.podcastthingy.ui.theme.ErrorBannerBackground
import com.nbdtech.podcastthingy.ui.theme.ErrorBannerIcon

private const val FULL_PERCENT = 100

/**
 * Shown while a download run is going: at the top of the Player, at the bottom of other screens. Lines: what is
 * happening, the episode (or, while updating feeds, the podcast), the progress bar, then the percent and Cancel.
 */
@Composable
fun DownloadBanner(progress: DownloadProgress, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val title: String
    val detail: String
    if (progress.checkingFeeds) {
        title = stringResource(R.string.banner_updating_feeds, progress.current, progress.total)
        detail = progress.podcastTitle
    } else {
        title = stringResource(R.string.banner_downloading, progress.current, progress.total, progress.podcastTitle)
        detail = progress.episodeTitle
    }
    // While updating feeds, the bar and percent show feeds done so far.
    val percent = if (progress.checkingFeeds) (progress.current - 1) * FULL_PERCENT / progress.total else progress.percent
    BannerLayout(title, detail, percent, stringResource(R.string.cancel), onCancel, modifier)
}

/**
 * Shown, in place of the progress banner, when a full download found nothing to download: "No new episodes", or
 * "Download error" when no feed could be updated. The bar is full; Close replaces Cancel.
 */
@Composable
fun DownloadResultBanner(result: DownloadResult, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val title = stringResource(if (result.feedsFailed) R.string.banner_download_error else R.string.banner_no_new_episodes)
    BannerLayout(title, detail = "", FULL_PERCENT, stringResource(R.string.close), onClose, modifier)
}

/** Why last night's download needs attention; on the Player only. X dismisses it. */
@Composable
fun NightlyErrorBanner(outcome: NightlyOutcome, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val text = when (outcome) {
        NightlyOutcome.SKIPPED -> stringResource(R.string.nightly_skipped)
        NightlyOutcome.STOPPED -> stringResource(R.string.nightly_stopped, DownloadRules.MIN_FREE_GIGABYTES)
        NightlyOutcome.HAD_ERRORS -> stringResource(R.string.nightly_had_errors)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(ErrorBannerBackground, RoundedCornerShape(12.dp))
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Warning, contentDescription = null, Modifier.size(18.dp), tint = ErrorBannerIcon)
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp, top = 8.dp, bottom = 8.dp),
        )
        IconButton(onClick = onDismiss) {
            Icon(AppIcons.Close, stringResource(R.string.dismiss), Modifier.size(18.dp))
        }
    }
}

/** [percent] null shows a moving bar, for downloads of unknown size. */
@Composable
private fun BannerLayout(
    title: String,
    detail: String,
    percent: Int?,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(BannerBackground, RoundedCornerShape(12.dp))
            .padding(start = 16.dp, end = 4.dp, top = 12.dp),
    ) {
        Row(modifier = Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.DownloadNow, contentDescription = null, Modifier.size(18.dp), tint = colors.primary)
            Text(
                text = title,
                color = colors.onBackground,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        // Lines up with the icon and the bar, not with the first line's text.
        Text(
            text = detail,
            color = colors.onBackground,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp, end = 12.dp),
        )
        val barModifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, end = 12.dp)
            .height(4.dp)
        if (percent != null) {
            LinearProgressIndicator(
                progress = { percent.toFloat() / FULL_PERCENT },
                modifier = barModifier,
                color = colors.primary,
                trackColor = BannerTrack,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        } else {
            // The file size isn't known.
            LinearProgressIndicator(
                modifier = barModifier,
                color = colors.primary,
                trackColor = BannerTrack,
                gapSize = 0.dp,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (percent != null) {
                Text(stringResource(R.string.banner_percent, percent), color = colors.onSurfaceVariant, fontSize = 12.sp)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(actionLabel, color = colors.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
