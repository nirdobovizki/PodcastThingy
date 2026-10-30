package com.nbdtech.podcastthingy.ui.firstrun

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.ui.icons.AppIcons
import com.nbdtech.podcastthingy.ui.theme.BannerTrack
import com.nbdtech.podcastthingy.ui.theme.FirstRunText

/** Shown in place of the Player while there are no subscriptions: the three ways to get started. */
@Composable
fun FirstRunScreen(onFindPodcast: () -> Unit, onImportOpml: () -> Unit, onRestoreBackup: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 32.dp, end = 32.dp, bottom = 48.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .background(colors.primary, RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Microphone, contentDescription = null, Modifier.size(44.dp), tint = colors.onPrimary)
            }
            Text(
                text = stringResource(R.string.app_name),
                color = colors.onBackground,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 34.sp,
                modifier = Modifier.padding(top = 28.dp),
            )
            Text(
                text = stringResource(R.string.first_run_message),
                color = FirstRunText,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Button(
            onClick = onFindPodcast,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
        ) {
            Icon(AppIcons.Search, contentDescription = null, Modifier.size(20.dp))
            Text(
                stringResource(R.string.first_run_find_podcast),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        OutlinedButton(
            onClick = onImportOpml,
            modifier = Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .heightIn(min = 56.dp),
            border = BorderStroke(1.dp, BannerTrack),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colors.surfaceVariant,
                contentColor = colors.onBackground,
            ),
        ) {
            Icon(AppIcons.Import, contentDescription = null, Modifier.size(20.dp))
            Text(
                stringResource(R.string.first_run_import_opml),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        TextButton(
            onClick = onRestoreBackup,
            modifier = Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(
                stringResource(R.string.settings_restore_backup),
                color = colors.onSurfaceVariant,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
