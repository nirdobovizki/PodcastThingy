package com.nbdtech.podcastthingy.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nbdtech.podcastthingy.BuildConfig
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.db.EpisodeEntity
import com.nbdtech.podcastthingy.data.download.DownloadScheduler
import com.nbdtech.podcastthingy.data.download.NightlyPrefs
import com.nbdtech.podcastthingy.data.download.isOnWifi
import com.nbdtech.podcastthingy.data.settings.AppSettings
import com.nbdtech.podcastthingy.data.settings.SettingsPrefs
import com.nbdtech.podcastthingy.data.backup.BackupRestorer
import com.nbdtech.podcastthingy.data.opml.OpmlImporter
import com.nbdtech.podcastthingy.playback.PlaybackConnection
import com.nbdtech.podcastthingy.playback.PlaybackPrefs
import com.nbdtech.podcastthingy.playback.PlaybackRules
import com.nbdtech.podcastthingy.ui.backup.BackupRestoreDialog
import com.nbdtech.podcastthingy.ui.common.DownloadBanner
import com.nbdtech.podcastthingy.ui.common.DownloadResultBanner
import com.nbdtech.podcastthingy.ui.common.NightlyErrorBanner
import com.nbdtech.podcastthingy.ui.debug.DebugMenuDialog
import com.nbdtech.podcastthingy.ui.debug.EpisodeDebugDialog
import com.nbdtech.podcastthingy.ui.episodes.EpisodeListScreen
import com.nbdtech.podcastthingy.ui.firstrun.FirstRunScreen
import com.nbdtech.podcastthingy.ui.opml.OpmlImportDialog
import com.nbdtech.podcastthingy.ui.player.MiniPlayer
import com.nbdtech.podcastthingy.ui.player.PlayerScreen
import com.nbdtech.podcastthingy.ui.podcasts.PodcastsScreen
import com.nbdtech.podcastthingy.ui.queue.QueueScreen
import com.nbdtech.podcastthingy.ui.search.SearchScreen
import com.nbdtech.podcastthingy.ui.search.SearchViewModel
import com.nbdtech.podcastthingy.ui.settings.OpmlExportDialog
import com.nbdtech.podcastthingy.ui.settings.SettingsScreen
import com.nbdtech.podcastthingy.ui.settings.shareBackup
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

object Routes {
    const val PLAYER = "player"
    const val PODCASTS = "podcasts"
    const val SEARCH = "search"
    const val EPISODE_LIST = "episode_list/{$PODCAST_ID_ARGUMENT}"
    const val QUEUE = "queue"
    const val SETTINGS = "settings"

    fun episodeList(podcastId: Long) = "episode_list/$podcastId"
}

private const val PODCAST_ID_ARGUMENT = "podcastId"

private const val ANY_FILE_TYPE = "*/*"

private const val RESULT_BANNER_MILLIS = 5_000L

// Back from every screen returns to the Player, except Search and the Episode List, which return to Podcasts.
private fun NavController.openOverPlayer(route: String) {
    navigate(route) {
        popUpTo(Routes.PLAYER)
        launchSingleTop = true
    }
}

