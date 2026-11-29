package com.bondhunet.app.network

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Bluetooth LE discovery + advertising for peer discovery.
 * BLE is used ONLY for discovery and tiny payloads (device id + name);
 * real messages go over Wi-Fi Direct / hotspot TCP. A BLE service UUID
 * identifies BondhuNet devices. Nothing is shown as "found" unless a real
 * advertisement was received.
 */
class BleDiscovery(private val context: Context) {

    data class BlePeer(val deviceAddress: String, val name: String, val rssi: Int)

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter
    private val scanner: BluetoothLeScanner? get() = adapter?.bluetoothLeScanner
    private val advertiser: BluetoothLeAdvertiser? get() = adapter?.bluetoothLeAdvertiser

    private val _peers = MutableStateFlow<List<BlePeer>>(emptyList())
    val peers: StateFlow<List<BlePeer>> = _peers.asStateFlow()

    private val _advertising = MutableStateFlow(false)
    val advertising: StateFlow<Boolean> = _advertising.asStateFlow()

    private var scanCallback: ScanCallback? = null
    private var advertiseCallback: AdvertiseCallback? = null

    private fun hasBlePermission(): Boolean {
        val perms = listOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT
        )
        return perms.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun startScan() {
        if (!hasBlePermission() || adapter?.isEnabled != true) return
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val record = result.scanRecord ?: return
                val uuids = record.serviceUuids ?: return
                if (!uuids.contains(ParcelUuid(SERVICE_UUID))) return
                val name = result.device.name ?: "BondhuNet"
                val peer = BlePeer(result.device.address, name, result.rssi)
                val current = _peers.value.toMutableList()
                val idx = current.indexOfFirst { it.deviceAddress == peer.deviceAddress }
                if (idx >= 0) current[idx] = peer else current.add(peer)
                _peers.value = current
            }
        }
        scanCallback = cb
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        runCatching { scanner?.startScan(null, settings, cb) }
    }

    fun stopScan() {
        scanCallback?.let { runCatching { scanner?.stopScan(it) } }
        scanCallback = null
    }

    fun startAdvertising(deviceName: String) {
        if (!hasBlePermission() || adapter?.isEnabled != true) return
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(false)
            .build()
        val data = AdvertiseData.Builder()
            .addServiceUuid(ParcelUuid(SERVICE_UUID))
            .setIncludeDeviceName(true)
            .build()
        val cb = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
                _advertising.value = true
            }
            override fun onStartFailure(errorCode: Int) {
                _advertising.value = false
            }
        }
        advertiseCallback = cb
        runCatching { advertiser?.startAdvertising(settings, data, cb) }
    }

    fun stopAdvertising() {
        advertiseCallback?.let { runCatching { advertiser?.stopAdvertising(it) } }
        advertiseCallback = null
        _advertising.value = false
    }

    companion object {
        // Randomly generated service UUID for BondhuNet discovery.
        val SERVICE_UUID: UUID = UUID.fromString("7a1e9c2a-4b3d-4e8f-9a12-3f6d5b8c0e21")
    }
}
