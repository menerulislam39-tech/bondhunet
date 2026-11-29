package com.bondhunet.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bondhunet.app.BondhuNetApp
import com.bondhunet.app.R
import com.bondhunet.app.admin.QrInvite
import com.bondhunet.app.ui.components.SectionTitle
import kotlinx.coroutines.launch

/**
 * Admin dashboard: group CRUD, member management, distance thresholds,
 * announcements, QR invite codes. Admin rights here are per-group and
 * local — there is no server, so "admin" means the group creator on this
 * device.
 */
@Composable
fun AdminScreen(app: BondhuNetApp) {
    val groups by app.repository.groups.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var showCreate by remember { mutableStateOf(false) }
    var groupName by remember { mutableStateOf("") }
    var selectedGroupId by remember { mutableStateOf<String?>(null) }
    var announcement by remember { mutableStateOf("") }
    var thresholdText by remember { mutableStateOf("") }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            SectionTitle(stringResource(R.string.admin_dashboard))
            Button(
                onClick = { showCreate = true },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text(stringResource(R.string.create_group))
            }
        }
        items(groups) { group ->
            val members by app.repository.members(group.id).collectAsState(initial = emptyList())
            val expanded = selectedGroupId == group.id
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text(group.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${members.size} ${stringResource(R.string.group_members)} • " +
                                    "${stringResource(R.string.distance_threshold)}: " +
                                    "${group.distanceThresholdMeters} m",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        IconButton(onClick = {
                            scope.launch { app.repository.deleteGroup(group.id) }
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_group))
                        }
                    }
                    Button(onClick = {
                        selectedGroupId = if (expanded) null else group.id
                    }) {
                        Text(if (expanded) stringResource(R.string.close) else stringResource(R.string.group_settings))
                    }
                    if (expanded) {
                        // QR invite
                        val bitmap = remember(group.inviteCode) {
                            QrInvite.encodeToBitmap(
                                QrInvite.joinPayload(group.id, group.inviteCode)
                            )
                        }
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = stringResource(R.string.qr_invite),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                            )
                        }
                        Text(
                            "${stringResource(R.string.invite_code)}: ${group.inviteCode}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedTextField(
                            value = thresholdText,
                            onValueChange = { thresholdText = it },
                            label = { Text(stringResource(R.string.distance_alert_threshold)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                        )
                        Button(onClick = {
                            thresholdText.toIntOrNull()?.let { meters ->
                                scope.launch {
                                    app.repository.setGroupThreshold(group.id, meters)
                                    app.prefs.distanceThresholdMeters = meters
                                }
                            }
                        }) { Text(stringResource(R.string.save)) }
                        OutlinedTextField(
                            value = announcement,
                            onValueChange = { announcement = it },
                            label = { Text(stringResource(R.string.announcement_text)) },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                        )
                        Button(onClick = {
                            if (announcement.isNotBlank()) {
                                scope.launch {
                                    app.repository.setGroupAnnouncement(group.id, announcement)
                                }
                            }
                        }) { Text(stringResource(R.string.publish_announcement)) }
                        Text(
                            stringResource(R.string.member_list),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        for (member in members) {
                            Row(Modifier.fillMaxWidth()) {
                                Text(
                                    member.displayName +
                                        if (member.isAdmin) " (${stringResource(R.string.nav_admin)})" else "",
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = {
                                    scope.launch {
                                        app.repository.setMemberAdmin(member.id, !member.isAdmin)
                                    }
                                }) {
                                    Icon(Icons.Filled.PersonAdd, contentDescription = stringResource(R.string.make_admin))
                                }
                                IconButton(onClick = {
                                    scope.launch { app.repository.removeMember(member.id) }
                                }) {
                                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.remove_member))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text(stringResource(R.string.create_group)) },
            text = {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text(stringResource(R.string.group_name)) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (groupName.isNotBlank()) {
                        scope.launch {
                            app.repository.createGroup(groupName.trim(), app.deviceId)
                        }
                        groupName = ""
                        showCreate = false
                    }
                }) { Text(stringResource(R.string.create)) }
            },
            dismissButton = {
                Button(onClick = { showCreate = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}
