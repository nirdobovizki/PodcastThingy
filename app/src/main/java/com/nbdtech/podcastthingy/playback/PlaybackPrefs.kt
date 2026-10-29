package com.nbdtech.podcastthingy.playback

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.playbackDataStore by preferencesDataStore(name = "playback")

/**
 * What playback remembers across restarts: the current episode, the global speed, the episodes skipped with Next
 * (until the next download) and the recently played episodes Previous goes back through.
 */
class PlaybackPrefs(private val context: Context) {

    private companion object {
        val CURRENT_EPISODE_ID = longPreferencesKey("currentEpisodeId")
        val SPEED = floatPreferencesKey("speed")
        val SKIPPED_EPISODE_IDS = stringPreferencesKey("skippedEpisodeIds")
        val HISTORY = stringPreferencesKey("history")
        const val ID_SEPARATOR = ","
    }

    /** The episode in the player, or null before anything has been played. */
    val currentEpisodeId: Flow<Long?> = context.playbackDataStore.data.map { it[CURRENT_EPISODE_ID] }

    val speed: Flow<Float> = context.playbackDataStore.data.map { it[SPEED] ?: PlaybackRules.NORMAL_SPEED }

    /** Episodes skipped with Next, in the order they were skipped. */
    val skippedEpisodeIds: Flow<List<Long>> = context.playbackDataStore.data.map { idList(it, SKIPPED_EPISODE_IDS) }

    /** Recently played episodes, most recent last. */
    val history: Flow<List<Long>> = context.playbackDataStore.data.map { idList(it, HISTORY) }

    suspend fun setCurrentEpisodeId(episodeId: Long) {
        context.playbackDataStore.edit { it[CURRENT_EPISODE_ID] = episodeId }
    }

    suspend fun setSpeed(speed: Float) {
        context.playbackDataStore.edit { it[SPEED] = speed }
    }

    suspend fun setSkippedEpisodeIds(episodeIds: List<Long>) {
        context.playbackDataStore.edit { it[SKIPPED_EPISODE_IDS] = episodeIds.joinToString(ID_SEPARATOR) }
    }

    suspend fun setHistory(episodeIds: List<Long>) {
        context.playbackDataStore.edit { it[HISTORY] = episodeIds.joinToString(ID_SEPARATOR) }
    }

    private fun idList(preferences: Preferences, key: Preferences.Key<String>): List<Long> =
        preferences[key]?.split(ID_SEPARATOR)?.mapNotNull { it.toLongOrNull() } ?: emptyList()
}
