package com.nbdtech.podcastthingy.data.backup

import com.nbdtech.podcastthingy.data.settings.AndroidAutoPriority
import com.nbdtech.podcastthingy.data.settings.AppSettings
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Everything a backup holds (spec: Backup / restore): all settings, every subscribed podcast with the last episode
 * downloaded from it, and the episodes on the device, which a restore downloads again.
 */
data class Backup(
    val settings: AppSettings,
    val speed: Float,
    val podcasts: List<BackupPodcast>,
    val episodes: List<BackupEpisode>,
)

/** [lastDownloadedGuid] is the newest episode downloaded or played from it, or null when there's none. */
data class BackupPodcast(val feedUrl: String, val title: String, val lastDownloadedGuid: String?)

/** An episode that was on the device, identified by its podcast's feed and its GUID. */
data class BackupEpisode(val feedUrl: String, val guid: String, val played: Boolean, val positionMs: Long)

/** The file isn't a backup, or it's from a newer version of the app. */
class BackupFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

// A backup file is JSON. Settings missing from it (from an older version) get their defaults.
object BackupFormat {

    private const val FORMAT = "podcast-thingy-backup"
    private const val VERSION = 1
    private const val INDENT = 2
    private const val BYTE_ORDER_MARK = '\uFEFF'

    private const val KEY_FORMAT = "format"
    private const val KEY_VERSION = "version"
    private const val KEY_SETTINGS = "settings"
    private const val KEY_SPEED = "speed"
    private const val KEY_PODCASTS = "podcasts"
    private const val KEY_EPISODES = "episodes"
    private const val KEY_FEED_URL = "feedUrl"
    private const val KEY_TITLE = "title"
    private const val KEY_LAST_DOWNLOADED_GUID = "lastDownloadedGuid"
    private const val KEY_GUID = "guid"
    private const val KEY_PLAYED = "played"
    private const val KEY_POSITION_MS = "positionMs"

    private const val KEY_SKIP_FORWARD_SECONDS = "skipForwardSeconds"
    private const val KEY_SKIP_BACK_SECONDS = "skipBackSeconds"
    private const val KEY_NORMALIZE_VOLUME = "normalizeVolume"
    private const val KEY_AUTO_PLAY_ON_ANDROID_AUTO = "autoPlayOnAndroidAuto"
    private const val KEY_ANDROID_AUTO_PRIORITY = "androidAutoPriority"
    private const val KEY_QUEUE_SPACING = "queueSpacing"
    private const val KEY_SKIP_PUSH_DOWN = "skipPushDown"
    private const val KEY_NIGHTLY_HOUR = "nightlyHour"
    private const val KEY_NIGHTLY_MINUTE = "nightlyMinute"
    private const val KEY_WIFI_ONLY = "wifiOnly"
    private const val KEY_EPISODES_ON_SUBSCRIBE = "episodesOnSubscribe"
    private const val KEY_SUBSCRIBE_MAX_AGE_MONTHS = "subscribeMaxAgeMonths"
    private const val KEY_PLAYED_EPISODES_KEPT = "playedEpisodesKept"
    private const val KEY_MIN_FREE_GIGABYTES = "minFreeGigabytes"

    /** A backup file is JSON and an OPML file is XML, so the first character tells them apart. */
    fun looksLikeBackup(text: String): Boolean =
        text.trimStart { it.isWhitespace() || it == BYTE_ORDER_MARK }.startsWith("{")

    fun write(backup: Backup): String {
        val podcasts = JSONArray()
        for (podcast in backup.podcasts) {
            podcasts.put(
                JSONObject()
                    .put(KEY_FEED_URL, podcast.feedUrl)
                    .put(KEY_TITLE, podcast.title)
                    .put(KEY_LAST_DOWNLOADED_GUID, podcast.lastDownloadedGuid ?: JSONObject.NULL),
            )
        }
        val episodes = JSONArray()
        for (episode in backup.episodes) {
            episodes.put(
                JSONObject()
                    .put(KEY_FEED_URL, episode.feedUrl)
                    .put(KEY_GUID, episode.guid)
                    .put(KEY_PLAYED, episode.played)
                    .put(KEY_POSITION_MS, episode.positionMs),
            )
        }
        return JSONObject()
            .put(KEY_FORMAT, FORMAT)
            .put(KEY_VERSION, VERSION)
            .put(KEY_SETTINGS, settingsJson(backup.settings))
            .put(KEY_SPEED, backup.speed.toDouble())
            .put(KEY_PODCASTS, podcasts)
            .put(KEY_EPISODES, episodes)
            .toString(INDENT)
    }

