package com.nbdtech.podcastthingy.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.ui.common.PlaceholderMessage
import com.nbdtech.podcastthingy.ui.common.ScreenHeader

// Temporary Settings screen with the OPML import and export buttons. The real Settings rows arrive in step 12.
@Composable
fun SettingsPlaceholderScreen(
    onBack: () -> Unit,
    onImportOpml: () -> Unit,
    onExportOpml: () -> Unit,
    onOpenDebugMenu: (() -> Unit)?,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Long-pressing the title opens the debug menu in debug builds.
        ScreenHeader(title = stringResource(R.string.settings), onBack = onBack, onTitleLongClick = onOpenDebugMenu)
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsButton(stringResource(R.string.import_opml), onImportOpml)
            SettingsButton(stringResource(R.string.export_opml), onExportOpml)
        }
        PlaceholderMessage(stringResource(R.string.placeholder_settings))
    }
}

@Composable
private fun SettingsButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = MaterialTheme.colorScheme.onBackground)
    }
}
