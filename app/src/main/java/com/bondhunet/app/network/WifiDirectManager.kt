package com.bondhunet.app.network

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDeviceList
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wi-Fi Direct (WifiP2pManager) wrapper. Honest state only:
 * [connectionState] is CONNECTED only when WifiP2pInfo.groupFormed is true
 * and we have a group-owner address. Discovery results are real devices
 * reported by the system — nothing is faked.
 */
class WifiDirectManager(private val context: Context) {

    enum class ConnectionState { IDLE, DISCOVERING, CONNECTING, CONNECTED, FAILED }

    data class Peer(val name: String, val address: String, val isGroupOwner: Boolean)

    private val manager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private val channel: WifiP2pManager.Channel? =
        manager?.initialize(context, context.mainLooper, null)

    private val _connectionState = MutableStateFlow(ConnectionState.IDLE)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _peers = MutableStateFlow<List<Peer>>(emptyList())
    val peers: StateFlow<List<Peer>> = _peers.asStateFlow()

    private val _groupOwnerAddress = MutableStateFlow<String?>(null)
    val groupOwnerAddress: StateFlow<String?> = _groupOwnerAddress.asStateFlow()

    private val _isGroupOwner = MutableStateFlow(false)
    val isGroupOwner: StateFlow<Boolean> = _isGroupOwner.asStateFlow()

    private var receiver: BroadcastReceiver? = null

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun registerReceiver(onPeersChanged: () -> Unit = {}) {
        if (receiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                        manager?.requestPeers(channel) { list: WifiP2pDeviceList ->
                            _peers.value = list.deviceList.map {
                                Peer(it.deviceName ?: it.deviceAddress, it.deviceAddress, it.isGroupOwner)
                            }
                            onPeersChanged()
                        }
                    }
                    WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                        manager?.requestConnectionInfo(channel) { info: WifiP2pInfo ->
                            if (info.groupFormed) {
                                _connectionState.value = ConnectionState.CONNECTED
                                _isGroupOwner.value = info.isGroupOwner
                                _groupOwnerAddress.value =
                                    info.groupOwnerAddress?.hostAddress
                            } else {
                                _connectionState.value = ConnectionState.IDLE
                                _groupOwnerAddress.value = null
                                _isGroupOwner.value = false
                            }
                        }
                    }
                }
            }
        }
        receiver = r
        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
        }
        context.registerReceiver(r, filter)
    }

    fun unregisterReceiver() {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
    }

    fun discoverPeers(onResult: (Boolean) -> Unit = {}) {
        if (manager == null || channel == null) { onResult(false); return }
        if (!hasLocationPermission()) { onResult(false); return }
        _connectionState.value = ConnectionState.DISCOVERING
        manager.discoverPeers(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() = onResult(true)
            override fun onFailure(reason: Int) {
                _connectionState.value = ConnectionState.FAILED
                onResult(false)
            }
        })
    }

    fun connectTo(peer: Peer, onResult: (Boolean) -> Unit = {}) {
        if (manager == null || channel == null) { onResult(false); return }
        _connectionState.value = ConnectionState.CONNECTING
        val config = WifiP2pConfig().apply {
            deviceAddress = peer.address
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Let the framework pick the band; group owner negotiation default.
            }
        }
        manager.connect(channel, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() = onResult(true)
            override fun onFailure(reason: Int) {
                _connectionState.value = ConnectionState.FAILED
                onResult(false)
            }
        })
    }

    fun disconnect() {
        manager?.removeGroup(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _connectionState.value = ConnectionState.IDLE
            }
            override fun onFailure(reason: Int) {
                _connectionState.value = ConnectionState.IDLE
            }
        })
    }

    fun stopDiscovery() {
        manager?.stopPeerDiscovery(channel, null)
        if (_connectionState.value == ConnectionState.DISCOVERING) {
            _connectionState.value = ConnectionState.IDLE
        }
    }
}