    /** Throws BackupFormatException when [text] isn't a backup this version can read. */
    fun read(text: String): Backup {
        try {
            val root = JSONObject(text)
            if (root.optString(KEY_FORMAT) != FORMAT) throw BackupFormatException("Not a Podcast Thingy backup")
            val version = root.getInt(KEY_VERSION)
            if (version > VERSION) throw BackupFormatException("Backup version $version is newer than this app")
            val podcastsJson = root.getJSONArray(KEY_PODCASTS)
            val podcasts = List(podcastsJson.length()) { index ->
                val podcast = podcastsJson.getJSONObject(index)
                BackupPodcast(
                    feedUrl = podcast.getString(KEY_FEED_URL),
                    title = podcast.getString(KEY_TITLE),
                    lastDownloadedGuid = if (podcast.isNull(KEY_LAST_DOWNLOADED_GUID)) {
                        null
                    } else {
                        podcast.getString(KEY_LAST_DOWNLOADED_GUID)
                    },
                )
            }
            val episodesJson = root.getJSONArray(KEY_EPISODES)
            val episodes = List(episodesJson.length()) { index ->
                val episode = episodesJson.getJSONObject(index)
                BackupEpisode(
                    feedUrl = episode.getString(KEY_FEED_URL),
                    guid = episode.getString(KEY_GUID),
                    played = episode.getBoolean(KEY_PLAYED),
                    positionMs = episode.getLong(KEY_POSITION_MS),
                )
            }
            return Backup(
                settings = settingsFrom(root.getJSONObject(KEY_SETTINGS)),
                speed = root.getDouble(KEY_SPEED).toFloat(),
                podcasts = podcasts,
                episodes = episodes,
            )
        } catch (e: JSONException) {
            throw BackupFormatException("Not a readable backup", e)
        }
    }

    private fun settingsJson(settings: AppSettings): JSONObject = JSONObject()
        .put(KEY_SKIP_FORWARD_SECONDS, settings.skipForwardSeconds)
        .put(KEY_SKIP_BACK_SECONDS, settings.skipBackSeconds)
        .put(KEY_NORMALIZE_VOLUME, settings.normalizeVolume)
        .put(KEY_AUTO_PLAY_ON_ANDROID_AUTO, settings.autoPlayOnAndroidAuto)
        .put(KEY_ANDROID_AUTO_PRIORITY, settings.androidAutoPriority.name)
        .put(KEY_QUEUE_SPACING, settings.queueSpacing)
        .put(KEY_SKIP_PUSH_DOWN, settings.skipPushDown)
        .put(KEY_NIGHTLY_HOUR, settings.nightlyHour)
        .put(KEY_NIGHTLY_MINUTE, settings.nightlyMinute)
        .put(KEY_WIFI_ONLY, settings.wifiOnly)
        .put(KEY_EPISODES_ON_SUBSCRIBE, settings.episodesOnSubscribe)
        .put(KEY_SUBSCRIBE_MAX_AGE_MONTHS, settings.subscribeMaxAgeMonths)
        .put(KEY_PLAYED_EPISODES_KEPT, settings.playedEpisodesKept)
        .put(KEY_MIN_FREE_GIGABYTES, settings.minFreeGigabytes)

    private fun settingsFrom(json: JSONObject): AppSettings {
        val defaults = AppSettings()
        val priorityName = json.optString(KEY_ANDROID_AUTO_PRIORITY, defaults.androidAutoPriority.name)
        return AppSettings(
            skipForwardSeconds = json.optInt(KEY_SKIP_FORWARD_SECONDS, defaults.skipForwardSeconds),
            skipBackSeconds = json.optInt(KEY_SKIP_BACK_SECONDS, defaults.skipBackSeconds),
            normalizeVolume = json.optBoolean(KEY_NORMALIZE_VOLUME, defaults.normalizeVolume),
            autoPlayOnAndroidAuto = json.optBoolean(KEY_AUTO_PLAY_ON_ANDROID_AUTO, defaults.autoPlayOnAndroidAuto),
            androidAutoPriority = AndroidAutoPriority.entries.firstOrNull { it.name == priorityName }
                ?: defaults.androidAutoPriority,
            queueSpacing = json.optInt(KEY_QUEUE_SPACING, defaults.queueSpacing),
            skipPushDown = json.optInt(KEY_SKIP_PUSH_DOWN, defaults.skipPushDown),
            nightlyHour = json.optInt(KEY_NIGHTLY_HOUR, defaults.nightlyHour),
            nightlyMinute = json.optInt(KEY_NIGHTLY_MINUTE, defaults.nightlyMinute),
            wifiOnly = json.optBoolean(KEY_WIFI_ONLY, defaults.wifiOnly),
            episodesOnSubscribe = json.optInt(KEY_EPISODES_ON_SUBSCRIBE, defaults.episodesOnSubscribe),
            subscribeMaxAgeMonths = json.optInt(KEY_SUBSCRIBE_MAX_AGE_MONTHS, defaults.subscribeMaxAgeMonths),
            playedEpisodesKept = json.optInt(KEY_PLAYED_EPISODES_KEPT, defaults.playedEpisodesKept),
            minFreeGigabytes = json.optInt(KEY_MIN_FREE_GIGABYTES, defaults.minFreeGigabytes),
        )
    }
}
