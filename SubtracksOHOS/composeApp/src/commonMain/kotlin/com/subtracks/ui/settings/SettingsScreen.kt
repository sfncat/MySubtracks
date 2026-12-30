package com.subtracks.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subtracks.data.prefs.AppPreferences
import com.subtracks.data.prefs.MAX_REPLAY_GAIN_PREAMP_DB
import com.subtracks.data.prefs.MIN_REPLAY_GAIN_PREAMP_DB
import com.subtracks.data.prefs.ReplayGainMode
import com.subtracks.data.prefs.SongTapBehavior
import com.subtracks.data.prefs.SortNameMode
import com.subtracks.data.prefs.StreamQuality
import com.subtracks.data.prefs.SyncMode
import com.subtracks.di.AppContainer
import com.subtracks.resources.Res
import com.subtracks.resources.action_done
import com.subtracks.resources.actions_cancel
import com.subtracks.resources.app_name
import com.subtracks.resources.download_network_wifi_and_mobile
import com.subtracks.resources.download_network_wifi_only
import com.subtracks.resources.download_over_mobile
import com.subtracks.resources.download_quality
import com.subtracks.resources.download_status_summary
import com.subtracks.resources.downloads_title
import com.subtracks.resources.edit_source_description
import com.subtracks.resources.manage_downloads
import com.subtracks.resources.maximum_bitrate
import com.subtracks.resources.navigation_back
import com.subtracks.resources.navigation_tabs_settings
import com.subtracks.resources.settings_about_actions_licenses
import com.subtracks.resources.settings_about_name
import com.subtracks.resources.settings_about_verbose_logging
import com.subtracks.resources.settings_about_verbose_logging_description
import com.subtracks.resources.settings_about_version
import com.subtracks.resources.settings_library_name
import com.subtracks.resources.settings_music_name
import com.subtracks.resources.settings_music_options_keep_screen_on_description
import com.subtracks.resources.settings_music_options_keep_screen_on_title
import com.subtracks.resources.settings_music_options_scrobble_description_on
import com.subtracks.resources.settings_music_options_scrobble_title
import com.subtracks.resources.settings_music_options_song_tap_in_order
import com.subtracks.resources.settings_music_options_song_tap_keep_shuffle
import com.subtracks.resources.settings_music_options_song_tap_prompt
import com.subtracks.resources.settings_music_options_song_tap_shuffle
import com.subtracks.resources.settings_music_options_song_tap_title
import com.subtracks.resources.settings_network_name
import com.subtracks.resources.settings_network_options_max_bitrate_mobile_title
import com.subtracks.resources.settings_network_options_max_bitrate_wifi_title
import com.subtracks.resources.settings_network_options_offline_mode
import com.subtracks.resources.settings_network_options_offline_mode_off
import com.subtracks.resources.settings_network_options_offline_mode_on
import com.subtracks.resources.settings_network_options_stream_format
import com.subtracks.resources.settings_network_options_stream_format_server_default
import com.subtracks.resources.settings_network_values_kbps
import com.subtracks.resources.settings_network_values_unlimited_kbps
import com.subtracks.resources.settings_replay_gain_mode_album
import com.subtracks.resources.settings_replay_gain_mode_auto
import com.subtracks.resources.settings_replay_gain_mode_off
import com.subtracks.resources.settings_replay_gain_mode_track
import com.subtracks.resources.settings_replay_gain_preamp_decrease
import com.subtracks.resources.settings_replay_gain_preamp_increase
import com.subtracks.resources.settings_replay_gain_preamp_prompt
import com.subtracks.resources.settings_replay_gain_preamp_reset
import com.subtracks.resources.settings_replay_gain_preamp_title
import com.subtracks.resources.settings_replay_gain_preamp_value
import com.subtracks.resources.settings_replay_gain_prompt
import com.subtracks.resources.settings_replay_gain_title
import com.subtracks.resources.settings_servers_actions_add
import com.subtracks.resources.settings_servers_name
import com.subtracks.resources.settings_sort_names_prompt
import com.subtracks.resources.settings_sort_names_title
import com.subtracks.resources.settings_sync_auto_title
import com.subtracks.resources.settings_troubleshooting_name
import com.subtracks.resources.sort_name_mode_name
import com.subtracks.resources.sort_name_mode_non_latin
import com.subtracks.resources.sort_name_mode_sort_name
import com.subtracks.resources.stream_quality_server_default
import com.subtracks.resources.sync
import com.subtracks.resources.sync_concurrency
import com.subtracks.resources.sync_concurrency_parallel
import com.subtracks.resources.sync_concurrency_sequential
import com.subtracks.resources.sync_interval
import com.subtracks.resources.sync_interval_hours
import com.subtracks.resources.sync_interval_minutes
import com.subtracks.resources.sync_interval_prompt
import com.subtracks.resources.sync_mode_always
import com.subtracks.resources.sync_mode_off
import com.subtracks.resources.sync_mode_prompt
import com.subtracks.resources.sync_mode_wifi
import com.subtracks.ui.components.AppIcons
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

