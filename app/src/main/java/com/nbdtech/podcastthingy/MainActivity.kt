package com.nbdtech.podcastthingy

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import com.nbdtech.podcastthingy.ui.AppNavHost
import com.nbdtech.podcastthingy.ui.theme.PodcastThingyTheme

class MainActivity : ComponentActivity() {

    private val app: PodcastThingyApp
        get() = application as PodcastThingyApp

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
                        modifier = Modifier.windowInsetsPadding(WindowInsets.systemBars),
                    )
                }
            }
        }
        // A recreated activity has already handled its intent.
        if (savedInstanceState == null) openFileFrom(intent)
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
        openFileFrom(intent)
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
