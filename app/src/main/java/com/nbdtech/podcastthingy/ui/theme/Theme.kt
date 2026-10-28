package com.nbdtech.podcastthingy.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PodcastThingyColors = darkColorScheme(
    primary = Accent,
    onPrimary = Background,
    background = Background,
    onBackground = TextPrimary,
    surface = Background,
    onSurface = TextPrimary,
    surfaceVariant = Surface,
    onSurfaceVariant = TextSecondary,
    outline = Divider,
    error = Danger,
    onError = Background,
)

@Composable
fun PodcastThingyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PodcastThingyColors, content = content)
}
