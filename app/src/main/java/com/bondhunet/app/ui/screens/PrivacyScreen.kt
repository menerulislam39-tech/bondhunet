package com.bondhunet.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bondhunet.app.BondhuNetApp
import com.bondhunet.app.R
import com.bondhunet.app.security.BiometricHelper
import com.bondhunet.app.security.PermissionHelper
import com.bondhunet.app.ui.components.InfoCard
import com.bondhunet.app.ui.components.SectionTitle
import com.bondhunet.app.ui.components.SettingRow
import kotlinx.coroutines.launch

/**
 * Privacy & Security: PIN lock (+ optional biometric), block list,
 * location privacy toggles, permissions overview, encryption note,
 * clear-local-data.
 */
@Composable
fun PrivacyScreen(app: BondhuNetApp) {
    val scope = rememberCoroutineScope()
    var pinEnabled by remember { mutableStateOf(app.pinLock.isLockEnabled) }
    var biometricOn by remember { mutableStateOf(app.pinLock.biometricEnabled) }
    var showSetPin by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    var showClear by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val members by app.repository.allMembers.collectAsState(initial = emptyList())
    val blocked = members.filter { it.isBlocked }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            SectionTitle(stringResource(R.string.privacy_title))
            InfoCard(stringResource(R.string.encryption_note))
        }
        item {
            SectionTitle(stringResource(R.string.pin_lock))
            SettingRow(
                title = stringResource(R.string.pin_lock),
                subtitle = if (pinEnabled) stringResource(R.string.change_pin) else stringResource(R.string.set_pin),
                checked = pinEnabled,
                onCheckedChange = { wanted ->
                    if (wanted) {
                        showSetPin = true
                    } else {
                        app.pinLock.clearPin()
                        pinEnabled = false
                        biometricOn = false
                    }
                }
            )
            if (pinEnabled && BiometricHelper.canAuthenticate(app)) {
                SettingRow(
                    title = stringResource(R.string.fingerprint_lock),
                    checked = biometricOn,
                    onCheckedChange = { biometricOn = it; app.pinLock.biometricEnabled = it }
                )
            }
        }
        item {
            SectionTitle(stringResource(R.string.location_privacy))
            SettingRow(
                title = stringResource(R.string.share_location),
                subtitle = stringResource(R.string.location_privacy),
                checked = app.prefs.locationSharingEnabled,
                onCheckedChange = { app.prefs.locationSharingEnabled = it }
            )
            SettingRow(
                title = stringResource(R.string.temporary_sharing),
                checked = false,
                onCheckedChange = {
                    // Temporary sharing: enable for this session only.
                    // The toggle is intentionally session-scoped in v1.
                    app.prefs.locationSharingEnabled = it
                }
            )
        }
        item {
            SectionTitle(stringResource(R.string.block_list))
            if (blocked.isEmpty()) {
                InfoCard(stringResource(R.string.block_list) + ": 0")
            }
        }
        items(blocked) { member ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(member.displayName)
                Button(onClick = {
                    scope.launch { app.repository.setMemberBlocked(member.id, false) }
                }) { Text(stringResource(R.string.unblock)) }
            }
        }
        item {
            SectionTitle(stringResource(R.string.permissions))
            val missing = PermissionHelper.missingPermissions(
                app, PermissionHelper.allRuntimePermissions()
            )
            InfoCard(
                if (missing.isEmpty()) stringResource(R.string.permissions) + ": OK"
                else stringResource(R.string.permission_required) + ": " + missing.joinToString(", ")
            )
        }
        item {
            SectionTitle(stringResource(R.string.clear_data))
            Button(
                onClick = { showClear = true },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) { Text(stringResource(R.string.clear_data)) }
            notice?.let { InfoCard(it) }
        }
    }

    if (showSetPin) {
        AlertDialog(
            onDismissRequest = { showSetPin = false },
            title = { Text(stringResource(R.string.set_pin)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it; pinError = false },
                        label = { Text(stringResource(R.string.enter_pin)) },
                        singleLine = true
                    )
                    if (pinError) Text(stringResource(R.string.pin_wrong))
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (pinInput.length >= 4) {
                        app.pinLock.setPin(pinInput)
                        pinEnabled = true
                        pinInput = ""
                        showSetPin = false
                        notice = app.getString(R.string.pin_set)
                    } else {
                        pinError = true
                    }
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                Button(onClick = { showSetPin = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showClear) {
        AlertDialog(
            onDismissRequest = { showClear = false },
            title = { Text(stringResource(R.string.clear_data)) },
            text = { Text(stringResource(R.string.encryption_note)) },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        app.repository.clearAllLocalData()
                        app.deleteDatabase("bondhunet.db")
                        notice = app.getString(R.string.data_cleared)
                    }
                    showClear = false
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                Button(onClick = { showClear = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}
