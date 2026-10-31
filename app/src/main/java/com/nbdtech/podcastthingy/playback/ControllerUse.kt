package com.nbdtech.podcastthingy.playback

/**
 * When the UI's media controller can be released: once the app is no longer visible and no operation started through
 * it is still running. An episode getting ready takes seconds, and a released controller would silently drop its
 * play. Used on the main thread only.
 */
class ControllerUse {

    private var running = 0
    private var stopped = false

    /** An operation through the controller starts. */
    fun begin() {
        running++
    }

    /** The operation ended; returns whether to release the controller now. */
    fun end(): Boolean {
        running--
        return stopped && running == 0
    }

    /** The app is no longer visible; returns whether to release the controller now. */
    fun stop(): Boolean {
        stopped = true
        return running == 0
    }

    /** The app is visible again; returns whether the controller kept for a running operation is still there. */
    fun start(): Boolean {
        val kept = stopped && running > 0
        stopped = false
        return kept
    }
}
