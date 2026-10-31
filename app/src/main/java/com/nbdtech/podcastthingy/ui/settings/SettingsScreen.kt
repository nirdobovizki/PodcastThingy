package com.nbdtech.podcastthingy.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.settings.AndroidAutoPriority
import com.nbdtech.podcastthingy.data.settings.AppSettings
import com.nbdtech.podcastthingy.data.settings.SettingLimit
import com.nbdtech.podcastthingy.ui.common.ScreenHeader
import com.nbdtech.podcastthingy.ui.icons.AppIcons
import com.nbdtech.podcastthingy.ui.theme.BannerTrack
import com.nbdtech.podcastthingy.ui.theme.Surface
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val nightlyTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

private const val DISABLED_ALPHA = 0.4f

/** A number setting being edited: its title, current value, limits, and how to store the new value. */
private class NumberEdit(
    val title: String,
    val value: Int,
    val limit: SettingLimit,
    val save: (AppSettings, Int) -> AppSettings,
)

/**
 * Every setting from the spec, grouped as on the canvas. [onUpdate] stores a change; [onNightlyTimeChange] also
 * moves the scheduled nightly download. [onOpenDebugMenu] is set in debug builds only; long-pressing the title
 * calls it.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onNightlyTimeChange: (hour: Int, minute: Int) -> Unit,
    onImportOpml: () -> Unit,
    onExportOpml: () -> Unit,
    onCreateBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onOpenDebugMenu: (() -> Unit)?,
) {
    var numberEdit: NumberEdit? by remember { mutableStateOf(null) }
    var editingNightlyTime by remember { mutableStateOf(false) }
    var editingAndroidAutoPriority by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Long-pressing the title opens the debug menu in debug builds.
        ScreenHeader(title = stringResource(R.string.settings), onBack = onBack, onTitleLongClick = onOpenDebugMenu)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            SectionHeader(stringResource(R.string.settings_playback))
            val skipForwardTitle = stringResource(R.string.settings_skip_forward)
            ValueRow(skipForwardTitle, value = stringResource(R.string.settings_seconds, settings.skipForwardSeconds)) {
                numberEdit = NumberEdit(skipForwardTitle, settings.skipForwardSeconds, SettingLimit.SKIP_SECONDS) { s, v ->
                    s.copy(skipForwardSeconds = v)
                }
            }
            val skipBackTitle = stringResource(R.string.settings_skip_back)
            ValueRow(skipBackTitle, value = stringResource(R.string.settings_seconds, settings.skipBackSeconds)) {
                numberEdit = NumberEdit(skipBackTitle, settings.skipBackSeconds, SettingLimit.SKIP_SECONDS) { s, v ->
                    s.copy(skipBackSeconds = v)
                }
            }
            SwitchRow(
                stringResource(R.string.settings_normalize_volume),
                subtitle = stringResource(R.string.settings_normalize_volume_hint),
                checked = settings.normalizeVolume,
            ) { checked -> onUpdate { it.copy(normalizeVolume = checked) } }
            SwitchRow(
                stringResource(R.string.settings_auto_play),
                subtitle = stringResource(R.string.settings_auto_play_hint),
                checked = settings.autoPlayOnAndroidAuto,
            ) { checked -> onUpdate { it.copy(autoPlayOnAndroidAuto = checked) } }
            ValueRow(
                stringResource(R.string.settings_android_auto_priority),
                subtitle = stringResource(R.string.settings_android_auto_priority_hint),
                value = priorityName(settings.androidAutoPriority),
            ) { editingAndroidAutoPriority = true }

            SectionHeader(stringResource(R.string.settings_queue))
            val spacingTitle = stringResource(R.string.settings_spacing)
            ValueRow(
                spacingTitle,
                subtitle = stringResource(R.string.settings_spacing_hint),
                value = settings.queueSpacing.toString(),
            ) {
                numberEdit = NumberEdit(spacingTitle, settings.queueSpacing, SettingLimit.QUEUE_SPACING) { s, v ->
                    s.copy(queueSpacing = v)
                }
            }
            val pushDownTitle = stringResource(R.string.settings_push_down)
            ValueRow(
                pushDownTitle,
                subtitle = stringResource(R.string.settings_push_down_hint),
                value = settings.skipPushDown.toString(),
            ) {
                numberEdit = NumberEdit(pushDownTitle, settings.skipPushDown, SettingLimit.SKIP_PUSH_DOWN) { s, v ->
                    s.copy(skipPushDown = v)
                }
            }

            SectionHeader(stringResource(R.string.settings_downloads))
            ValueRow(
                stringResource(R.string.settings_nightly_time),
                value = nightlyTimeFormatter.format(LocalTime.of(settings.nightlyHour, settings.nightlyMinute)),
            ) { editingNightlyTime = true }
            SwitchRow(stringResource(R.string.settings_wifi_only), subtitle = null, checked = settings.wifiOnly) { checked ->
                onUpdate { it.copy(wifiOnly = checked) }
            }
            val onSubscribeTitle = stringResource(R.string.settings_episodes_on_subscribe)
            ValueRow(
                onSubscribeTitle,
                value = stringResource(R.string.settings_latest, settings.episodesOnSubscribe),
            ) {
                numberEdit = NumberEdit(
                    onSubscribeTitle,
                    settings.episodesOnSubscribe,
                    SettingLimit.EPISODES_ON_SUBSCRIBE,
                ) { s, v -> s.copy(episodesOnSubscribe = v) }
            }
            val maxAgeTitle = stringResource(R.string.settings_subscribe_max_age)
            ValueRow(
                maxAgeTitle,
                subtitle = stringResource(R.string.settings_subscribe_max_age_hint),
                value = pluralStringResource(
                    R.plurals.settings_months,
                    settings.subscribeMaxAgeMonths,
                    settings.subscribeMaxAgeMonths,
                ),
            ) {
                numberEdit = NumberEdit(
                    maxAgeTitle,
                    settings.subscribeMaxAgeMonths,
                    SettingLimit.SUBSCRIBE_MAX_AGE_MONTHS,
                ) { s, v -> s.copy(subscribeMaxAgeMonths = v) }
            }

            SectionHeader(stringResource(R.string.settings_storage))
            val keptTitle = stringResource(R.string.settings_played_kept)
            ValueRow(keptTitle, value = stringResource(R.string.settings_last, settings.playedEpisodesKept)) {
                numberEdit = NumberEdit(keptTitle, settings.playedEpisodesKept, SettingLimit.PLAYED_EPISODES_KEPT) { s, v ->
                    s.copy(playedEpisodesKept = v)
                }
            }
            val minFreeTitle = stringResource(R.string.settings_min_free)
            ValueRow(
                minFreeTitle,
                subtitle = stringResource(R.string.settings_min_free_hint),
                value = stringResource(R.string.settings_gigabytes, settings.minFreeGigabytes),
            ) {
                numberEdit = NumberEdit(minFreeTitle, settings.minFreeGigabytes, SettingLimit.MIN_FREE_GIGABYTES) { s, v ->
                    s.copy(minFreeGigabytes = v)
                }
            }

            SectionHeader(stringResource(R.string.settings_subscriptions))
            ActionRow(AppIcons.Import, stringResource(R.string.import_opml), subtitle = null, onClick = onImportOpml)
            ActionRow(AppIcons.Export, stringResource(R.string.settings_export_opml), subtitle = null, onClick = onExportOpml)

            SectionHeader(stringResource(R.string.settings_backup))
            ActionRow(
                AppIcons.Export,
                stringResource(R.string.settings_create_backup),
                subtitle = stringResource(R.string.settings_create_backup_hint),
                onClick = onCreateBackup,
            )
            ActionRow(
                AppIcons.Import,
                stringResource(R.string.settings_restore_backup),
                subtitle = stringResource(R.string.settings_restore_backup_hint),
                onClick = onRestoreBackup,
            )
        }
    }

    val edit = numberEdit
    if (edit != null) {
        NumberDialog(
            edit,
            onCancel = { numberEdit = null },
            onSave = { value ->
                numberEdit = null
                onUpdate { edit.save(it, value) }
            },
        )
    }
    if (editingNightlyTime) {
        NightlyTimeDialog(
            settings.nightlyHour,
            settings.nightlyMinute,
            onCancel = { editingNightlyTime = false },
            onSave = { hour, minute ->
                editingNightlyTime = false
                onNightlyTimeChange(hour, minute)
            },
        )
    }
    if (editingAndroidAutoPriority) {
        AndroidAutoPriorityDialog(
            settings.androidAutoPriority,
            onCancel = { editingAndroidAutoPriority = false },
            onSelect = { priority ->
                editingAndroidAutoPriority = false
                onUpdate { it.copy(androidAutoPriority = priority) }
            },
        )
    }
}

@Composable
private fun priorityName(priority: AndroidAutoPriority): String = stringResource(
    when (priority) {
        AndroidAutoPriority.SPEED -> R.string.settings_priority_speed
        AndroidAutoPriority.SKIP -> R.string.settings_priority_skip
    },
)

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        color = MaterialTheme.colorScheme.primary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 6.dp),
    )
}

@Composable
private fun RowTitle(title: String, subtitle: String?, modifier: Modifier) {
    Column(modifier = modifier) {
        Text(title, color = MaterialTheme.colorScheme.onBackground, fontSize = 15.sp)
        if (subtitle != null) {
            Text(
                subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

@Composable
private fun SettingRow(onClick: (() -> Unit)?, role: Role, content: @Composable RowScope.() -> Unit) {
    var modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
    if (onClick != null) modifier = modifier.clickable(role = role, onClick = onClick)
    Row(
        modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
    HorizontalDivider(color = Surface)
}

@Composable
private fun ValueRow(title: String, subtitle: String? = null, value: String, onClick: () -> Unit) {
    SettingRow(onClick, Role.Button) {
        RowTitle(title, subtitle, Modifier.weight(1f))
        Text(
            value,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 15.sp,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    SettingRow({ onCheckedChange(!checked) }, Role.Switch) {
        RowTitle(title, subtitle, Modifier.weight(1f))
        Switch(
            checked = checked,
            // The whole row toggles it.
            onCheckedChange = null,
            modifier = Modifier.padding(start = 12.dp),
            colors = SwitchDefaults.colors(
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedThumbColor = MaterialTheme.colorScheme.onBackground,
                uncheckedTrackColor = BannerTrack,
                uncheckedThumbColor = MaterialTheme.colorScheme.onBackground,
                uncheckedBorderColor = BannerTrack,
            ),
        )
    }
}

/** [onClick] null shows the row disabled. */
@Composable
private fun ActionRow(icon: ImageVector, title: String, subtitle: String?, onClick: (() -> Unit)?) {
    val alpha = if (onClick == null) DISABLED_ALPHA else 1f
    SettingRow(onClick, Role.Button) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp).alpha(alpha))
        RowTitle(
            title,
            subtitle,
            Modifier
                .weight(1f)
                .padding(start = 14.dp)
                .alpha(alpha),
        )
    }
}

