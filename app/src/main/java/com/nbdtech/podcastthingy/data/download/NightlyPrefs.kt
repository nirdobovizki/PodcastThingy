package com.nbdtech.podcastthingy.data.download

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nightlyDataStore by preferencesDataStore(name = "nightly")

/** How last night's download went, until the user dismisses its banner or another download run starts. */
class NightlyPrefs(private val context: Context) {

    private companion object {
        val OUTCOME = stringPreferencesKey("outcome")
    }

    /** Null when there's nothing to show. */
    val outcome: Flow<NightlyOutcome?> = context.nightlyDataStore.data.map { preferences ->
        preferences[OUTCOME]?.let { name -> NightlyOutcome.entries.firstOrNull { it.name == name } }
    }

    suspend fun setOutcome(outcome: NightlyOutcome?) {
        context.nightlyDataStore.edit {
            if (outcome == null) it.remove(OUTCOME) else it[OUTCOME] = outcome.name
        }
    }
}
