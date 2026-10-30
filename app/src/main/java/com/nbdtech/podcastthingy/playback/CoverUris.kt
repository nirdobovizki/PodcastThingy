package com.nbdtech.podcastthingy.playback

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import java.io.File

// Covers for the player, the notification and the car. Saved covers are shared as content URIs, since the car
// (Android Auto, another app) can't read the app's files directly.
class CoverUris(private val context: Context) {

    private companion object {
        const val FILE_PROVIDER_SUFFIX = ".files"
    }

    /** The episode's saved cover, else the podcast's saved cover, else the podcast's cover online. */
    fun of(item: QueueEpisode): Uri? {
        val savedCover = item.episode.coverPath ?: item.podcastCoverPath
        if (savedCover != null) {
            return FileProvider.getUriForFile(context, context.packageName + FILE_PROVIDER_SUFFIX, File(savedCover))
        }
        return item.podcastArtworkUrl?.toUri()
    }

    /** Lets another app (the car) read [uri] when it's one of the app's own files. */
    fun grantTo(packageName: String, uri: Uri?) {
        if (uri == null || uri.authority != context.packageName + FILE_PROVIDER_SUFFIX) return
        context.grantUriPermission(packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
