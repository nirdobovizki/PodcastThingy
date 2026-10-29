package com.nbdtech.podcastthingy.data.covers

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection

/**
 * Saves cover images on the device so they show offline and in the car. [http] should have an HTTP cache: refreshing
 * a cover then asks the server whether it changed instead of downloading it again.
 */
class CoverStore(private val directory: File, private val http: OkHttpClient) {

    private companion object {
        const val COVER_EXTENSION = ".img"
        const val PARTIAL_FILE_EXTENSION = ".part"
    }

    /**
     * Downloads the image at [url] to a new file whose name starts with [namePrefix]. Returns the new file, or null
     * when the download failed or [current] (the cover saved before) is still up to date. Each save gets a new file
     * name so screens showing the old file notice the change.
     */
    suspend fun save(url: String, namePrefix: String, current: File?): File? = withContext(Dispatchers.IO) {
        directory.mkdirs()
        val file = File(directory, "$namePrefix-${System.currentTimeMillis()}$COVER_EXTENSION")
        val partialFile = File(file.path + PARTIAL_FILE_EXTENSION)
        try {
            val saved = http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) return@use false
                // No network response, or a 304: the HTTP cache confirmed the image hasn't changed.
                val network = response.networkResponse
                val unchanged = network == null || network.code == HttpURLConnection.HTTP_NOT_MODIFIED
                if (unchanged && current != null && current.exists()) return@use false
                val body = response.body ?: return@use false
                partialFile.outputStream().use { body.byteStream().copyTo(it) }
                partialFile.renameTo(file)
            }
            if (saved) file else null
        } catch (e: IOException) {
            null
        } catch (e: IllegalArgumentException) {
            // OkHttp rejects URLs that aren't http or https.
            null
        } finally {
            partialFile.delete()
        }
    }

    suspend fun delete(paths: List<String>) {
        withContext(Dispatchers.IO) { paths.forEach { File(it).delete() } }
    }
}
