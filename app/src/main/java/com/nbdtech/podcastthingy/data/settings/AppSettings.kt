package com.nbdtech.podcastthingy.data.settings

/** Every setting on the Settings screen; the defaults are the spec's. */
data class AppSettings(
    val skipForwardSeconds: Int = 30,
    val skipBackSeconds: Int = 10,
    val normalizeVolume: Boolean = true,
    val autoPlayOnAndroidAuto: Boolean = true,
    val androidAutoPriority: AndroidAutoPriority = AndroidAutoPriority.SPEED,
    val queueSpacing: Int = 3,
    val skipPushDown: Int = 3,
    val nightlyHour: Int = 2,
    val nightlyMinute: Int = 0,
    val wifiOnly: Boolean = true,
    val episodesOnSubscribe: Int = 5,
    val subscribeMaxAgeMonths: Int = 6,
    val playedEpisodesKept: Int = 10,
    val minFreeGigabytes: Int = 5,
)

/** The order of the Android Auto custom actions, since some head units show only 3 of them. */
enum class AndroidAutoPriority { SPEED, SKIP }

/** The values a number setting accepts. */
data class SettingLimit(val min: Int, val max: Int) {

    /** The typed number, or null when it isn't a whole number from [min] to [max]. */
    fun parse(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in min..max }

    companion object {
        val SKIP_SECONDS = SettingLimit(5, 120)
        val QUEUE_SPACING = SettingLimit(1, 10)
        val SKIP_PUSH_DOWN = SettingLimit(1, 20)
        val EPISODES_ON_SUBSCRIBE = SettingLimit(1, 50)
        val SUBSCRIBE_MAX_AGE_MONTHS = SettingLimit(1, 120)
        val PLAYED_EPISODES_KEPT = SettingLimit(0, 100)
        val MIN_FREE_GIGABYTES = SettingLimit(1, 100)
    }
}
