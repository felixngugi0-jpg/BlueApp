package com.example.ble

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import com.example.model.ScannedBleDevice
import com.example.model.TargetDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

sealed interface DiscoveryScanState {
    data object Idle : DiscoveryScanState
    data object Scanning : DiscoveryScanState
    data class Error(val message: String) : DiscoveryScanState
}

class BleDeviceDiscoveryManager(private val context: Context) {

    private val _devices = MutableStateFlow<List<ScannedBleDevice>>(emptyList())
    val devices: StateFlow<List<ScannedBleDevice>> = _devices.asStateFlow()

    private val _scanState = MutableStateFlow<DiscoveryScanState>(DiscoveryScanState.Idle)
    val scanState: StateFlow<DiscoveryScanState> = _scanState.asStateFlow()

    private val discoveredMap = LinkedHashMap<String, ScannedBleDevice>()
    private var activeScanner: BluetoothLeScanner? = null
    private var isScanning = false

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleResult(result)
        }

        override fun onBatchScanResults(results: List<ScanResult>) {
            results.forEach { handleResult(it) }
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            _scanState.value = DiscoveryScanState.Error(scanErrorMessage(errorCode))
        }
    }

    private fun handleResult(result: ScanResult) {
        val parsed = BleFingerprintMatcher.fromScanResult(result)
        synchronized(discoveredMap) {
            val existing = discoveredMap[parsed.address]
            val merged = if (existing != null) {
                parsed.copy(
                    name = parsed.name ?: existing.name,
                    serviceUuids = if (parsed.serviceUuids.isNotEmpty()) parsed.serviceUuids else existing.serviceUuids,
                    manufacturerDataHex = parsed.manufacturerDataHex ?: existing.manufacturerDataHex,
                    serviceDataHex = parsed.serviceDataHex ?: existing.serviceDataHex
                )
            } else {
                parsed
            }
            discoveredMap[merged.address] = merged
            _devices.value = discoveredMap.values
                .sortedWith(
                    compareByDescending<ScannedBleDevice> { !it.name.isNullOrBlank() }
                        .thenByDescending { it.rssi }
                )
        }
    }

    fun startDiscovery(clearPrevious: Boolean = true) {
        if (!BlePermissionHelper.isBleSupported(context)) {
            _scanState.value = DiscoveryScanState.Error("This device does not support Bluetooth Low Energy.")
            return
        }
        if (!BlePermissionHelper.hasScanPermissions(context)) {
            _scanState.value = DiscoveryScanState.Error("Bluetooth and location permissions are required to scan.")
            return
        }
        if (!BlePermissionHelper.isBluetoothEnabled(context)) {
            _scanState.value = DiscoveryScanState.Error("Bluetooth is turned off. Enable Bluetooth to discover devices.")
            return
        }

        stopDiscovery()
        if (clearPrevious) {
            synchronized(discoveredMap) {
                discoveredMap.clear()
                _devices.value = emptyList()
            }
        }

        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            _scanState.value = DiscoveryScanState.Error("BLE scanner unavailable on this device.")
            return
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
                    setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                }
            }
            .build()

        activeScanner = scanner
        try {
            scanner.startScan(listOf(ScanFilter.Builder().build()), settings, scanCallback)
            isScanning = true
            _scanState.value = DiscoveryScanState.Scanning
        } catch (se: SecurityException) {
            isScanning = false
            _scanState.value = DiscoveryScanState.Error("Permission denied when starting BLE scan.")
        } catch (e: Exception) {
            isScanning = false
            _scanState.value = DiscoveryScanState.Error("Unable to start BLE scan: ${e.message ?: "Unknown error"}")
        }
    }

    fun stopDiscovery() {
        if (!isScanning) return
        isScanning = false
        try {
            if (BlePermissionHelper.hasScanPermissions(context)) {
                activeScanner?.stopScan(scanCallback)
            }
        } catch (_: Exception) {
        }
        if (_scanState.value is DiscoveryScanState.Scanning) {
            _scanState.value = DiscoveryScanState.Idle
        }
    }

    companion object {
        fun buildFiltersForTarget(target: TargetDevice): List<ScanFilter> {
            val filters = mutableListOf<ScanFilter>()

            // 1. Hardware Service UUID filters (OR-matched across filters)
            target.serviceUuids.forEach { uuidStr ->
                runCatching { ParcelUuid(UUID.fromString(uuidStr)) }.getOrNull()?.let { parcelUuid ->
                    filters += ScanFilter.Builder().setServiceUuid(parcelUuid).build()
                }
            }

            // 2. Manufacturer ID filter if available (survives MAC randomization)
            target.manufacturerDataHex?.split("|")?.firstOrNull()?.let { firstEntry ->
                val prefix = firstEntry.substringBefore(":")
                val mfgId = prefix.removePrefix("0x").removePrefix("0X").toIntOrNull(16)
                if (mfgId != null) {
                    runCatching {
                        filters += ScanFilter.Builder().setManufacturerData(mfgId, byteArrayOf()).build()
                    }
                }
            }

            // 3. Target Bluetooth MAC address filter so screen-off hardware filtering always stays active
            if (BluetoothAdapter.checkBluetoothAddress(target.address)) {
                runCatching {
                    filters += ScanFilter.Builder().setDeviceAddress(target.address).build()
                }
            }

            return if (filters.isNotEmpty()) filters else listOf(ScanFilter.Builder().build())
        }

        fun scanErrorMessage(errorCode: Int): String = when (errorCode) {
            ScanCallback.SCAN_FAILED_ALREADY_STARTED -> "BLE scan already active."
            ScanCallback.SCAN_FAILED_APPLICATION_REGISTRATION_FAILED ->
                "Bluetooth stack registration failed. Try toggling Bluetooth off and on."
            ScanCallback.SCAN_FAILED_FEATURE_UNSUPPORTED ->
                "Passive BLE scanning feature is unsupported on this hardware."
            ScanCallback.SCAN_FAILED_INTERNAL_ERROR ->
                "Internal Bluetooth error interrupted scanning."
            5 -> "Scanning restricted: Bluetooth scanning started too frequently."
            6 -> "Scanning unavailable while device is in restricted power mode."
            else -> "BLE scan failed (code $errorCode)."
        }
    }
}