private val bitrateOptions = listOf(0, 24, 32, 64, 96, 128, 192, 256, 320)
private val streamFormats = listOf(null, "mp3", "opus", "ogg", "webm", "aac", "flac")
private val syncConcurrencyOptions = listOf(1, 2, 4, 8, 16)
private val syncIntervalOptions = listOf(15, 60, 360, 720, 1440)
private const val REPLAY_GAIN_PREAMP_STEP_DB = 0.5f
private val REPLAY_GAIN_PREAMP_STEPS =
    ((MAX_REPLAY_GAIN_PREAMP_DB - MIN_REPLAY_GAIN_PREAMP_DB) / REPLAY_GAIN_PREAMP_STEP_DB).toInt() - 1

private enum class SettingsDialog {
    WifiQuality,
    MobileQuality,
    DownloadQuality,
    SyncConcurrency,
    SyncInterval,
    SyncMode,
    ReplayGain,
    ReplayGainPreamp,
    SortNames,
    SongTap,
}

@Composable
fun SettingsScreen(
    container: AppContainer,
    onAddServer: () -> Unit,
    onEditServer: (Long) -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenDownloads: () -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sources by container.sourceRepository.sources.collectAsState()
    val prefs by container.sourceRepository.preferences.collectAsState()
    val syncStatus by container.syncManager.status.collectAsState()
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }

    fun update(transform: (AppPreferences) -> AppPreferences) {
        scope.launch { container.sourceRepository.updatePreferences(transform) }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = AppIcons.ArrowBack,
                    contentDescription = stringResource(Res.string.navigation_back),
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = stringResource(Res.string.navigation_tabs_settings),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { scope.launch { container.syncManager.sync() } }) {
                Text(stringResource(Res.string.sync))
            }
        }

        LazyColumn(Modifier.fillMaxSize().weight(1f)) {
            item { SectionHeader(stringResource(Res.string.settings_servers_name)) }
            items(sources, key = { it.id }) { source ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { scope.launch { container.sourceRepository.setActive(source.id) } }
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = source.id == prefs.activeSourceId,
                        onClick = { scope.launch { container.sourceRepository.setActive(source.id) } },
                    )
                    Spacer(Modifier.width(4.dp))
                    Column(Modifier.weight(1f)) {
                        Text(source.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = source.address,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    TextButton(onClick = { onEditServer(source.id) }) {
                        Text(stringResource(Res.string.edit_source_description, source.name))
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Button(onClick = onAddServer) {
                        Text(stringResource(Res.string.settings_servers_actions_add))
                    }
                }
            }

            item { SectionHeader(stringResource(Res.string.settings_network_name)) }
            item {
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_network_options_offline_mode),
                    subtitle = stringResource(
                        if (prefs.offlineMode) {
                            Res.string.settings_network_options_offline_mode_on
                        } else {
                            Res.string.settings_network_options_offline_mode_off
                        },
                    ),
                    checked = prefs.offlineMode,
                    onCheckedChange = { enabled -> update { it.copy(offlineMode = enabled) } },
                )
            }
            item {
                SettingsRow(
                    title = stringResource(Res.string.settings_network_options_max_bitrate_wifi_title),
                    subtitle = qualityLabel(prefs.wifiQuality),
                    onClick = { dialog = SettingsDialog.WifiQuality },
                )
            }
            item {
                SettingsRow(
                    title = stringResource(Res.string.settings_network_options_max_bitrate_mobile_title),
                    subtitle = qualityLabel(prefs.mobileQuality),
                    onClick = { dialog = SettingsDialog.MobileQuality },
                )
            }
            item {
                SettingsRow(
                    title = stringResource(Res.string.settings_sync_auto_title),
                    subtitle = syncModeLabel(prefs.syncMode),
                    onClick = { dialog = SettingsDialog.SyncMode },
                )
            }
            item {
                SettingsRow(
                    title = stringResource(Res.string.sync_interval),
                    subtitle = syncIntervalLabel(prefs.syncIntervalMinutes),
                    onClick = { dialog = SettingsDialog.SyncInterval },
                )
            }
            item {
                SettingsRow(
                    title = stringResource(Res.string.sync_concurrency),
                    subtitle = concurrencyLabel(prefs.syncConcurrency),
                    onClick = { dialog = SettingsDialog.SyncConcurrency },
                )
            }

            item { SectionHeader(stringResource(Res.string.settings_library_name)) }
            item {
                SettingsRow(
                    title = stringResource(Res.string.settings_sort_names_title),
                    subtitle = sortNameModeLabel(prefs.sortNameMode),
                    onClick = { dialog = SettingsDialog.SortNames },
                )
            }

            item { SectionHeader(stringResource(Res.string.settings_music_name)) }
            item {
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_music_options_scrobble_title),
                    subtitle = stringResource(Res.string.settings_music_options_scrobble_description_on),
                    checked = prefs.scrobbling,
                    onCheckedChange = { enabled -> update { it.copy(scrobbling = enabled) } },
                )
            }
            item {
                SettingsRow(
                    title = stringResource(Res.string.settings_replay_gain_title),
                    subtitle = replayGainModeLabel(prefs.replayGainMode),
                    onClick = { dialog = SettingsDialog.ReplayGain },
                )
            }
            item {
                SettingsRow(
                    title = stringResource(Res.string.settings_replay_gain_preamp_title),
                    subtitle = replayGainPreampLabel(prefs.replayGainPreampDb),
                    onClick = { dialog = SettingsDialog.ReplayGainPreamp },
                )
            }
            item {
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_music_options_keep_screen_on_title),
                    subtitle = stringResource(Res.string.settings_music_options_keep_screen_on_description),
                    checked = prefs.keepScreenOn,
                    onCheckedChange = { enabled -> update { it.copy(keepScreenOn = enabled) } },
                )
            }
            item {
                SettingsRow(
                    title = stringResource(Res.string.settings_music_options_song_tap_title),
                    subtitle = songTapBehaviorLabel(prefs.songTapBehavior),
                    onClick = { dialog = SettingsDialog.SongTap },
                )
            }

            item { SectionHeader(stringResource(Res.string.downloads_title)) }
            item {
                SettingsRow(
                    title = stringResource(Res.string.download_quality),
                    subtitle = qualityLabel(prefs.downloadQuality),
                    onClick = { dialog = SettingsDialog.DownloadQuality },
                )
            }
            item {
                SettingsSwitchRow(
                    title = stringResource(Res.string.download_over_mobile),
                    subtitle = stringResource(
                        if (prefs.downloadOverMetered) {
                            Res.string.download_network_wifi_and_mobile
                        } else {
                            Res.string.download_network_wifi_only
                        },
                    ),
                    checked = prefs.downloadOverMetered,
                    onCheckedChange = { allowed -> update { it.copy(downloadOverMetered = allowed) } },
                )
            }
            item {
                SettingsRow(
                    title = stringResource(Res.string.manage_downloads),
                    onClick = onOpenDownloads,
                )
            }

            item { SectionHeader(stringResource(Res.string.settings_troubleshooting_name)) }
            item {
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_about_verbose_logging),
                    subtitle = stringResource(Res.string.settings_about_verbose_logging_description),
                    checked = prefs.verboseLogging,
                    onCheckedChange = { enabled -> update { it.copy(verboseLogging = enabled) } },
                )
            }

            item { SectionHeader(stringResource(Res.string.settings_about_name)) }
            item {
                SettingsRow(
                    title = stringResource(Res.string.app_name),
                    subtitle = stringResource(Res.string.settings_about_version, "0.1.0"),
                )
            }
            item {
                SettingsRow(
                    title = stringResource(Res.string.settings_about_actions_licenses),
                    onClick = onOpenLicenses,
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    when (dialog) {
        SettingsDialog.WifiQuality -> QualityDialog(
            title = stringResource(Res.string.settings_network_options_max_bitrate_wifi_title),
            quality = prefs.wifiQuality,
            onSelect = { quality -> update { it.copy(wifiQuality = quality) } },
            onDismiss = { dialog = null },
        )
        SettingsDialog.MobileQuality -> QualityDialog(
            title = stringResource(Res.string.settings_network_options_max_bitrate_mobile_title),
            quality = prefs.mobileQuality,
            onSelect = { quality -> update { it.copy(mobileQuality = quality) } },
            onDismiss = { dialog = null },
        )
        SettingsDialog.DownloadQuality -> QualityDialog(
            title = stringResource(Res.string.download_quality),
            quality = prefs.downloadQuality,
            onSelect = { quality -> update { it.copy(downloadQuality = quality) } },
            onDismiss = { dialog = null },
        )
        SettingsDialog.SyncConcurrency -> {
            var draft by remember(prefs.syncConcurrency) { mutableStateOf(prefs.syncConcurrency) }
            ChoiceDialog(
                title = stringResource(Res.string.sync_concurrency),
                header = stringResource(Res.string.sync_concurrency_parallel),
                options = syncConcurrencyOptions.map { it to concurrencyLabel(it) },
                selected = draft,
                onSelect = { draft = it },
                onDismiss = { dialog = null },
                onConfirm = {
                    update { it.copy(syncConcurrency = draft) }
                    dialog = null
                },
            )
        }
        SettingsDialog.SyncInterval -> {
            var draft by remember(prefs.syncIntervalMinutes) { mutableStateOf(prefs.syncIntervalMinutes) }
            ChoiceDialog(
                title = stringResource(Res.string.sync_interval),
                header = stringResource(Res.string.sync_interval_prompt),
                options = syncIntervalOptions.map { it to syncIntervalLabel(it) },
                selected = draft,
                onSelect = { draft = it },
                onDismiss = { dialog = null },
                onConfirm = {
                    update { it.copy(syncIntervalMinutes = draft) }
                    dialog = null
                },
            )
        }
        SettingsDialog.SyncMode -> {
            var draft by remember(prefs.syncMode) { mutableStateOf(prefs.syncMode) }
            ChoiceDialog(
                title = stringResource(Res.string.settings_sync_auto_title),
                header = stringResource(Res.string.sync_mode_prompt),
                options = SyncMode.entries.map { it to syncModeLabel(it) },
                selected = draft,
                onSelect = { draft = it },
                onDismiss = { dialog = null },
                onConfirm = {
                    update { it.copy(syncMode = draft) }
                    dialog = null
                },
            )
        }
        SettingsDialog.ReplayGain -> {
            var draft by remember(prefs.replayGainMode) { mutableStateOf(prefs.replayGainMode) }
            ChoiceDialog(
                title = stringResource(Res.string.settings_replay_gain_title),
                header = stringResource(Res.string.settings_replay_gain_prompt),
                options = ReplayGainMode.entries.map { it to replayGainModeLabel(it) },
                selected = draft,
                onSelect = { draft = it },
                onDismiss = { dialog = null },
                onConfirm = {
                    update { it.copy(replayGainMode = draft) }
                    dialog = null
                },
            )
        }
        SettingsDialog.ReplayGainPreamp -> ReplayGainPreampDialog(
            selected = prefs.replayGainPreampDb,
            onSelect = { db -> update { it.copy(replayGainPreampDb = db) } },
            onDismiss = { dialog = null },
        )
        SettingsDialog.SortNames -> {
            var draft by remember(prefs.sortNameMode) { mutableStateOf(prefs.sortNameMode) }
            ChoiceDialog(
                title = stringResource(Res.string.settings_sort_names_title),
                header = stringResource(Res.string.settings_sort_names_prompt),
                options = listOf(SortNameMode.Name, SortNameMode.SortName, SortNameMode.NonLatin).map {
                    it to sortNameModeLabel(it)
                },
                selected = draft,
                onSelect = { draft = it },
                onDismiss = { dialog = null },
                onConfirm = {
                    update { it.copy(sortNameMode = draft) }
                    dialog = null
                },
            )
        }
        SettingsDialog.SongTap -> {
            var draft by remember(prefs.songTapBehavior) { mutableStateOf(prefs.songTapBehavior) }
            ChoiceDialog(
                title = stringResource(Res.string.settings_music_options_song_tap_title),
                header = stringResource(Res.string.settings_music_options_song_tap_prompt),
                options = SongTapBehavior.entries.map { it to songTapBehaviorLabel(it) },
                selected = draft,
                onSelect = { draft = it },
                onDismiss = { dialog = null },
                onConfirm = {
                    update { it.copy(songTapBehavior = draft) }
                    dialog = null
                },
            )
        }
        null -> Unit
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun qualityLabel(quality: StreamQuality): String {
    val format = quality.format ?: stringResource(Res.string.stream_quality_server_default)
    return stringResource(Res.string.download_status_summary, format, bitrateLabel(quality.maxBitrate))
}

@Composable
private fun bitrateLabel(kbps: Int): String =
    if (kbps == 0) {
        stringResource(Res.string.settings_network_values_unlimited_kbps)
    } else {
        stringResource(Res.string.settings_network_values_kbps, kbps.toString())
    }

@Composable
private fun concurrencyLabel(value: Int): String =
    if (value <= 1) stringResource(Res.string.sync_concurrency_sequential) else value.toString()

@Composable
private fun syncIntervalLabel(minutes: Int): String =
    if (minutes >= 60 && minutes % 60 == 0) {
        pluralStringResource(Res.plurals.sync_interval_hours, minutes / 60, minutes / 60)
    } else {
        pluralStringResource(Res.plurals.sync_interval_minutes, minutes, minutes)
    }

@Composable
private fun syncModeLabel(mode: SyncMode): String =
    when (mode) {
        SyncMode.Off -> stringResource(Res.string.sync_mode_off)
        SyncMode.WifiOnly -> stringResource(Res.string.sync_mode_wifi)
        SyncMode.Always -> stringResource(Res.string.sync_mode_always)
    }

@Composable
private fun sortNameModeLabel(mode: SortNameMode): String =
    when (mode) {
        SortNameMode.SortName -> stringResource(Res.string.sort_name_mode_sort_name)
        SortNameMode.Name -> stringResource(Res.string.sort_name_mode_name)
        SortNameMode.NonLatin -> stringResource(Res.string.sort_name_mode_non_latin)
    }

@Composable
private fun songTapBehaviorLabel(behavior: SongTapBehavior): String =
    when (behavior) {
        SongTapBehavior.InOrder -> stringResource(Res.string.settings_music_options_song_tap_in_order)
        SongTapBehavior.KeepShuffle -> stringResource(Res.string.settings_music_options_song_tap_keep_shuffle)
        SongTapBehavior.Shuffle -> stringResource(Res.string.settings_music_options_song_tap_shuffle)
    }

@Composable
private fun replayGainModeLabel(mode: ReplayGainMode): String =
    when (mode) {
        ReplayGainMode.Off -> stringResource(Res.string.settings_replay_gain_mode_off)
        ReplayGainMode.Track -> stringResource(Res.string.settings_replay_gain_mode_track)
        ReplayGainMode.Album -> stringResource(Res.string.settings_replay_gain_mode_album)
        ReplayGainMode.Auto -> stringResource(Res.string.settings_replay_gain_mode_auto)
    }

@Composable
private fun replayGainPreampLabel(decibels: Float): String {
    val sign = if (decibels > 0f) "+" else ""
    return stringResource(Res.string.settings_replay_gain_preamp_value, "$sign${formatOneDecimal(decibels)}")
}

private fun formatOneDecimal(value: Float): String {
    val tenths = (value * 10f).roundToInt()
    val negative = tenths < 0
    val magnitude = abs(tenths)
    val whole = magnitude / 10
    val fraction = magnitude % 10
    return "${if (negative) "-" else ""}$whole.$fraction"
}

private fun snapPreamp(value: Float): Float =
    ((value / REPLAY_GAIN_PREAMP_STEP_DB).roundToInt() * REPLAY_GAIN_PREAMP_STEP_DB)
        .coerceIn(MIN_REPLAY_GAIN_PREAMP_DB, MAX_REPLAY_GAIN_PREAMP_DB)

@Composable
private fun <T> ChoiceDialog(
    title: String,
    header: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    header,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                options.forEach { (value, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { onSelect(value) },
                    ) {
                        RadioButton(selected = value == selected, onClick = { onSelect(value) })
                        Spacer(Modifier.width(8.dp))
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(Res.string.action_done)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.actions_cancel)) }
        },
    )
}

