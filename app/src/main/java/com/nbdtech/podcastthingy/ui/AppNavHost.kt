package com.nbdtech.podcastthingy.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.ui.common.PlaceholderScreen
import com.nbdtech.podcastthingy.ui.player.PlayerScreen
import com.nbdtech.podcastthingy.ui.podcasts.PodcastsPlaceholderScreen
import com.nbdtech.podcastthingy.ui.search.SearchScreen
import com.nbdtech.podcastthingy.ui.search.SearchViewModel

object Routes {
    const val PLAYER = "player"
    const val PODCASTS = "podcasts"
    const val SEARCH = "search"
    const val EPISODE_LIST = "episode_list"
    const val QUEUE = "queue"
    const val SETTINGS = "settings"
}

// Back from every screen returns to the Player, except Search, which returns to Podcasts.
private fun NavController.openOverPlayer(route: String) {
    navigate(route) {
        popUpTo(Routes.PLAYER)
        launchSingleTop = true
    }
}

@Composable
fun AppNavHost(repository: PodcastRepository, modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val goBack: () -> Unit = { navController.popBackStack() }
    val podcasts by repository.podcasts.collectAsState(initial = emptyList())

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
            PodcastsPlaceholderScreen(
                podcastNames = podcasts.map { it.title },
                onBack = goBack,
                onDownloadNow = {},
                onAddPodcast = { navController.navigate(Routes.SEARCH) { launchSingleTop = true } },
                onOpenEpisodeList = { navController.openOverPlayer(Routes.EPISODE_LIST) },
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
            PlaceholderScreen(stringResource(R.string.settings), stringResource(R.string.placeholder_settings), goBack)
        }
    }
}