@Composable
fun AppNavHost(
    repository: PodcastRepository,
    opmlImporter: OpmlImporter,
    backupRestorer: BackupRestorer,
    downloadScheduler: DownloadScheduler,
    playback: PlaybackConnection,
    playbackPrefs: PlaybackPrefs,
    nightlyPrefs: NightlyPrefs,
    settingsPrefs: SettingsPrefs,
    openPlayerRequests: Int,
    modifier: Modifier = Modifier,
) {
    val settings by settingsPrefs.settings.collectAsState(initial = AppSettings())
    val playerEpisode by repository.playerEpisode.collectAsState(initial = null)
    val playbackState by playback.state.collectAsState()
    val loadingEpisodeId by playback.loadingEpisodeId.collectAsState()
    val speed by playbackPrefs.speed.collectAsState(initial = PlaybackRules.NORMAL_SPEED)
    val navController = rememberNavController()
    val goBack: () -> Unit = { navController.popBackStack() }
    val podcasts by repository.podcastList.collectAsState(initial = emptyList())
    val hasSubscriptions by remember { repository.podcastList.map { it.isNotEmpty() } }.collectAsState(initial = null)
    val queue by repository.queue.collectAsState(initial = emptyList())
    val downloadProgress by downloadScheduler.progress.collectAsState(initial = null)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // What goes on once the user agrees to download over mobile data; null when the warning isn't showing.
    var mobileDataDownload: (() -> Unit)? by remember { mutableStateOf(null) }
    var confirmingCancelDownloads by remember { mutableStateOf(false) }
    // "No new episodes" / "Download error" shows for a few seconds after a full download, unless closed sooner.
    val lastDownloadResult by downloadScheduler.lastResult.collectAsState(initial = null)
    var closedResultAt by rememberSaveable { mutableLongStateOf(0L) }
    val downloadResult = lastDownloadResult?.takeIf {
        it.finishedAt != closedResultAt && System.currentTimeMillis() - it.finishedAt < RESULT_BANNER_MILLIS
    }
    LaunchedEffect(downloadResult) {
        val result = downloadResult ?: return@LaunchedEffect
        delay(RESULT_BANNER_MILLIS - (System.currentTimeMillis() - result.finishedAt))
        closedResultAt = result.finishedAt
    }
    val downloadBanner: @Composable (Modifier) -> Unit = { bannerModifier ->
        val progress = downloadProgress
        val result = downloadResult
        if (progress != null) {
            DownloadBanner(progress, onCancel = { confirmingCancelDownloads = true }, bannerModifier)
        } else if (result != null) {
            DownloadResultBanner(result, onClose = { closedResultAt = result.finishedAt }, bannerModifier)
        }
    }
    // The Player also shows last night's error banner, when no download banner is showing.
    val nightlyOutcome by nightlyPrefs.outcome.collectAsState(initial = null)
    val playerBanner: @Composable (Modifier) -> Unit = { bannerModifier ->
        val outcome = nightlyOutcome
        if (downloadProgress != null || downloadResult != null) {
            downloadBanner(bannerModifier)
        } else if (outcome != null) {
            NightlyErrorBanner(
                outcome,
                settings.minFreeGigabytes,
                onDismiss = { scope.launch { nightlyPrefs.setOutcome(null) } },
                bannerModifier,
            )
        }
    }
    // Anything the user starts that downloads (Download now, subscribing, downloading an episode) warns first when
    // it would use mobile data.
    val warnOffWifi: (() -> Unit) -> Unit = { download ->
        if (isOnWifi(context)) download() else mobileDataDownload = download
    }
    val downloadNow = { warnOffWifi { downloadScheduler.refreshAndDownload() } }
    var exportingOpml by remember { mutableStateOf(false) }
    var showingDebugMenu by remember { mutableStateOf(false) }
    var debuggingEpisode: EpisodeEntity? by remember { mutableStateOf(null) }
    // Any file type, because OPML files are often labeled as plain XML or as unknown binary.
    val pickOpmlFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) opmlImporter.open(uri)
    }
    val pickBackupFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) backupRestorer.open(uri)
    }

    OpmlImportDialog(opmlImporter)
    BackupRestoreDialog(backupRestorer)
    if (exportingOpml) OpmlExportDialog(repository, onClose = { exportingOpml = false })
    if (showingDebugMenu) DebugMenuDialog(repository, downloadScheduler, onClose = { showingDebugMenu = false })
    val episodeToDebug = debuggingEpisode
    if (episodeToDebug != null) EpisodeDebugDialog(repository, episodeToDebug, onClose = { debuggingEpisode = null })
    val downloadToConfirm = mobileDataDownload
    if (downloadToConfirm != null) {
        WifiWarningDialog(
            onCancel = { mobileDataDownload = null },
            onContinue = {
                mobileDataDownload = null
                downloadToConfirm()
            },
        )
    }

    if (confirmingCancelDownloads) {
        CancelDownloadsDialog(
            onKeepDownloading = { confirmingCancelDownloads = false },
            onCancelDownloads = {
                confirmingCancelDownloads = false
                scope.launch {
                    // Clear the waiting downloads first so nothing starts after the running one stops.
                    repository.clearPendingDownloads()
                    downloadScheduler.cancel()
                }
            },
        )
    }

    // The Player shows the banner at its top; every other screen shows it at the bottom, above the mini player. They're
    // part of each screen, so they come and go in the same frame as the screen: the Player never shrinks for them.
    val bottomBar: @Composable () -> Unit = {
        downloadBanner(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp))
        val episode = playerEpisode
        if (episode != null) {
            MiniPlayer(
                item = episode,
                playback = playbackState,
                loadingEpisodeId = loadingEpisodeId,
                onOpenPlayer = { navController.popBackStack(Routes.PLAYER, inclusive = false) },
                onPlayPause = playback::playPause,
            )
        }
    }

    // The home screen widget asks for the Player.
    LaunchedEffect(openPlayerRequests) {
        if (openPlayerRequests > 0) navController.popBackStack(Routes.PLAYER, inclusive = false)
    }

    Column(modifier = modifier) {
        // Screens switch at once, without a cross-fade that would show both the Player and the mini player.
        NavHost(
            navController = navController,
            startDestination = Routes.PLAYER,
            modifier = Modifier.weight(1f),
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
        ) {
            composable(Routes.PLAYER) {
                // With no subscriptions the first-run screen takes the Player's place; nothing shows until known.
                when (hasSubscriptions) {
                    false -> FirstRunScreen(
                        onFindPodcast = { navController.navigate(Routes.SEARCH) { launchSingleTop = true } },
                        onImportOpml = { pickOpmlFile.launch(arrayOf(ANY_FILE_TYPE)) },
                        onRestoreBackup = { pickBackupFile.launch(arrayOf(ANY_FILE_TYPE)) },
                    )
                    true -> PlayerScreen(
                        queueCount = queue.size,
                        episode = playerEpisode,
                        playback = playbackState,
                        loadingEpisodeId = loadingEpisodeId,
                        speed = speed,
                        skipBackSeconds = settings.skipBackSeconds,
                        skipForwardSeconds = settings.skipForwardSeconds,
                        downloadBanner = playerBanner,
                        onOpenPodcasts = { navController.openOverPlayer(Routes.PODCASTS) },
                        onDownloadNow = downloadNow,
                        onOpenQueue = { navController.openOverPlayer(Routes.QUEUE) },
                        onOpenSettings = { navController.openOverPlayer(Routes.SETTINGS) },
                        onPlayPause = playback::playPause,
                        onSeekBack = { episodeId -> playback.seekBack(episodeId, settings.skipBackSeconds) },
                        onSeekForward = { episodeId -> playback.seekForward(episodeId, settings.skipForwardSeconds) },
                        onSeekTo = playback::seekTo,
                        onCycleSpeed = { playback.setSpeed(PlaybackRules.nextSpeed(speed)) },
                        onPrevious = { playback.previous() },
                        onNext = playback::next,
                        onNotInterested = playback::notInterested,
                        onDownloadAgain = { episodeId ->
                            warnOffWifi { scope.launch { repository.downloadAgain(episodeId) } }
                        },
                        onPause = playback::pause,
                        // TEMP gain badge.
                        normalizeVolume = settings.normalizeVolume,
                    )
                    null -> {}
                }
            }
            composable(Routes.PODCASTS) {
                WithBottomBar(bottomBar) {
                    PodcastsScreen(
                        podcasts = podcasts,
                        onBack = goBack,
                        onDownloadNow = downloadNow,
                        onAddPodcast = { navController.navigate(Routes.SEARCH) { launchSingleTop = true } },
                        onOpenEpisodeList = { podcastId ->
                            navController.navigate(Routes.episodeList(podcastId)) { launchSingleTop = true }
                        },
                        onSkipQueued = { podcastId -> scope.launch { repository.skipQueuedEpisodes(podcastId) } },
                        onUnsubscribe = { podcastId -> scope.launch { repository.unsubscribe(podcastId) } },
                    )
                }
            }
            composable(Routes.SEARCH) {
                WithBottomBar(bottomBar) {
                    SearchScreen(
                        viewModel = viewModel { SearchViewModel(repository) },
                        warnOffWifi = warnOffWifi,
                        onBack = goBack,
                    )
                }
            }
            composable(
                Routes.EPISODE_LIST,
                arguments = listOf(navArgument(PODCAST_ID_ARGUMENT) { type = NavType.LongType }),
            ) { entry ->
                val arguments = entry.arguments ?: throw IllegalStateException("Episode List opened without arguments")
                val podcastId = arguments.getLong(PODCAST_ID_ARGUMENT)
                val podcast by remember(podcastId) { repository.podcast(podcastId) }.collectAsState(initial = null)
                val episodes by remember(podcastId) { repository.episodes(podcastId) }
                    .collectAsState(initial = emptyList())
                // Refresh the cover in the background; the screen shows the saved one until the new one is in.
                LaunchedEffect(podcastId) { repository.refreshPodcastCover(podcastId) }
                WithBottomBar(bottomBar) {
                    EpisodeListScreen(
                        podcast = podcast,
                        episodes = episodes,
                        onBack = goBack,
                        // A played episode isn't queued, so it's marked not played first; otherwise the queue's top
                        // would take its place at once. Like playing from the Queue, it stays on this screen.
                        onPlay = { episodeId ->
                            scope.launch {
                                repository.setPlayed(episodeId, false)
                                playback.play(episodeId)
                            }
                        },
                        onMarkNotPlayed = { episodeId -> scope.launch { repository.markNotPlayed(episodeId) } },
                        // Same as removing it from the Queue: it's marked as played.
                        onSkip = { episodeId -> scope.launch { repository.removeFromQueue(episodeId) } },
                        onDownload = { episodeId ->
                            warnOffWifi { scope.launch { repository.requestDownload(episodeId) } }
                        },
                        onDebugEpisode = if (BuildConfig.DEBUG) ({ debuggingEpisode = it }) else null,
                    )
                }
            }
            composable(Routes.QUEUE) {
                WithBottomBar(bottomBar) {
                    QueueScreen(
                        queue = queue,
                        settings = settings,
                        onBack = goBack,
                        onDownloadNow = downloadNow,
                        onRemove = { episodeId -> scope.launch { repository.removeFromQueue(episodeId) } },
                        // The top episode coming back takes the player back from the one that replaced it.
                        onUndoRemove = { episodeId, position ->
                            scope.launch {
                                repository.restoreToQueue(episodeId, position)
                                val update = PlaybackRules.afterUndoRemove(
                                    episodeId,
                                    position,
                                    playbackState.episodeId,
                                    playbackState.isPlaying,
                                )
                                if (update != null) {
                                    if (update.play) playback.play(update.episodeId) else playback.load(update.episodeId)
                                }
                            }
                        },
                        // Playing from the Queue stays on the Queue.
                        onPlay = playback::play,
                    )
                }
            }
            composable(Routes.SETTINGS) {
                WithBottomBar(bottomBar) {
                    SettingsScreen(
                        settings = settings,
                        onBack = goBack,
                        onUpdate = { change -> scope.launch { settingsPrefs.update(change) } },
                        onNightlyTimeChange = { hour, minute ->
                            scope.launch {
                                settingsPrefs.update { it.copy(nightlyHour = hour, nightlyMinute = minute) }
                                downloadScheduler.scheduleNightly(replace = true)
                            }
                        },
                        onImportOpml = { pickOpmlFile.launch(arrayOf(ANY_FILE_TYPE)) },
                        onExportOpml = { exportingOpml = true },
                        onCreateBackup = { scope.launch { shareBackup(context, repository) } },
                        onRestoreBackup = { pickBackupFile.launch(arrayOf(ANY_FILE_TYPE)) },
                        onOpenDebugMenu = if (BuildConfig.DEBUG) ({ showingDebugMenu = true }) else null,
                    )
                }
            }
        }
    }
}

/** A screen other than the Player, with [bottomBar] (the download banner and mini player) under it. */
@Composable
private fun WithBottomBar(bottomBar: @Composable () -> Unit, screen: @Composable () -> Unit) {
    Column {
        Box(modifier = Modifier.weight(1f)) { screen() }
        bottomBar()
    }
}

@Composable
private fun CancelDownloadsDialog(onKeepDownloading: () -> Unit, onCancelDownloads: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onKeepDownloading,
        text = { Text(stringResource(R.string.cancel_downloads_message)) },
        confirmButton = {
            TextButton(onClick = onCancelDownloads) {
                Text(stringResource(R.string.cancel), color = colors.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onKeepDownloading) {
                Text(stringResource(R.string.continue_button), color = colors.onSurfaceVariant)
            }
        },
    )
}

@Composable
private fun WifiWarningDialog(onCancel: () -> Unit, onContinue: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.not_on_wifi_title)) },
        text = { Text(stringResource(R.string.not_on_wifi_message)) },
        confirmButton = {
            TextButton(onClick = onContinue) { Text(stringResource(R.string.continue_button), color = colors.primary) }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel), color = colors.onSurfaceVariant) }
        },
    )
}
