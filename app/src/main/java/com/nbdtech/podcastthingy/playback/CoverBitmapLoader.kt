package com.nbdtech.podcastthingy.playback

import android.graphics.Bitmap
import androidx.annotation.OptIn
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.ListenableFuture

/**
 * Loads the cover image the media session sends with the episode, to the car, the notification and the lock screen,
 * as [PlaybackRules.sessionCover] chooses it. Media3 on its own prefers a cover embedded in the audio file.
 */
@OptIn(UnstableApi::class)
class CoverBitmapLoader(private val loader: BitmapLoader) : BitmapLoader by loader {

    override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap>? {
        val appCover = metadata.artworkUri
        val embeddedCover = metadata.artworkData
        return when (PlaybackRules.sessionCover(appCover != null, embeddedCover != null)) {
            SessionCover.APP_COVER -> appCover?.let { loader.loadBitmap(it) }
            SessionCover.EMBEDDED_COVER -> embeddedCover?.let { loader.decodeBitmap(it) }
            SessionCover.NONE -> null
        }
    }
}
