package com.nbdtech.podcastthingy.data.backup

import com.nbdtech.podcastthingy.data.settings.AndroidAutoPriority
import com.nbdtech.podcastthingy.data.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupFormatTest {

    private val backup = Backup(
        settings = AppSettings(
            skipForwardSeconds = 15,
            normalizeVolume = false,
            androidAutoPriority = AndroidAutoPriority.SKIP,
            nightlyHour = 3,
            nightlyMinute = 30,
            minFreeGigabytes = 2,
            subscribeMaxAgeMonths = 12,
        ),
        speed = 1.5f,
        podcasts = listOf(
            BackupPodcast("https://a.example/feed", "Podcast A", lastDownloadedGuid = "a-3"),
            BackupPodcast("https://b.example/feed", "Podcast B", lastDownloadedGuid = null),
        ),
        episodes = listOf(
            BackupEpisode("https://a.example/feed", "a-3", played = false, positionMs = 61_000),
            BackupEpisode("https://a.example/feed", "a-2", played = true, positionMs = 0),
        ),
    )

    @Test
    fun aBackupReadsBackTheSame() {
        assertEquals(backup, BackupFormat.read(BackupFormat.write(backup)))
    }

    @Test
    fun settingsMissingFromTheFileGetTheirDefaults() {
        // A backup from an older version without the newer settings.
        val text = """{"format":"podcast-thingy-backup","version":1,"settings":{"skipForwardSeconds":45},"speed":1,
            "podcasts":[],"episodes":[]}"""
        val read = BackupFormat.read(text)
        assertEquals(AppSettings(skipForwardSeconds = 45), read.settings)
    }

    @Test
    fun anUnknownAndroidAutoPriorityGetsTheDefault() {
        val text = """{"format":"podcast-thingy-backup","version":1,"settings":{"androidAutoPriority":"VOICE"},
            "speed":1,"podcasts":[],"episodes":[]}"""
        assertEquals(AndroidAutoPriority.SPEED, BackupFormat.read(text).settings.androidAutoPriority)
    }

    @Test(expected = BackupFormatException::class)
    fun anotherKindOfJsonIsRejected() {
        BackupFormat.read("""{"results":[]}""")
    }

    @Test(expected = BackupFormatException::class)
    fun aNewerBackupVersionIsRejected() {
        BackupFormat.read("""{"format":"podcast-thingy-backup","version":99,"settings":{},"speed":1,"podcasts":[],
            "episodes":[]}""")
    }

    @Test(expected = BackupFormatException::class)
    fun brokenJsonIsRejected() {
        BackupFormat.read("""{"format":"podcast-thingy-backup",""")
    }

    @Test
    fun backupFilesAreToldApartFromOpml() {
        assertTrue(BackupFormat.looksLikeBackup("  \n{\"format\":\"podcast-thingy-backup\"}"))
        assertFalse(BackupFormat.looksLikeBackup("<?xml version=\"1.0\"?><opml/>"))
        assertFalse(BackupFormat.looksLikeBackup(""))
    }
}
