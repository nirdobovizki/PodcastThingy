package com.nbdtech.podcastthingy.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.nbdtech.podcastthingy.ui.theme.Divider

private val TRACK_HEIGHT = 4.dp
private val THUMB_RADIUS = 8.dp

/**
 * The Player's progress bar: a thin track with a round thumb. Drag the thumb or tap the track to seek; [onSeek]
 * gets the new position as a fraction when the finger lifts. While dragging the bar follows the finger.
 */
@Composable
fun SeekBar(fraction: Float, onSeek: (Float) -> Unit, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    var dragFraction: Float? by remember { mutableStateOf(null) }
    // The gesture handlers below start once and keep running: they get the latest onSeek through this, so a seek
    // goes to the episode showing now, not the one that showed when the bar first appeared.
    val currentOnSeek by rememberUpdatedState(onSeek)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            // Tall enough to grab easily; only the track is drawn.
            .height(32.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset -> currentOnSeek((offset.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> dragFraction = (offset.x / size.width).coerceIn(0f, 1f) },
                    onHorizontalDrag = { change, _ -> dragFraction = (change.position.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = {
                        dragFraction?.let { currentOnSeek(it) }
                        dragFraction = null
                    },
                    onDragCancel = { dragFraction = null },
                )
            },
    ) {
        val shown = (dragFraction ?: fraction).coerceIn(0f, 1f)
        val trackHeight = TRACK_HEIGHT.toPx()
        val thumbRadius = THUMB_RADIUS.toPx()
        val top = (size.height - trackHeight) / 2
        val corner = CornerRadius(trackHeight / 2)
        drawRoundRect(Divider, Offset(0f, top), Size(size.width, trackHeight), corner)
        drawRoundRect(accent, Offset(0f, top), Size(size.width * shown, trackHeight), corner)
        drawCircle(accent, thumbRadius, Offset(size.width * shown, size.height / 2))
    }
}
