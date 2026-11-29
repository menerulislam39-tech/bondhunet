package com.bondhunet.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bondhunet.app.BondhuNetApp
import com.bondhunet.app.R
import com.bondhunet.app.ui.components.InfoCard
import com.bondhunet.app.ui.theme.SosRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SosScreen(app: BondhuNetApp) {
    val active by app.sosManager.active.collectAsState()
    val events by app.repository.sosEvents.collectAsState(initial = emptyList())
    val fix by app.locationTracker.fix.collectAsState()
    var confirm by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            stringResource(R.string.sos_tap_to_send),
            style = MaterialTheme.typography.titleMedium
        )
        Button(
            onClick = {
                if (active) {
                    app.sosManager.cancelSos(app.deviceId, app.displayName)
                } else {
                    confirm = true
                }
            },
            shape = CircleShape,
            modifier = Modifier.size(200.dp)
        ) {
            Text(
                text = if (active) stringResource(R.string.sos_cancel)
                else stringResource(R.string.sos_button),
                style = MaterialTheme.typography.headlineLarge
            )
        }
        if (active) {
            Text(
                stringResource(R.string.sos_active),
                color = SosRed,
                style = MaterialTheme.typography.titleMedium
            )
        }
        val myFix = fix
        InfoCard(
            if (myFix != null) {
                "${stringResource(R.string.sos_last_location)}: " +
                    "%.6f, %.6f".format(myFix.latitude, myFix.longitude)
            } else {
                stringResource(R.string.sos_no_location)
            }
        )
        Text(stringResource(R.string.sos_history), style = MaterialTheme.typography.titleMedium)
        LazyColumn(Modifier.fillMaxWidth()) {
            items(events) { event ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(event.senderName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                                .format(Date(event.createdAt)),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            if (event.isActive) stringResource(R.string.sos_active)
                            else stringResource(R.string.sos_cancelled),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (event.latitude != null && event.longitude != null) {
                            Text(
                                "%.6f, %.6f".format(event.latitude, event.longitude),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.sos_confirm_title)) },
            text = { Text(stringResource(R.string.sos_confirm_message)) },
            confirmButton = {
                Button(onClick = {
                    confirm = false
                    app.sosManager.triggerSos(app.deviceId, app.displayName, fix)
                    app.announcer.announceSosSent()
                }) { Text(stringResource(R.string.sos_send)) }
            },
            dismissButton = {
                Button(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}
