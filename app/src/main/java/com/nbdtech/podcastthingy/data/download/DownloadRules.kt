package com.nbdtech.podcastthingy.data.download

import com.nbdtech.podcastthingy.data.db.EpisodeEntity
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

object DownloadRules {

    private const val DEFAULT_EXTENSION = ".mp3"
    private const val MAX_EXTENSION_LENGTH = 4
    private const val FULL_PERCENT = 100

    /**
     * The newest [count] episodes (episodes without a date count as oldest), minus those already on the device:
     * what to download when subscribing.
     */
    fun newestEpisodeIds(episodes: List<EpisodeEntity>, count: Int): List<Long> =
        episodes
            .sortedWith(compareBy<EpisodeEntity> { it.publishedAt == null }.thenByDescending { it.publishedAt })
            .take(count)
            .filter { it.filePath == null }
            .map { it.id }

    /** The audio file's extension, including the dot, taken from the URL's file name; ".mp3" when there is none. */
    fun fileExtension(audioUrl: String): String {
        val fileName = audioUrl.toHttpUrlOrNull()?.pathSegments?.lastOrNull() ?: return DEFAULT_EXTENSION
        val dot = fileName.lastIndexOf('.')
        if (dot < 0) return DEFAULT_EXTENSION
        val extension = fileName.substring(dot + 1)
        if (extension.isEmpty() || extension.length > MAX_EXTENSION_LENGTH || !extension.all { it.isLetterOrDigit() }) {
            return DEFAULT_EXTENSION
        }
        return "." + extension.lowercase(Locale.ROOT)
    }

    /** Null when the total size isn't known. */
    fun percent(downloadedBytes: Long, totalBytes: Long): Int? =
        if (totalBytes <= 0) null else (downloadedBytes * FULL_PERCENT / totalBytes).toInt()
}
