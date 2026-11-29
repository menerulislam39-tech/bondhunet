package com.bondhunet.app.ui.screens

import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bondhunet.app.BondhuNetApp
import com.bondhunet.app.R
import com.bondhunet.app.ui.components.InfoCard
import com.bondhunet.app.ui.components.SectionTitle
import com.bondhunet.app.ui.components.SettingRow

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
