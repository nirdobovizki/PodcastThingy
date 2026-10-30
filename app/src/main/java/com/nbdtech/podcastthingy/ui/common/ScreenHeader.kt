package com.nbdtech.podcastthingy.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.ui.icons.AppIcons

/**
 * The back arrow and the screen's title, tapped together to go back: the tap area runs from the screen's edge to
 * the end of the title. [onTitleLongClick] is for hidden debug tools; leave it null otherwise.
 */
@Composable
fun ScreenHeader(
    title: String,
    onBack: () -> Unit,
    onTitleLongClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier.padding(end = 12.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The free width goes to this box, so the actions end up at the end; the back area takes what it needs at
        // its start, and a long title is cut off rather than pushing the actions off screen.
        Box(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .combinedClickable(role = Role.Button, onClick = onBack, onLongClick = onTitleLongClick)
                    .padding(start = 8.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackArrow(stringResource(R.string.back))
                Text(
                    text = title,
                    modifier = Modifier.padding(start = 6.dp),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}

/** A back arrow alone, for screens without a title next to it; its tap area runs from the screen's edge. */
@Composable
fun BackButton(label: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clickable(role = Role.Button, onClick = onBack)
            .padding(start = 8.dp),
    ) {
        BackArrow(label)
    }
}

// Where the arrow sits is the same as in the icon buttons these replace.
@Composable
private fun BackArrow(label: String) {
    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(AppIcons.Back, contentDescription = label)
    }
}
