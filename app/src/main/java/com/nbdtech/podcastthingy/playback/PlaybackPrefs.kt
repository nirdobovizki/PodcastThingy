package com.nbdtech.podcastthingy.playback

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.playbackDataStore by preferencesDataStore(name = "playback")

/**
 * What playback remembers across restarts: the queue's order (its first episode the current one), the global speed
 * and the played list Previous goes back through.
 */
class PlaybackPrefs(private val context: Context) {

    private companion object {
        val QUEUE = stringPreferencesKey("queue")
        val SPEED = floatPreferencesKey("speed")
        val HISTORY = stringPreferencesKey("history")
        const val ID_SEPARATOR = ","
    }

    /** The queue's order as last stored; it can still list episodes that have left the queue since. */
    val queue: Flow<List<Long>> = context.playbackDataStore.data.map { idList(it, QUEUE) }

    val speed: Flow<Float> = context.playbackDataStore.data.map { it[SPEED] ?: PlaybackRules.NORMAL_SPEED }

    /** The played list: the last played episodes, most recent last. */
    val history: Flow<List<Long>> = context.playbackDataStore.data.map { idList(it, HISTORY) }

    /** Both at once, so the queue and the played list never disagree. */
    suspend fun setQueue(queue: List<Long>, history: List<Long>) {
        context.playbackDataStore.edit {
            it[QUEUE] = queue.joinToString(ID_SEPARATOR)
            it[HISTORY] = history.joinToString(ID_SEPARATOR)
        }
    }

    suspend fun setSpeed(speed: Float) {
        context.playbackDataStore.edit { it[SPEED] = speed }
    }

    private fun idList(preferences: Preferences, key: Preferences.Key<String>): List<Long> =
        preferences[key]?.split(ID_SEPARATOR)?.mapNotNull { it.toLongOrNull() } ?: emptyList()
}