@Composable
private fun QualityDialog(
    title: String,
    quality: StreamQuality,
    onSelect: (StreamQuality) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(quality) { mutableStateOf(quality) }
    val bitrateLabels = bitrateOptions.map { it to bitrateLabel(it) }
    val formatLabels = streamFormats.map {
        it to (it ?: stringResource(Res.string.settings_network_options_stream_format_server_default))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(Res.string.maximum_bitrate),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                bitrateLabels.forEach { (value, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { draft = draft.copy(maxBitrate = value) },
                    ) {
                        RadioButton(
                            selected = draft.maxBitrate == value,
                            onClick = { draft = draft.copy(maxBitrate = value) },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(label)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(Res.string.settings_network_options_stream_format),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                formatLabels.forEach { (value, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { draft = draft.copy(format = value) },
                    ) {
                        RadioButton(
                            selected = draft.format == value,
                            onClick = { draft = draft.copy(format = value) },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSelect(draft)
                    onDismiss()
                },
            ) { Text(stringResource(Res.string.action_done)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.actions_cancel)) }
        },
    )
}

@Composable
private fun ReplayGainPreampDialog(
    selected: Float,
    onSelect: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(selected) { mutableFloatStateOf(snapPreamp(selected)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.settings_replay_gain_preamp_title)) },
        text = {
            Column {
                Text(
                    stringResource(Res.string.settings_replay_gain_preamp_prompt),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { draft = snapPreamp(draft - REPLAY_GAIN_PREAMP_STEP_DB) },
                        enabled = draft > MIN_REPLAY_GAIN_PREAMP_DB,
                    ) { Text("-") }
                    Slider(
                        value = draft,
                        onValueChange = { draft = snapPreamp(it) },
                        valueRange = MIN_REPLAY_GAIN_PREAMP_DB..MAX_REPLAY_GAIN_PREAMP_DB,
                        steps = REPLAY_GAIN_PREAMP_STEPS,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { draft = snapPreamp(draft + REPLAY_GAIN_PREAMP_STEP_DB) },
                        enabled = draft < MAX_REPLAY_GAIN_PREAMP_DB,
                    ) { Text("+") }
                }
                Text(
                    text = replayGainPreampLabel(draft),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { draft = 0f },
                    enabled = draft != 0f,
                ) { Text(stringResource(Res.string.settings_replay_gain_preamp_reset)) }
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.actions_cancel)) }
                TextButton(
                    onClick = {
                        onSelect(draft)
                        onDismiss()
                    },
                ) { Text(stringResource(Res.string.action_done)) }
            }
        },
    )
}
