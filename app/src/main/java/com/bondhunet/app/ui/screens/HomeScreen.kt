package com.bondhunet.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bondhunet.app.BondhuNetApp
import com.bondhunet.app.R
import com.bondhunet.app.network.MeshService
import com.bondhunet.app.ui.navigation.Routes

@Composable
fun HomeScreen(app: BondhuNetApp, onNavigate: (String) -> Unit) {
    val chats by app.repository.chats.collectAsState(initial = emptyList())
    val members by app.repository.allMembers.collectAsState(initial = emptyList())
    val sosActive by app.sosManager.active.collectAsState()
    val connected = MeshService.isConnectedStatic()
    val lastFix by app.locationTracker.fix.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.home_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(8.dp)
            )
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.home_network_status), style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (connected) stringResource(R.string.connected)
                        else stringResource(R.string.disconnected),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (connected) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.error
                    )
                    Text(
                        stringResource(R.string.home_peers_online) + ": " +
                            members.count { it.isOnline },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Card(
                    modifier = Modifier.weight(1f).clickable { onNavigate(Routes.MESSENGER) }
                ) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Chat, contentDescription = null)
                        Text(stringResource(R.string.home_messages), style = MaterialTheme.typography.titleMedium)
                        Text("${chats.sumOf { it.unreadCount }}", style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Card(
                    modifier = Modifier.weight(1f).clickable { onNavigate(Routes.LIVE_MAP) }
                ) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Map, contentDescription = null)
                        Text(stringResource(R.string.nav_live_map), style = MaterialTheme.typography.titleMedium)
                        val fix = lastFix
                        Text(
                            if (fix != null) "%.5f, %.5f".format(fix.latitude, fix.longitude)
                            else stringResource(R.string.no_location),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null)
                        Text(
                            stringResource(R.string.home_last_location),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    val fix = lastFix
                    Text(
                        if (fix != null) {
                            "%.6f, %.6f • ±${fix.accuracyMeters.toInt()} m".format(fix.latitude, fix.longitude)
                        } else {
                            stringResource(R.string.home_no_location)
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { onNavigate(Routes.LIVE_MAP) }) {
                        Text(stringResource(R.string.home_open_map))
                    }
                }
            }
        }
        item {
            Button(
                onClick = { onNavigate(Routes.SOS) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Warning, contentDescription = null)
                Text(
                    text = if (sosActive) stringResource(R.string.sos_active)
                    else stringResource(R.string.home_quick_sos),
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}
