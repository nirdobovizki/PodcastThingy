package com.nbdtech.podcastthingy.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val BarCount = 5
private val IconWidth = 34.dp
private val IconHeight = 24.5.dp
private val BarHeight = 2.5.dp
private val BarPitch = 5.5.dp
private val CutoutTop = 5.dp
private val CutoutWidth = 24.dp

// A 5-bar list with the queue count in a black cutout on the left, as on the design canvas.
@Composable
fun QueueCountIcon(count: Int, color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(IconWidth, IconHeight)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val barHeight = BarHeight.toPx()
            val radius = CornerRadius(1.dp.toPx())
            for (i in 0 until BarCount) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(0f, i * BarPitch.toPx()),
                    size = Size(size.width, barHeight),
                    cornerRadius = radius,
                )
            }
        }
        Box(
            modifier = Modifier
                .offset(y = CutoutTop)
                .size(CutoutWidth, IconHeight - CutoutTop)
                .background(Color.Black)
                .padding(start = 1.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = count.toString(),
                color = color,
                style = TextStyle(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    lineHeight = 18.sp,
                ),
            )
        }
    }
}
