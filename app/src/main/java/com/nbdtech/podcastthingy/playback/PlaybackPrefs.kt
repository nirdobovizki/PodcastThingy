package com.nbdtech.podcastthingy.playback

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.playbackDataStore by preferencesDataStore(name = "playback")

/** What playback remembers across restarts: the current episode and the global speed. */
class PlaybackPrefs(private val context: Context) {

    private companion object {
        val CURRENT_EPISODE_ID = longPreferencesKey("currentEpisodeId")
        val SPEED = floatPreferencesKey("speed")
    }

    /** The episode in the player, or null before anything has been played. */
    val currentEpisodeId: Flow<Long?> = context.playbackDataStore.data.map { it[CURRENT_EPISODE_ID] }

    val speed: Flow<Float> = context.playbackDataStore.data.map { it[SPEED] ?: PlaybackRules.NORMAL_SPEED }

    suspend fun setCurrentEpisodeId(episodeId: Long) {
        context.playbackDataStore.edit { it[CURRENT_EPISODE_ID] = episodeId }
    }

    suspend fun setSpeed(speed: Float) {
        context.playbackDataStore.edit { it[SPEED] = speed }
    }
}