@Composable
private fun NumberDialog(edit: NumberEdit, onCancel: () -> Unit, onSave: (Int) -> Unit) {
    var text by remember { mutableStateOf(edit.value.toString()) }
    val value = edit.limit.parse(text)
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(edit.title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                isError = value == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = { Text(stringResource(R.string.settings_range, edit.limit.min, edit.limit.max)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { if (value != null) onSave(value) }, enabled = value != null) {
                Text(stringResource(R.string.ok), color = if (value != null) colors.primary else colors.onSurfaceVariant)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel), color = colors.onSurfaceVariant) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NightlyTimeDialog(hour: Int, minute: Int, onCancel: () -> Unit, onSave: (hour: Int, minute: Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = hour, initialMinute = minute)
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.settings_nightly_time)) },
        text = {
            TimePicker(
                state = state,
                // The selected hour, minute and AM/PM in the accent color, like the dial's selector.
                colors = TimePickerDefaults.colors(
                    timeSelectorSelectedContainerColor = colors.primary,
                    timeSelectorSelectedContentColor = colors.onPrimary,
                    periodSelectorSelectedContainerColor = colors.primary,
                    periodSelectorSelectedContentColor = colors.onPrimary,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(state.hour, state.minute) }) {
                Text(stringResource(R.string.ok), color = colors.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel), color = colors.onSurfaceVariant) }
        },
    )
}

@Composable
private fun AndroidAutoPriorityDialog(
    selected: AndroidAutoPriority,
    onCancel: () -> Unit,
    onSelect: (AndroidAutoPriority) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.settings_android_auto_priority)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.settings_android_auto_priority_hint),
                    color = colors.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                for (priority in AndroidAutoPriority.entries) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = priority == selected, role = Role.RadioButton) { onSelect(priority) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = priority == selected, onClick = null)
                        RowTitle(
                            priorityName(priority),
                            subtitle = stringResource(
                                when (priority) {
                                    AndroidAutoPriority.SPEED -> R.string.settings_priority_speed_order
                                    AndroidAutoPriority.SKIP -> R.string.settings_priority_skip_order
                                },
                            ),
                            Modifier.padding(start = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel), color = colors.onSurfaceVariant) }
        },
    )
}
