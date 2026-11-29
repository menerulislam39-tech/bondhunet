package com.bondhunet.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bondhunet.app.BondhuNetApp
import com.bondhunet.app.R
import com.bondhunet.app.network.MeshService
import com.bondhunet.app.network.WifiDirectManager
import com.bondhunet.app.ui.components.ErrorCard
import com.bondhunet.app.ui.components.InfoCard
import com.bondhunet.app.ui.components.SectionTitle
import com.bondhunet.app.ui.components.SettingRow

/**
 * Network screen: honest connection state only. Wi-Fi Direct peers are
 * real system-reported devices; BLE peers are real advertisements; mesh
 * status shows only sockets that are actually open.
 */
@Composable
fun NetworkScreen(app: BondhuNetApp) {
    val wifiState by app.wifiDirect.connectionState.collectAsState()
    val wifiPeers by app.wifiDirect.peers.collectAsState()
    val blePeers by app.ble.peers.collectAsState()
    val bleAdvertising by app.ble.advertising.collectAsState()
    var discovering by remember { mutableStateOf(false) }
    val connected = MeshService.isConnectedStatic()
    val meshPeers = MeshService.connectedPeersStatic()

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            SectionTitle(stringResource(R.string.mesh_status))
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        if (connected) stringResource(R.string.connected)
                        else stringResource(R.string.disconnected),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (connected) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.error
                    )
                    Text(
                        "${stringResource(R.string.mesh_hops)}: ${meshPeers.size} " +
                            stringResource(R.string.relay),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (meshPeers.isEmpty()) {
                        Text(
                            stringResource(R.string.network_unavailable),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.wifi_direct))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = {
                    discovering = true
                    app.wifiDirect.registerReceiver()
                    app.wifiDirect.discoverPeers()
                }) { Text(stringResource(R.string.start_discovery)) }
                Button(onClick = {
                    discovering = false
                    app.wifiDirect.stopDiscovery()
                }) { Text(stringResource(R.string.stop_discovery)) }
            }
            Text(
                "${stringResource(R.string.wifi_direct)}: ${wifiState.name}",
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium
            )
            if (wifiPeers.isEmpty()) {
                InfoCard(stringResource(R.string.no_peers))
            }
        }
        items(wifiPeers) { peer ->
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(peer.name, style = MaterialTheme.typography.titleMedium)
                        Text(peer.address, style = MaterialTheme.typography.bodySmall)
                        if (peer.isGroupOwner) Text(stringResource(R.string.group_owner))
                    }
                    Button(onClick = {
                        app.wifiDirect.connectTo(peer) { ok ->
                            if (ok) {
                                // Once the P2P group is formed, the group owner
                                // address is the mesh host to connect to.
                                val host = app.wifiDirect.groupOwnerAddress.value
                                if (host != null) MeshService.connectToPeerStatic(host)
                            }
                        }
                    }) { Text(stringResource(R.string.connect)) }
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.ble_discovery))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = { app.ble.startScan() }) {
                    Text(stringResource(R.string.start_discovery))
                }
                Button(onClick = {
                    app.ble.startAdvertising(app.displayName)
                }) {
                    Text(if (bleAdvertising) stringResource(R.string.connected) else stringResource(R.string.ble_discovery))
                }
            }
            if (blePeers.isEmpty()) {
                InfoCard(stringResource(R.string.no_peers))
            }
        }
        items(blePeers) { peer ->
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(peer.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${peer.deviceAddress} • ${stringResource(R.string.signal)}: ${peer.rssi} dBm",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        item {
            SettingRow(
                title = stringResource(R.string.auto_reconnect),
                checked = app.prefs.autoReconnectEnabled,
                onCheckedChange = { app.prefs.autoReconnectEnabled = it }
            )
            if (wifiState == WifiDirectManager.ConnectionState.FAILED) {
                ErrorCard(stringResource(R.string.error_no_network))
            }
        }
    }
}
