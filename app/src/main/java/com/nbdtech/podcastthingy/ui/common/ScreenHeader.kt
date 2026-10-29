package com.nbdtech.podcastthingy.ui.common

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.ui.icons.AppIcons

/** [onTitleLongClick] is for hidden debug tools; leave it null otherwise. */
@Composable
fun ScreenHeader(
    title: String,
    onBack: () -> Unit,
    onTitleLongClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    var titleModifier = Modifier.padding(start = 6.dp)
    if (onTitleLongClick != null) {
        titleModifier = titleModifier.combinedClickable(onClick = {}, onLongClick = onTitleLongClick)
    }
    Row(
        modifier = Modifier.padding(start = 8.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(AppIcons.Back, contentDescription = stringResource(R.string.back))
        }
        Text(
            text = title,
            modifier = Modifier
                .weight(1f)
                .then(titleModifier),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        actions()
    }
}
