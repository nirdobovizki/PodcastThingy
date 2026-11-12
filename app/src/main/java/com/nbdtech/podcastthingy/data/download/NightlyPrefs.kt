package com.nbdtech.podcastthingy.data.download

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nightlyDataStore by preferencesDataStore(name = "nightly")

/**
 * How last night's download went, until the user dismisses its banner or another download run starts. Also which
 * download run last updated the feeds, so the same run tried again doesn't update them twice.
 */
class NightlyPrefs(private val context: Context) {

    private companion object {
        val OUTCOME = stringPreferencesKey("outcome")
        val FEEDS_REFRESHED_BY = stringPreferencesKey("feedsRefreshedBy")
    }

    /** Null when there's nothing to show. */
    val outcome: Flow<NightlyOutcome?> = context.nightlyDataStore.data.map { preferences ->
        preferences[OUTCOME]?.let { name -> NightlyOutcome.entries.firstOrNull { it.name == name } }
    }

    /** The id of the download run that last updated the feeds, or null when none has. */
    val feedsRefreshedBy: Flow<String?> = context.nightlyDataStore.data.map { it[FEEDS_REFRESHED_BY] }

    suspend fun setFeedsRefreshedBy(runId: String) {
        context.nightlyDataStore.edit { it[FEEDS_REFRESHED_BY] = runId }
    }

    suspend fun setOutcome(outcome: NightlyOutcome?) {
        context.nightlyDataStore.edit {
            if (outcome == null) it.remove(OUTCOME) else it[OUTCOME] = outcome.name
        }
    }
}
