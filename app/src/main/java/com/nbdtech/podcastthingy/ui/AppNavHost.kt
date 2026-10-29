package com.nbdtech.podcastthingy.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.nbdtech.podcastthingy.BuildConfig
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.opml.OpmlImporter
import com.nbdtech.podcastthingy.ui.common.PlaceholderScreen
import com.nbdtech.podcastthingy.ui.debug.DebugMenuDialog
import com.nbdtech.podcastthingy.ui.opml.OpmlImportDialog
import com.nbdtech.podcastthingy.ui.player.PlayerScreen
import com.nbdtech.podcastthingy.ui.podcasts.PodcastsScreen
import com.nbdtech.podcastthingy.ui.search.SearchScreen
import com.nbdtech.podcastthingy.ui.search.SearchViewModel
import com.nbdtech.podcastthingy.ui.settings.OpmlExportDialog
import com.nbdtech.podcastthingy.ui.settings.SettingsPlaceholderScreen
import kotlinx.coroutines.launch

object Routes {
    const val PLAYER = "player"
    const val PODCASTS = "podcasts"
    const val SEARCH = "search"
    const val EPISODE_LIST = "episode_list"
    const val QUEUE = "queue"
    const val SETTINGS = "settings"
}

private const val ANY_FILE_TYPE = "*/*"

// Back from every screen returns to the Player, except Search, which returns to Podcasts.
private fun NavController.openOverPlayer(route: String) {
    navigate(route) {
        popUpTo(Routes.PLAYER)
        launchSingleTop = true
    }
}

@Composable
fun AppNavHost(repository: PodcastRepository, opmlImporter: OpmlImporter, modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val goBack: () -> Unit = { navController.popBackStack() }
    val podcasts by repository.podcastList.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var exportingOpml by remember { mutableStateOf(false) }
    var showingDebugMenu by remember { mutableStateOf(false) }
    // Any file type, because OPML files are often labeled as plain XML or as unknown binary.
    val pickOpmlFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) opmlImporter.open(uri)
    }

    OpmlImportDialog(opmlImporter)
    if (exportingOpml) OpmlExportDialog(repository, onClose = { exportingOpml = false })
    if (showingDebugMenu) DebugMenuDialog(repository, onClose = { showingDebugMenu = false })

    NavHost(navController = navController, startDestination = Routes.PLAYER, modifier = modifier) {
        composable(Routes.PLAYER) {
            PlayerScreen(
                queueCount = 0,
                onOpenPodcasts = { navController.openOverPlayer(Routes.PODCASTS) },
                onDownloadNow = {},
                onOpenQueue = { navController.openOverPlayer(Routes.QUEUE) },
                onOpenSettings = { navController.openOverPlayer(Routes.SETTINGS) },
            )
        }
        composable(Routes.PODCASTS) {
            PodcastsScreen(
                podcasts = podcasts,
                onBack = goBack,
                onDownloadNow = {},
                onAddPodcast = { navController.navigate(Routes.SEARCH) { launchSingleTop = true } },
                // The Episode List shows the chosen podcast from step 5.
                onOpenEpisodeList = { navController.openOverPlayer(Routes.EPISODE_LIST) },
                // The queue arrives in step 7.
                onSkipQueued = {},
                onUnsubscribe = { podcastId -> scope.launch { repository.unsubscribe(podcastId) } },
            )
        }
        composable(Routes.SEARCH) {
            SearchScreen(viewModel = viewModel { SearchViewModel(repository) }, onBack = goBack)
        }
        composable(Routes.EPISODE_LIST) {
            PlaceholderScreen(
                stringResource(R.string.episode_list),
                stringResource(R.string.placeholder_episode_list),
                goBack,
            )
        }
        composable(Routes.QUEUE) {
            PlaceholderScreen(stringResource(R.string.queue), stringResource(R.string.placeholder_queue), goBack)
        }
        composable(Routes.SETTINGS) {
            SettingsPlaceholderScreen(
                onBack = goBack,
                onImportOpml = { pickOpmlFile.launch(arrayOf(ANY_FILE_TYPE)) },
                onExportOpml = { exportingOpml = true },
                onOpenDebugMenu = if (BuildConfig.DEBUG) ({ showingDebugMenu = true }) else null,
            )
        }
    }
}
