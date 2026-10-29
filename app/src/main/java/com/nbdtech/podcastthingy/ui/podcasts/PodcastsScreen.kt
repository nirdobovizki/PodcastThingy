package com.nbdtech.podcastthingy.ui.podcasts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.db.PodcastEntity
import com.nbdtech.podcastthingy.data.db.PodcastListItem
import com.nbdtech.podcastthingy.ui.common.CoverArt
import com.nbdtech.podcastthingy.ui.common.coverModel
import com.nbdtech.podcastthingy.ui.common.PlaceholderMessage
import com.nbdtech.podcastthingy.ui.common.ScreenHeader
import com.nbdtech.podcastthingy.ui.icons.AppIcons
import com.nbdtech.podcastthingy.ui.theme.PopupBackground
import com.nbdtech.podcastthingy.ui.theme.PopupText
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
    var confirmingSkip: PodcastEntity? by remember { mutableStateOf(null) }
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
                        onOpenMenu = { openMenuPodcastId = podcastId },
                        onCloseMenu = { openMenuPodcastId = NO_MENU_OPEN },
                        onSkipQueued = {
                            openMenuPodcastId = NO_MENU_OPEN
                            confirmingSkip = item.podcast
                        },
                        onUnsubscribe = {
                            openMenuPodcastId = NO_MENU_OPEN
                            confirmingUnsubscribe = item.podcast
                        },
                    )
                }
            }
        }
    }

    val skipPodcast = confirmingSkip
    if (skipPodcast != null) {
        ConfirmDialog(
            title = stringResource(R.string.skip_queued_title, skipPodcast.title),
            message = stringResource(R.string.skip_queued_message),
            confirmLabel = stringResource(R.string.skip_queued_confirm),
            onCancel = { confirmingSkip = null },
            onConfirm = {
                confirmingSkip = null
                onSkipQueued(skipPodcast.id)
            },
        )
    }
    val unsubscribePodcast = confirmingUnsubscribe
    if (unsubscribePodcast != null) {
        ConfirmDialog(
            title = stringResource(R.string.unsubscribe_title, unsubscribePodcast.title),
            message = stringResource(R.string.unsubscribe_message),
            confirmLabel = stringResource(R.string.unsubscribe),
            onCancel = { confirmingUnsubscribe = null },
            onConfirm = {
                confirmingUnsubscribe = null
                onUnsubscribe(unsubscribePodcast.id)
            },
        )
    }
}

@Composable
private fun PodcastRow(
    item: PodcastListItem,
    menuOpen: Boolean,
    onClick: () -> Unit,
    onOpenMenu: () -> Unit,
    onCloseMenu: () -> Unit,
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
                CoverArt(coverModel(podcast.coverPath, podcast.artworkUrl), size = 56.dp, cornerRadius = 12.dp)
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
            // The popup menu is anchored to the ⋮ button.
            Box {
                IconButton(onClick = onOpenMenu) {
                    Icon(
                        AppIcons.MoreOptions,
                        stringResource(R.string.podcast_more_options, podcast.title),
                        Modifier.size(20.dp),
                        tint = colors.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = onCloseMenu,
                    containerColor = PopupBackground,
                    // Without a border the popup blends into the dark list behind it.
                    border = BorderStroke(1.dp, colors.onSurfaceVariant),
                ) {
                    MenuItem(stringResource(R.string.skip_all_queued), onSkipQueued)
                    MenuItem(stringResource(R.string.unsubscribe_menu), onUnsubscribe)
                }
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
private fun MenuItem(label: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, color = PopupText, fontSize = 14.sp) },
        onClick = onClick,
    )
}

// Both row actions change things that are hard to undo, so each asks first.
@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = colors.error, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.cancel), color = colors.onSurfaceVariant, fontWeight = FontWeight.Bold)
            }
        },
    )
}
