package com.nbdtech.podcastthingy.playback

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackRulesTest {

    @Test
    fun speedsCycleInOrder() {
        assertEquals(1.5f, PlaybackRules.nextSpeed(1f))
        assertEquals(2f, PlaybackRules.nextSpeed(1.5f))
        assertEquals(2.5f, PlaybackRules.nextSpeed(2f))
        assertEquals(3f, PlaybackRules.nextSpeed(2.5f))
    }

    @Test
    fun speedWrapsAroundAfterTheFastest() {
        assertEquals(1f, PlaybackRules.nextSpeed(3f))
    }

    @Test
    fun unknownSpeedGoesBackToNormal() {
        assertEquals(1f, PlaybackRules.nextSpeed(0.8f))
    }

    @Test
    fun speedLabels() {
        assertEquals("1", PlaybackRules.speedLabel(1f))
        assertEquals("1.25", PlaybackRules.speedLabel(1.25f))
        assertEquals("1.5", PlaybackRules.speedLabel(1.5f))
        assertEquals("2", PlaybackRules.speedLabel(2f))
    }

    @Test
    fun timeUnderAnHour() {
        assertEquals("0:00", PlaybackRules.formatTime(0))
        assertEquals("0:09", PlaybackRules.formatTime(9_999))
        assertEquals("18:42", PlaybackRules.formatTime((18 * 60 + 42) * 1000L))
    }

    @Test
    fun timeOverAnHour() {
        assertEquals("1:02:03", PlaybackRules.formatTime((3600 + 2 * 60 + 3) * 1000L))
    }

    @Test
    fun negativeTimeIsZero() {
        assertEquals("0:00", PlaybackRules.formatTime(-500))
    }

    @Test
    fun remainingTime() {
        assertEquals(26 * 60 * 1000L, PlaybackRules.remaining(positionMs = 60_000, durationMs = 27 * 60 * 1000L))
        assertEquals(0L, PlaybackRules.remaining(positionMs = 90_000, durationMs = 60_000))
    }

    @Test
    fun anEpisodeThatPlaysHasNoProblem() {
        assertEquals(null, PlaybackRules.problem(fileMissing = false, playFailed = false))
    }

    @Test
    fun aFailedPlayShowsCantPlay() {
        assertEquals(PlayerProblem.CANT_PLAY, PlaybackRules.problem(fileMissing = false, playFailed = true))
    }

    @Test
    fun aMissingFileShowsMissingFileEvenWhenPlayingFailed() {
        assertEquals(PlayerProblem.MISSING_FILE, PlaybackRules.problem(fileMissing = true, playFailed = false))
        assertEquals(PlayerProblem.MISSING_FILE, PlaybackRules.problem(fileMissing = true, playFailed = true))
    }

    @Test
    fun nothingChangesWhileTheLoadedEpisodeIsQueued() {
        assertEquals(null, PlaybackRules.afterQueueChange(loadedEpisodeId = 2, queue = listOf(1, 2), playing = true))
    }

    @Test
    fun nothingChangesWithNothingLoaded() {
        assertEquals(null, PlaybackRules.afterQueueChange(loadedEpisodeId = null, queue = listOf(1), playing = false))
    }

    @Test
    fun aLoadedEpisodeThatLeftTheQueueIsReplacedByTheTopAndKeepsPlaying() {
        assertEquals(
            PlayerUpdate.Replace(episodeId = 3, play = true),
            PlaybackRules.afterQueueChange(loadedEpisodeId = 2, queue = listOf(3, 1), playing = true),
        )
    }

    @Test
    fun aPausedLoadedEpisodeThatLeftTheQueueIsReplacedPaused() {
        assertEquals(
            PlayerUpdate.Replace(episodeId = 3, play = false),
            PlaybackRules.afterQueueChange(loadedEpisodeId = 2, queue = listOf(3), playing = false),
        )
    }

    @Test
    fun theLastEpisodeLeavingTheQueueStopsThePlayer() {
        assertEquals(
            PlayerUpdate.Stop,
            PlaybackRules.afterQueueChange(loadedEpisodeId = 2, queue = emptyList(), playing = true),
        )
    }

    @Test
    fun undoingTheRemovalOfTheTopEpisodePutsItBackInThePlayerPlaying() {
        assertEquals(
            PlayerUpdate.Replace(episodeId = 2, play = true),
            PlaybackRules.afterUndoRemove(restoredEpisodeId = 2, position = 0, loadedEpisodeId = 3, playing = true),
        )
    }

    @Test
    fun undoingTheRemovalOfTheTopEpisodeWhilePausedPutsItBackPaused() {
        assertEquals(
            PlayerUpdate.Replace(episodeId = 2, play = false),
            PlaybackRules.afterUndoRemove(restoredEpisodeId = 2, position = 0, loadedEpisodeId = 3, playing = false),
        )
    }

    @Test
    fun undoingTheRemovalOfAnEpisodeFurtherDownLeavesThePlayerAlone() {
        assertEquals(
            null,
            PlaybackRules.afterUndoRemove(restoredEpisodeId = 2, position = 1, loadedEpisodeId = 3, playing = true),
        )
    }

    @Test
    fun undoingARemovalWithNothingLoadedLeavesThePlayerAlone() {
        assertEquals(
            null,
            PlaybackRules.afterUndoRemove(restoredEpisodeId = 2, position = 0, loadedEpisodeId = null, playing = false),
        )
    }

    @Test
    fun undoingTheRemovalOfTheEpisodeStillLoadedLeavesThePlayerAlone() {
        assertEquals(
            null,
            PlaybackRules.afterUndoRemove(restoredEpisodeId = 2, position = 0, loadedEpisodeId = 2, playing = true),
        )
    }

    private val fileNotFound = PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND

    @Test
    fun inTheCarAMissingOrDamagedFileSkipsToTheNextEpisode() {
        val damaged = PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
        val unknownFormat = PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
        assertEquals(true, PlaybackRules.skipsAfterError(fileNotFound, inCar = true, playing = true, skippedLast = false))
        assertEquals(true, PlaybackRules.skipsAfterError(damaged, inCar = true, playing = true, skippedLast = false))
        assertEquals(true, PlaybackRules.skipsAfterError(unknownFormat, inCar = true, playing = true, skippedLast = false))
    }

    @Test
    fun onThePhoneAFileThatCantPlayShowsItsErrorInstead() {
        assertEquals(false, PlaybackRules.skipsAfterError(fileNotFound, inCar = false, playing = true, skippedLast = false))
    }

    @Test
    fun anEpisodeThatWasntAskedToPlayIsNotSkipped() {
        // The car connecting loads the Player's episode without playing it.
        assertEquals(false, PlaybackRules.skipsAfterError(fileNotFound, inCar = true, playing = false, skippedLast = false))
    }

    @Test
    fun aSecondFileInARowThatCantPlayStopsInsteadOfSkippingOn() {
        assertEquals(false, PlaybackRules.skipsAfterError(fileNotFound, inCar = true, playing = true, skippedLast = true))
    }

    @Test
    fun anErrorThatIsntAboutTheFileIsNotSkipped() {
        // The audio output failing can pass; the episode itself is fine.
        val audioOutput = PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
        assertEquals(false, PlaybackRules.skipsAfterError(audioOutput, inCar = true, playing = true, skippedLast = false))
    }

    @Test
    fun swipingAwayKeepsTheServiceWhilePlaying() {
        assertEquals(
            true,
            PlaybackRules.keepServiceWhenAppRemoved(playWhenReady = true, hasEpisode = true, loading = false),
        )
    }

    @Test
    fun swipingAwayStopsTheServiceWhenPaused() {
        assertEquals(
            false,
            PlaybackRules.keepServiceWhenAppRemoved(playWhenReady = false, hasEpisode = true, loading = false),
        )
    }

    @Test
    fun swipingAwayStopsTheServiceWithNothingLoaded() {
        assertEquals(
            false,
            PlaybackRules.keepServiceWhenAppRemoved(playWhenReady = true, hasEpisode = false, loading = false),
        )
    }

    @Test
    fun swipingAwayKeepsTheServiceWhileAnEpisodeGetsReady() {
        assertEquals(
            true,
            PlaybackRules.keepServiceWhenAppRemoved(playWhenReady = false, hasEpisode = false, loading = true),
        )
    }

    private val pausedReady = SessionPlayback(playWhenReady = false, playbackState = Player.STATE_READY, isPlaying = false)

    @Test
    fun anEpisodeGettingReadyToPlayShowsAsBufferingAndAboutToPlay() {
        assertEquals(
            SessionPlayback(playWhenReady = true, playbackState = Player.STATE_BUFFERING, isPlaying = false),
            PlaybackRules.sessionPlayback(pausedReady, starting = true, placeholder = false),
        )
    }

    @Test
    fun theEpisodeItReplacesStillPlayingShowsAsNotPlaying() {
        val playing = SessionPlayback(playWhenReady = true, playbackState = Player.STATE_READY, isPlaying = true)
        assertEquals(
            SessionPlayback(playWhenReady = true, playbackState = Player.STATE_BUFFERING, isPlaying = false),
            PlaybackRules.sessionPlayback(playing, starting = true, placeholder = false),
        )
    }

    @Test
    fun anEpisodeShownWhileMeasuredAndPausedShowsAsBufferingAndPaused() {
        val idle = SessionPlayback(playWhenReady = false, playbackState = Player.STATE_IDLE, isPlaying = false)
        assertEquals(
            SessionPlayback(playWhenReady = false, playbackState = Player.STATE_BUFFERING, isPlaying = false),
            PlaybackRules.sessionPlayback(idle, starting = false, placeholder = true),
        )
    }

    @Test
    fun withNothingGettingReadyThePlayerShowsAsItIs() {
        assertEquals(pausedReady, PlaybackRules.sessionPlayback(pausedReady, starting = false, placeholder = false))
    }

    @Test
    fun sessionQueueIsTheQueueWithTheLoadedEpisodeOnTop() {
        assertEquals(listOf(1L, 2L, 3L), PlaybackRules.sessionQueue(loadedEpisodeId = 1, queue = listOf(1, 2, 3)))
    }

    @Test
    fun aLoadedEpisodeLowerInTheQueueMovesToTheTop() {
        assertEquals(listOf(2L, 1L, 3L), PlaybackRules.sessionQueue(loadedEpisodeId = 2, queue = listOf(1, 2, 3)))
    }

    @Test
    fun aLoadedEpisodeNotQueuedIsStillOnTop() {
        assertEquals(listOf(9L, 1L, 2L), PlaybackRules.sessionQueue(loadedEpisodeId = 9, queue = listOf(1, 2)))
    }

    @Test
    fun choosingTheLoadedEpisodeInTheCarsQueuePlaysItFromWhereItIs() {
        assertEquals(PlaylistChoice.PLAY_LOADED, PlaybackRules.playlistChoice(mediaItemIndex = 0, playlistSize = 3))
    }

    @Test
    fun choosingAQueuedEpisodeInTheCarsQueuePlaysIt() {
        assertEquals(PlaylistChoice.PLAY_QUEUED, PlaybackRules.playlistChoice(mediaItemIndex = 2, playlistSize = 3))
    }

    @Test
    fun anItemNotInThePlaylistIsLeftToThePlayer() {
        assertEquals(PlaylistChoice.NONE, PlaybackRules.playlistChoice(mediaItemIndex = 3, playlistSize = 3))
        assertEquals(PlaylistChoice.NONE, PlaybackRules.playlistChoice(mediaItemIndex = 0, playlistSize = 0))
    }

    @Test
    fun theSessionSendsTheAppsCoverOverOneEmbeddedInTheFile() {
        assertEquals(SessionCover.APP_COVER, PlaybackRules.sessionCover(hasAppCover = true, hasEmbeddedCover = true))
        assertEquals(SessionCover.APP_COVER, PlaybackRules.sessionCover(hasAppCover = true, hasEmbeddedCover = false))
    }

    @Test
    fun withoutTheAppsCoverTheSessionSendsTheEmbeddedOne() {
        assertEquals(
            SessionCover.EMBEDDED_COVER,
            PlaybackRules.sessionCover(hasAppCover = false, hasEmbeddedCover = true),
        )
    }

    @Test
    fun withNoCoverTheSessionSendsNone() {
        assertEquals(SessionCover.NONE, PlaybackRules.sessionCover(hasAppCover = false, hasEmbeddedCover = false))
    }
}
