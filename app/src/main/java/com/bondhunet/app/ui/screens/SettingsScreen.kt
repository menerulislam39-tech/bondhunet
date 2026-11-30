package com.bondhunet.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bondhunet.app.BondhuNetApp
import com.bondhunet.app.R
import com.bondhunet.app.data.MapPack
import com.bondhunet.app.data.MapPackManager
import com.bondhunet.app.ui.components.InfoCard
import com.bondhunet.app.ui.components.SectionTitle
import com.bondhunet.app.ui.components.SettingRow
import java.util.Locale

/**
 * Settings: language (bn/en, applied at runtime + activity recreate),
 * theme, sound/vibration (with the rule that at least one stays ON),
 * voice announcements, distance threshold, notifications, backup export.
 */
@Composable
fun SettingsScreen(app: BondhuNetApp, onLanguageChanged: (String) -> Unit) {
    var soundOn by remember { mutableStateOf(app.prefs.soundEnabled) }
    var vibrationOn by remember { mutableStateOf(app.prefs.vibrationEnabled) }
    var banglaVoice by remember { mutableStateOf(app.prefs.banglaVoiceEnabled) }
    var englishVoice by remember { mutableStateOf(app.prefs.englishVoiceEnabled) }
    var theme by remember { mutableStateOf(app.prefs.themeMode) }
    var language by remember { mutableStateOf(app.prefs.language) }
    var displayName by remember { mutableStateOf(app.displayName) }
    var threshold by remember { mutableStateOf(app.prefs.distanceThresholdMeters.toString()) }
    var notice by remember { mutableStateOf<String?>(null) }
    var meshSharing by remember { mutableStateOf(app.prefs.meshMapSharingEnabled) }
    var selectedArea by remember {
        mutableStateOf(
            app.mapPackManager.currentPack()?.areaId ?: MapPack.DEFAULT_AREA_ID
        )
    }
    val packState by app.mapPackManager.downloadState.collectAsState()
    val meshProgress by app.mapPackManager.meshProgress.collectAsState()
    val availableFromPeer by app.mapPackManager.availableFromPeer.collectAsState()
    // v1.3b: "20 km around me" needs a fix — seed the cached one so the
    // button is usable without opening the Live Map first.
    val myFix by app.locationTracker.fix.collectAsState()
    LaunchedEffect(Unit) {
        if (app.locationTracker.hasPermission()) {
            app.locationTracker.seedLastKnown()
        }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            SectionTitle(stringResource(R.string.language_title))
            Row2Buttons(
                first = stringResource(R.string.bangla),
                firstSelected = language == "bn",
                onFirst = {
                    language = "bn"
                    onLanguageChanged("bn")
                },
                second = stringResource(R.string.english),
                secondSelected = language == "en",
                onSecond = {
                    language = "en"
                    onLanguageChanged("en")
                }
            )
        }
        // Offline map pack (v1.2): the APK stays small — the map is
        // downloaded later, on demand, when online. The area picker is
        // the recommended path (small file, just your area); whole
        // Bangladesh is listed last as the big-file option. Mesh sharing
        // is one toggle; nothing big ever downloads without the user
        // tapping a button, and mesh transfer is Wi-Fi only, silent,
        // throttled, with progress shown ONLY here.
        item {
            SectionTitle(stringResource(R.string.settings_map_title))
            Text(
                stringResource(R.string.settings_map_default_note),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            SettingRow(
                title = stringResource(R.string.settings_map_mesh_toggle),
                checked = meshSharing,
                onCheckedChange = {
                    meshSharing = it
                    app.prefs.meshMapSharingEnabled = it
                }
            )
            Text(
                stringResource(R.string.settings_map_mesh_toggle_desc),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            when (val state = packState) {
                is MapPackManager.DownloadState.Ready -> {
                    Text(
                        stringResource(
                            R.string.settings_map_version,
                            state.info.version,
                            formatBytes(state.info.sizeBytes)
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    OutlinedButton(
                        onClick = { app.mapPackManager.deletePack() },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    ) { Text(stringResource(R.string.settings_map_delete)) }
                }
                is MapPackManager.DownloadState.Downloading -> {
                    val percent = if (state.tilesTotal > 0) {
                        (state.tilesDone * 100 / state.tilesTotal)
                    } else 0
                    Text(
                        stringResource(
                            R.string.map_downloading_progress,
                            percent, state.tilesDone, state.tilesTotal
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    OutlinedButton(
                        onClick = { app.mapPackManager.cancelDownload() },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    ) { Text(stringResource(R.string.settings_map_cancel)) }
                }
                is MapPackManager.DownloadState.Failed -> {
                    Text(
                        stringResource(R.string.settings_map_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                else -> {}
            }
            // One quiet card when a nearby phone has a map — no popup,
            // no nagging; it sits here until dismissed or tapped once.
            availableFromPeer?.let { available ->
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            stringResource(
                                R.string.settings_map_peer_available,
                                areaDisplayName(available.areaId)
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { app.mapPackSync.startMeshFetch(available) },
                                modifier = Modifier.weight(1f)
                            ) { Text(stringResource(R.string.settings_map_get_from_peer)) }
                            OutlinedButton(
                                onClick = { app.mapPackManager.dismissAvailable() },
                                modifier = Modifier.weight(1f)
                            ) { Text(stringResource(R.string.settings_map_dismiss)) }
                        }
                    }
                }
            }
            // Mesh-transfer progress — shown only here, never as a
            // notification and never as a popup.
            meshProgress?.let { progress ->
                Text(
                    stringResource(
                        R.string.settings_map_mesh_progress,
                        progress.chunksReceived, progress.chunkCount
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            Text(
                stringResource(R.string.settings_map_recommended),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            Column(Modifier.padding(horizontal = 16.dp)) {
                for (row in MapPack.AREAS.chunked(2)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (area in row) {
                            val label = areaDisplayName(area.id) + " • " +
                                formatBytes(MapPack.estimatedBytes(area))
                            if (selectedArea == area.id) {
                                Button(
                                    onClick = { selectedArea = area.id },
                                    modifier = Modifier.weight(1f)
                                ) { Text(label) }
                            } else {
                                OutlinedButton(
                                    onClick = { selectedArea = area.id },
                                    modifier = Modifier.weight(1f)
                                ) { Text(label) }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            Text(
                stringResource(R.string.settings_map_big_file_note),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            Button(
                onClick = { app.mapPackManager.startDownload(selectedArea) },
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) { Text(stringResource(R.string.settings_map_download)) }
            // v1.3b: "20 km around me" — a pack built from the current
            // GPS fix. Enabled only when a fix exists; otherwise the
            // hint below says to turn location on first.
            Button(
                onClick = {
                    val f = myFix ?: return@Button
                    app.mapPackManager.startDownloadArea(
                        MapPack.aroundMeArea(f.latitude, f.longitude)
                    )
                },
                enabled = myFix != null,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            ) { Text(stringResource(R.string.around_me_20km)) }
            if (myFix == null) {
                Text(
                    stringResource(R.string.around_me_needs_location),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }
        item {
            SectionTitle(stringResource(R.string.theme))
            Row2Buttons(
                first = stringResource(R.string.dark_mode),
                firstSelected = theme == "dark",
                onFirst = { theme = "dark"; app.prefs.themeMode = "dark" },
                second = stringResource(R.string.light_mode),
                secondSelected = theme == "light",
                onSecond = { theme = "light"; app.prefs.themeMode = "light" }
            )
            Button(
                onClick = { theme = "system"; app.prefs.themeMode = "system" },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            ) { Text(stringResource(R.string.system_theme)) }
        }
        item {
            SectionTitle(stringResource(R.string.alert_sounds))
            SettingRow(
                title = stringResource(R.string.sound),
                checked = soundOn,
                onCheckedChange = { wanted ->
                    if (app.prefs.setSoundEnabled(wanted)) {
                        soundOn = wanted
                    } else {
                        notice = app.getString(R.string.sound_vibration_rule)
                    }
                }
            )
            SettingRow(
                title = stringResource(R.string.vibration),
                checked = vibrationOn,
                onCheckedChange = { wanted ->
                    if (app.prefs.setVibrationEnabled(wanted)) {
                        vibrationOn = wanted
                    } else {
                        notice = app.getString(R.string.sound_vibration_rule)
                    }
                }
            )
            SettingRow(
                title = stringResource(R.string.bangla_voice),
                checked = banglaVoice,
                onCheckedChange = { banglaVoice = it; app.prefs.banglaVoiceEnabled = it }
            )
            SettingRow(
                title = stringResource(R.string.english_voice),
                checked = englishVoice,
                onCheckedChange = { englishVoice = it; app.prefs.englishVoiceEnabled = it }
            )
            notice?.let { InfoCard(it) }
        }
        item {
            SectionTitle(stringResource(R.string.distance_alert_threshold))
            OutlinedTextField(
                value = threshold,
                onValueChange = { threshold = it },
                label = { Text(stringResource(R.string.distance_alert_threshold)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
            Button(
                onClick = {
                    threshold.toIntOrNull()?.let { app.prefs.distanceThresholdMeters = it }
                },
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) { Text(stringResource(R.string.save)) }
        }
        item {
            SectionTitle(stringResource(R.string.notifications))
            SettingRow(
                title = stringResource(R.string.notifications),
                checked = app.prefs.notificationsEnabled,
                onCheckedChange = { app.prefs.notificationsEnabled = it }
            )
            SettingRow(
                title = stringResource(R.string.auto_reconnect),
                checked = app.prefs.autoReconnectEnabled,
                onCheckedChange = { app.prefs.autoReconnectEnabled = it }
            )
        }
        item {
            SectionTitle(stringResource(R.string.backup))
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text(stringResource(R.string.chat_name_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
            Button(
                onClick = { app.prefs.displayName = displayName },
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) { Text(stringResource(R.string.save)) }
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.about), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.app_tagline), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.version), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun Row2Buttons(
    first: String,
    firstSelected: Boolean,
    onFirst: () -> Unit,
    second: String,
    secondSelected: Boolean,
    onSecond: () -> Unit
) {
    // Both buttons are ALWAYS enabled — the selected one is a filled
    // Button, the other an OutlinedButton. (Disabling the selected one
    // made the Bangla button untappable when "bn" was the default.)
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
    ) {
        if (firstSelected) {
            Button(onClick = onFirst, modifier = Modifier.weight(1f)) { Text(first) }
        } else {
            OutlinedButton(onClick = onFirst, modifier = Modifier.weight(1f)) { Text(first) }
        }
        if (secondSelected) {
            Button(onClick = onSecond, modifier = Modifier.weight(1f)) { Text(second) }
        } else {
            OutlinedButton(onClick = onSecond, modifier = Modifier.weight(1f)) { Text(second) }
        }
    }
}

/** Area name in the current UI language, falling back to the area id. */
private fun areaDisplayName(areaId: String): String {
    // v1.3b: "around-me" is built on demand, not in AREAS.
    if (areaId == "around-me") {
        return if (Locale.getDefault().language == "bn") "আমার আশেপাশে ২০ কিমি" else "20 km around me"
    }
    val area = MapPack.areaById(areaId) ?: return areaId
    return if (Locale.getDefault().language == "bn") area.nameBn else area.nameEn
}

/** Human-readable byte size, e.g. "850 KB", "42 MB", "1.2 GB". */
private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 ->
        "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 ->
        "%.0f MB".format(bytes / (1024.0 * 1024))
    bytes >= 1024L -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
