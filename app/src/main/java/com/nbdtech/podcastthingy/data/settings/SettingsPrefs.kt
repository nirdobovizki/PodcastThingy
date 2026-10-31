package com.nbdtech.podcastthingy.data.settings

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

/** The Settings screen's values; a setting never changed reads as its default. */
class SettingsPrefs(private val context: Context) {

    private companion object {
        val SKIP_FORWARD_SECONDS = intPreferencesKey("skipForwardSeconds")
        val SKIP_BACK_SECONDS = intPreferencesKey("skipBackSeconds")
        val NORMALIZE_VOLUME = booleanPreferencesKey("normalizeVolume")
        val AUTO_PLAY_ON_ANDROID_AUTO = booleanPreferencesKey("autoPlayOnAndroidAuto")
        val ANDROID_AUTO_PRIORITY = stringPreferencesKey("androidAutoPriority")
        val QUEUE_SPACING = intPreferencesKey("queueSpacing")
        val SKIP_PUSH_DOWN = intPreferencesKey("skipPushDown")
        val NIGHTLY_HOUR = intPreferencesKey("nightlyHour")
        val NIGHTLY_MINUTE = intPreferencesKey("nightlyMinute")
        val WIFI_ONLY = booleanPreferencesKey("wifiOnly")
        val EPISODES_ON_SUBSCRIBE = intPreferencesKey("episodesOnSubscribe")
        val SUBSCRIBE_MAX_AGE_MONTHS = intPreferencesKey("subscribeMaxAgeMonths")
        val PLAYED_EPISODES_KEPT = intPreferencesKey("playedEpisodesKept")
        val MIN_FREE_GIGABYTES = intPreferencesKey("minFreeGigabytes")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { settingsFrom(it) }

    suspend fun update(change: (AppSettings) -> AppSettings) {
        context.settingsDataStore.edit { preferences -> write(preferences, change(settingsFrom(preferences))) }
    }

    private fun settingsFrom(preferences: Preferences): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            skipForwardSeconds = preferences[SKIP_FORWARD_SECONDS] ?: defaults.skipForwardSeconds,
            skipBackSeconds = preferences[SKIP_BACK_SECONDS] ?: defaults.skipBackSeconds,
            normalizeVolume = preferences[NORMALIZE_VOLUME] ?: defaults.normalizeVolume,
            autoPlayOnAndroidAuto = preferences[AUTO_PLAY_ON_ANDROID_AUTO] ?: defaults.autoPlayOnAndroidAuto,
            androidAutoPriority = preferences[ANDROID_AUTO_PRIORITY]
                ?.let { name -> AndroidAutoPriority.entries.firstOrNull { it.name == name } }
                ?: defaults.androidAutoPriority,
            queueSpacing = preferences[QUEUE_SPACING] ?: defaults.queueSpacing,
            skipPushDown = preferences[SKIP_PUSH_DOWN] ?: defaults.skipPushDown,
            nightlyHour = preferences[NIGHTLY_HOUR] ?: defaults.nightlyHour,
            nightlyMinute = preferences[NIGHTLY_MINUTE] ?: defaults.nightlyMinute,
            wifiOnly = preferences[WIFI_ONLY] ?: defaults.wifiOnly,
            episodesOnSubscribe = preferences[EPISODES_ON_SUBSCRIBE] ?: defaults.episodesOnSubscribe,
            subscribeMaxAgeMonths = preferences[SUBSCRIBE_MAX_AGE_MONTHS] ?: defaults.subscribeMaxAgeMonths,
            playedEpisodesKept = preferences[PLAYED_EPISODES_KEPT] ?: defaults.playedEpisodesKept,
            minFreeGigabytes = preferences[MIN_FREE_GIGABYTES] ?: defaults.minFreeGigabytes,
        )
    }

    private fun write(preferences: MutablePreferences, settings: AppSettings) {
        preferences[SKIP_FORWARD_SECONDS] = settings.skipForwardSeconds
        preferences[SKIP_BACK_SECONDS] = settings.skipBackSeconds
        preferences[NORMALIZE_VOLUME] = settings.normalizeVolume
        preferences[AUTO_PLAY_ON_ANDROID_AUTO] = settings.autoPlayOnAndroidAuto
        preferences[ANDROID_AUTO_PRIORITY] = settings.androidAutoPriority.name
        preferences[QUEUE_SPACING] = settings.queueSpacing
        preferences[SKIP_PUSH_DOWN] = settings.skipPushDown
        preferences[NIGHTLY_HOUR] = settings.nightlyHour
        preferences[NIGHTLY_MINUTE] = settings.nightlyMinute
        preferences[WIFI_ONLY] = settings.wifiOnly
        preferences[EPISODES_ON_SUBSCRIBE] = settings.episodesOnSubscribe
        preferences[SUBSCRIBE_MAX_AGE_MONTHS] = settings.subscribeMaxAgeMonths
        preferences[PLAYED_EPISODES_KEPT] = settings.playedEpisodesKept
        preferences[MIN_FREE_GIGABYTES] = settings.minFreeGigabytes
    }
}
