package com.nbdtech.podcastthingy

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.nbdtech.podcastthingy.ui.AppNavHost
import com.nbdtech.podcastthingy.ui.theme.PodcastThingyTheme

class MainActivity : ComponentActivity() {

    companion object {
        /** Set by the home screen widget: open the Player, whatever screen the app was on. */
        const val EXTRA_OPEN_PLAYER = "openPlayer"
    }

    private val app: PodcastThingyApp
        get() = application as PodcastThingyApp

    // Asked again at every start while missing; the app works without it, just without notifications.
    // Counts the requests to open the Player; each new value takes the app back to it.
    private var openPlayerRequests by mutableIntStateOf(0)

    private val requestNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark, so system bar icons must always be light.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            PodcastThingyTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppNavHost(
                        repository = app.repository,
                        opmlImporter = app.opmlImporter,
                        backupRestorer = app.backupRestorer,
                        downloadScheduler = app.downloadScheduler,
                        playback = app.playback,
                        playbackPrefs = app.playbackPrefs,
                        nightlyPrefs = app.nightlyPrefs,
                        settingsPrefs = app.settingsPrefs,
                        openPlayerRequests = openPlayerRequests,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.systemBars),
                    )
                }
            }
        }
        // A recreated activity has already handled its intent and asked for permissions.
        if (savedInstanceState == null) {
            askForMissingPermissions()
            openFileFrom(intent)
        }
    }

    // The player is controlled through the playback service while the app is visible.
    override fun onStart() {
        super.onStart()
        app.playback.connect()
    }

    override fun onStop() {
        app.playback.disconnect()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) openPlayerRequests++
        openFileFrom(intent)
    }

    // Notifications are the only permission the app asks for (Android 13 and later).
    private fun askForMissingPermissions() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
            requestNotifications.launch(permission)
        }
    }

    // An OPML or backup file opened or shared from another app.
    private fun openFileFrom(intent: Intent) {
        val uri = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        } ?: return
        app.receivedFileOpener.open(uri)
    }
}
