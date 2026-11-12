package com.nbdtech.podcastthingy.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.db.EpisodeEntity
import com.nbdtech.podcastthingy.data.feed.ParsedEpisode
import com.nbdtech.podcastthingy.data.search.SearchResult
import com.nbdtech.podcastthingy.ui.common.BackButton
import com.nbdtech.podcastthingy.ui.common.CoverArt
import com.nbdtech.podcastthingy.ui.common.EpisodeDownloadButton
import com.nbdtech.podcastthingy.ui.common.ScreenHeader
import com.nbdtech.podcastthingy.ui.icons.AppIcons
import com.nbdtech.podcastthingy.ui.theme.Divider
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** [warnOffWifi] runs what it's given, after warning first when it would download over mobile data. */
@Composable
fun SearchScreen(viewModel: SearchViewModel, warnOffWifi: (() -> Unit) -> Unit, onBack: () -> Unit) {
    val subscribedFeedUrls by viewModel.subscribedFeedUrls.collectAsState()
    val detail = viewModel.detail
    BackHandler(enabled = detail != null) { viewModel.closeDetail() }
    if (detail == null) {
        ResultsView(viewModel, subscribedFeedUrls, onBack)
    } else {
        val feedUrl = detail.feedUrl
        val storedEpisodes by remember(feedUrl) { viewModel.storedEpisodes(feedUrl) }.collectAsState(initial = emptyList())
        DetailView(
            detail = detail,
            subscribed = feedUrl in subscribedFeedUrls,
            storedEpisodes = storedEpisodes.associateBy { it.guid },
            onBack = viewModel::closeDetail,
            onSubscribe = { warnOffWifi(viewModel::subscribe) },
            onRetry = viewModel::retryFeed,
            onDownloadEpisode = { guid -> warnOffWifi { viewModel.downloadEpisode(guid) } },
        )
    }
}

@Composable
private fun ResultsView(viewModel: SearchViewModel, subscribedFeedUrls: Set<String>, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.search), onBack = onBack)
        SearchField(
            query = viewModel.query,
            onQueryChange = viewModel::updateQuery,
            onSearch = viewModel::search,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        )
        when (val results = viewModel.results) {
            ResultsState.Idle -> CenteredMessage(stringResource(R.string.search_hint))
            ResultsState.Loading -> CenteredProgress()
            ResultsState.Error -> CenteredMessage(stringResource(R.string.search_error))
            is ResultsState.Loaded -> {
                if (results.results.isEmpty()) {
                    CenteredMessage(stringResource(R.string.search_no_results))
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(results.results) { result ->
                            ResultRow(result, result.feedUrl in subscribedFeedUrls) { viewModel.open(result) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, onSearch: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val label = stringResource(R.string.search_podcasts)
    val runSearch = {
        focusManager.clearFocus()
        onSearch()
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(colors.surfaceVariant, RoundedCornerShape(24.dp))
            .padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(label, color = colors.onSurfaceVariant, fontSize = 15.sp)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = colors.onBackground, fontSize = 15.sp),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = label },
            )
        }
        IconButton(onClick = runSearch) {
            Icon(AppIcons.Search, stringResource(R.string.search_button), Modifier.size(20.dp), tint = colors.onBackground)
        }
    }
}

@Composable
private fun ResultRow(result: SearchResult, subscribed: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(result.artworkUrl, size = 56.dp, cornerRadius = 12.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp),
        ) {
            Text(
                text = result.name,
                color = colors.onBackground,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = result.publisher,
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = result.genre,
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (subscribed) {
            Icon(
                AppIcons.Check,
                contentDescription = stringResource(R.string.subscribed),
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(18.dp),
                tint = colors.primary,
            )
        }
    }
    HorizontalDivider(color = colors.surfaceVariant)
}

@Composable
private fun DetailView(
    detail: DetailState,
    subscribed: Boolean,
    storedEpisodes: Map<String, EpisodeEntity>,
    onBack: () -> Unit,
    onSubscribe: () -> Unit,
    onRetry: () -> Unit,
    onDownloadEpisode: (guid: String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val result = detail.result
    val feed = detail.feed
    Column(modifier = Modifier.fillMaxSize()) {
        BackButton(stringResource(R.string.back_to_results), onBack, Modifier.padding(top = 14.dp, bottom = 4.dp))
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                Row(modifier = Modifier.padding(start = 24.dp, end = 20.dp, top = 4.dp)) {
                    CoverArt(result.artworkUrl, size = 88.dp, cornerRadius = 16.dp)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 16.dp),
                    ) {
                        Text(result.name, color = colors.onBackground, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = result.publisher,
                            color = colors.onSurfaceVariant,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        SubscribeButton(
                            subscribed = subscribed,
                            enabled = feed is FeedState.Loaded,
                            onSubscribe = onSubscribe,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }
            }
            when (feed) {
                FeedState.Loading -> item { CenteredProgress(Modifier.padding(top = 48.dp)) }
                FeedState.Error -> item { FeedError(onRetry) }
                is FeedState.Loaded -> {
                    item { Description(feed.feed.description) }
                    item {
                        Text(
                            text = stringResource(R.string.episodes_header).uppercase(),
                            color = colors.onSurfaceVariant,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp,
                            modifier = Modifier.padding(start = 24.dp, end = 20.dp, bottom = 4.dp),
                        )
                    }
                    val episodes = feed.feed.episodes.sortedByDescending { it.publishedAt ?: 0L }
                    items(episodes) { EpisodeRow(it, storedEpisodes[it.guid]) { onDownloadEpisode(it.guid) } }
                }
            }
        }
    }
}

@Composable
private fun SubscribeButton(subscribed: Boolean, enabled: Boolean, onSubscribe: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    if (subscribed) {
        // Unsubscribing is only done from the Podcasts screen, so this is a label, not a button.
        Row(
            modifier = modifier
                .heightIn(min = 40.dp)
                .background(Divider, RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(AppIcons.Check, contentDescription = null, Modifier.size(14.dp), tint = colors.onBackground)
            Text(
                stringResource(R.string.subscribed),
                color = colors.onBackground,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    } else {
        Button(
            onClick = onSubscribe,
            enabled = enabled,
            modifier = modifier.heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
        ) {
            Text(stringResource(R.string.subscribe), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Description(html: String) {
    val text = remember(html) { HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim() }
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        modifier = Modifier.padding(start = 24.dp, end = 20.dp, top = 18.dp, bottom = 22.dp),
    )
}

@Composable
private fun FeedError(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.feed_error),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.retry), color = MaterialTheme.colorScheme.primary)
        }
    }
}

private val episodeDateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** [stored] is the episode as stored on this device, or null when it isn't stored. */
@Composable
private fun EpisodeRow(episode: ParsedEpisode, stored: EpisodeEntity?, onDownload: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val date = remember(episode.publishedAt) {
        episode.publishedAt?.let { episodeDateFormatter.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) }
    }
    Row(
        modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(episode.title, color = colors.onBackground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (date != null) {
                Text(date, color = colors.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
            }
        }
        if (stored?.filePath != null) {
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    AppIcons.Check,
                    contentDescription = stringResource(R.string.downloaded),
                    modifier = Modifier.size(20.dp),
                    tint = colors.primary,
                )
            }
        } else {
            EpisodeDownloadButton(
                title = episode.title,
                downloading = stored != null && stored.downloadRequested && !stored.downloadFailed,
                onDownload = onDownload,
            )
        }
    }
    HorizontalDivider(color = colors.surfaceVariant, modifier = Modifier.padding(start = 24.dp, end = 20.dp))
}

@Composable
private fun CenteredMessage(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun CenteredProgress(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}
