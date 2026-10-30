package com.nbdtech.podcastthingy.playback

import com.nbdtech.podcastthingy.data.settings.AndroidAutoPriority

/** The Player's extra buttons, which Android Auto shows as custom actions. */
enum class CarAction { SKIP_BACK, SPEED, SKIP_FORWARD, NOT_INTERESTED }

object CarActions {

    /** Android Auto, on the phone; the Desktop Head Unit connects through it too. */
    private const val ANDROID_AUTO_PACKAGE = "com.google.android.projection.gearhead"

    /**
     * The custom actions in the order the Android Auto priority setting gives them; some head units show only the
     * first 3 (spec: Player, Android Auto constraints).
     */
    fun order(priority: AndroidAutoPriority): List<CarAction> = when (priority) {
        AndroidAutoPriority.SPEED ->
            listOf(CarAction.SKIP_BACK, CarAction.SPEED, CarAction.SKIP_FORWARD, CarAction.NOT_INTERESTED)
        AndroidAutoPriority.SKIP ->
            listOf(CarAction.SKIP_BACK, CarAction.SKIP_FORWARD, CarAction.NOT_INTERESTED, CarAction.SPEED)
    }

    /** Whether a controller connecting to the playback service is the car. */
    fun isCar(packageName: String): Boolean = packageName == ANDROID_AUTO_PACKAGE
}
