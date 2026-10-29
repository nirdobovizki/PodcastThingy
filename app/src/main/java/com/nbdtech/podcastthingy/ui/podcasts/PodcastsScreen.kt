package com.nbdtech.podcastthingy.ui.podcasts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.db.PodcastEntity
import com.nbdtech.podcastthingy.data.db.PodcastListItem
import com.nbdtech.podcastthingy.ui.common.CoverArt
import com.nbdtech.podcastthingy.ui.common.PlaceholderMessage
import com.nbdtech.podcastthingy.ui.common.ScreenHeader
import com.nbdtech.podcastthingy.ui.icons.AppIcons
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val latestDateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

private const val NO_MENU_OPEN = -1L

@Composable
fun PodcastsScreen(
    podcasts: List<PodcastListItem>,
    onBack: () -> Unit,
    onDownloadNow: () -> Unit,
    onAddPodcast: () -> Unit,
    onOpenEpisodeList: (podcastId: Long) -> Unit,
    onSkipQueued: (podcastId: Long) -> Unit,
    onUnsubscribe: (podcastId: Long) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // One row's menu is open at a time.
    var openMenuPodcastId by rememberSaveable { mutableStateOf(NO_MENU_OPEN) }
    var confirmingUnsubscribe: PodcastEntity? by remember { mutableStateOf(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.podcasts), onBack = onBack) {
            IconButton(onClick = onDownloadNow) {
                Icon(AppIcons.DownloadNow, stringResource(R.string.download_now), Modifier.size(26.dp))
            }
            IconButton(onClick = onAddPodcast) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(colors.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Add,
                        stringResource(R.string.add_podcast),
                        Modifier.size(18.dp),
                        tint = colors.onPrimary,
                    )
                }
            }
        }
        if (podcasts.isEmpty()) {
            PlaceholderMessage(stringResource(R.string.no_subscriptions))
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(podcasts, key = { it.podcast.id }) { item ->
                    val podcastId = item.podcast.id
                    PodcastRow(
                        item = item,
                        menuOpen = openMenuPodcastId == podcastId,
                        onClick = { onOpenEpisodeList(podcastId) },
                        onToggleMenu = {
                            openMenuPodcastId = if (openMenuPodcastId == podcastId) NO_MENU_OPEN else podcastId
                        },
                        onSkipQueued = {
                            openMenuPodcastId = NO_MENU_OPEN
                            onSkipQueued(podcastId)
                        },
                        onUnsubscribe = { confirmingUnsubscribe = item.podcast },
                    )
                }
            }
        }
    }

    val podcast = confirmingUnsubscribe
    if (podcast != null) {
        UnsubscribeDialog(
            podcastTitle = podcast.title,
            onCancel = { confirmingUnsubscribe = null },
            onConfirm = {
                confirmingUnsubscribe = null
                openMenuPodcastId = NO_MENU_OPEN
                onUnsubscribe(podcast.id)
            },
        )
    }
}

@Composable
private fun PodcastRow(
    item: PodcastListItem,
    menuOpen: Boolean,
    onClick: () -> Unit,
    onToggleMenu: () -> Unit,
    onSkipQueued: () -> Unit,
    onUnsubscribe: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val podcast = item.podcast
    Column {
        Row(
            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onClick)
                    .padding(start = 20.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverArt(podcast.artworkUrl, size = 56.dp, cornerRadius = 12.dp)
                Column(modifier = Modifier.padding(start = 14.dp)) {
                    Text(
                        text = podcast.title,
                        color = colors.onBackground,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = latestEpisodeText(item.latestEpisodeAt),
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                    if (podcast.feedUpdateFailed) ErrorLine(stringResource(R.string.podcast_feed_update_failed))
                    if (podcast.downloadFailed) ErrorLine(stringResource(R.string.podcast_download_failed))
                }
            }
            IconButton(onClick = onToggleMenu) {
                Icon(
                    AppIcons.MoreOptions,
                    stringResource(R.string.podcast_more_options, podcast.title),
                    Modifier.size(20.dp),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
        if (menuOpen) {
            Column(modifier = Modifier.padding(start = 90.dp, end = 20.dp, bottom = 10.dp)) {
                MenuItem(stringResource(R.string.skip_all_queued), colors.onBackground, onSkipQueued)
                MenuItem(stringResource(R.string.unsubscribe_menu), colors.error, onUnsubscribe)
            }
        }
        HorizontalDivider(color = colors.surfaceVariant)
    }
}

@Composable
private fun latestEpisodeText(latestEpisodeAt: Long?): String {
    if (latestEpisodeAt == null) return stringResource(R.string.podcast_no_episodes)
    val date = latestDateFormatter.format(Instant.ofEpochMilli(latestEpisodeAt).atZone(ZoneId.systemDefault()))
    return stringResource(R.string.podcast_latest, date)
}

@Composable
private fun ErrorLine(text: String) {
    val color = MaterialTheme.colorScheme.error
    Row(modifier = Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(AppIcons.Warning, contentDescription = null, Modifier.size(13.dp), tint = color)
        Text(
            text = text,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

@Composable
private fun MenuItem(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun UnsubscribeDialog(podcastTitle: String, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.unsubscribe_title, podcastTitle)) },
        text = { Text(stringResource(R.string.unsubscribe_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.unsubscribe), color = colors.error, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.cancel), color = colors.onSurfaceVariant, fontWeight = FontWeight.Bold)
            }
        },
    )
}
