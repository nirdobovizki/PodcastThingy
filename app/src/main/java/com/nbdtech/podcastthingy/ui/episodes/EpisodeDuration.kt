package com.nbdtech.podcastthingy.ui.episodes

/** An episode's length in whole hours and minutes, rounded to the nearest minute, as shown in lists. */
data class EpisodeDuration(val hours: Long, val minutes: Long) {
    companion object {
        private const val SECONDS_PER_MINUTE = 60L
        private const val MINUTES_PER_HOUR = 60L

        fun of(seconds: Long): EpisodeDuration {
            var totalMinutes = (seconds + SECONDS_PER_MINUTE / 2) / SECONDS_PER_MINUTE
            // A short but non-empty episode shouldn't read "0 min".
            if (totalMinutes == 0L && seconds > 0) totalMinutes = 1
            return EpisodeDuration(totalMinutes / MINUTES_PER_HOUR, totalMinutes % MINUTES_PER_HOUR)
        }
    }
}
