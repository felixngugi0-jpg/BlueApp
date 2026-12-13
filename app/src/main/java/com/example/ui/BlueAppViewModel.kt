package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BlueAppApplication
import com.example.ble.BleMonitorService
import com.example.ble.BlePermissionHelper
import com.example.ble.DiscoveryScanState
import com.example.data.local.SecurityEventEntity
import com.example.model.AlarmSoundType
import com.example.model.AppSettings
import com.example.model.MonitoringState
import com.example.model.ScannedBleDevice
import com.example.model.TargetDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EnvironmentStatus(
    val isBleSupported: Boolean = true,
    val isBluetoothEnabled: Boolean = true,
    val hasScanPermissions: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isLocationServiceEnabled: Boolean = true,
    val isIgnoringBatteryOptimizations: Boolean = false,
    val missingPermissions: List<String> = emptyList()
)

class BlueAppViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as BlueAppApplication

    val targetDevice: StateFlow<TargetDevice?> = app.preferencesRepository.targetDeviceFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val settings: StateFlow<AppSettings> = app.preferencesRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val monitoringState: StateFlow<MonitoringState> = app.monitoringStateHolder.state

    val discoveredDevices: StateFlow<List<ScannedBleDevice>> = app.discoveryManager.devices

    val discoveryScanState: StateFlow<DiscoveryScanState> = app.discoveryManager.scanState

    val historyEvents: StateFlow<List<SecurityEventEntity>> = app.historyRepository.eventsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _environmentStatus = MutableStateFlow(readEnvironmentStatus())
    val environmentStatus: StateFlow<EnvironmentStatus> = _environmentStatus.asStateFlow()

    fun refreshEnvironmentStatus() {
        _environmentStatus.value = readEnvironmentStatus()
    }

    private fun readEnvironmentStatus(): EnvironmentStatus {
        val ctx = getApplication<Application>()
        return EnvironmentStatus(
            isBleSupported = BlePermissionHelper.isBleSupported(ctx),
            isBluetoothEnabled = BlePermissionHelper.isBluetoothEnabled(ctx),
            hasScanPermissions = BlePermissionHelper.hasScanPermissions(ctx),
            hasNotificationPermission = BlePermissionHelper.hasNotificationPermission(ctx),
            isLocationServiceEnabled = BlePermissionHelper.isLocationServiceEnabled(ctx),
            isIgnoringBatteryOptimizations = BlePermissionHelper.isIgnoringBatteryOptimizations(ctx),
            missingPermissions = BlePermissionHelper.missingPermissionsList(ctx)
        )
    }

    fun startDiscovery(clearPrevious: Boolean = true) {
        refreshEnvironmentStatus()
        app.discoveryManager.startDiscovery(clearPrevious)
    }

    fun stopDiscovery() {
        app.discoveryManager.stopDiscovery()
    }

    fun selectTargetDevice(device: ScannedBleDevice) {
        viewModelScope.launch {
            val wasMonitoring = monitoringState.value.status != com.example.model.MonitoringStatus.STOPPED
            if (wasMonitoring) {
                BleMonitorService.stopMonitoring(getApplication())
            }
            app.preferencesRepository.saveTargetDevice(device.toTargetDevice())
            app.discoveryManager.stopDiscovery()
        }
    }

    fun clearTargetDevice() {
        viewModelScope.launch {
            BleMonitorService.stopMonitoring(getApplication())
            app.preferencesRepository.clearTargetDevice()
        }
    }

    fun startMonitoring() {
        refreshEnvironmentStatus()
        app.discoveryManager.stopDiscovery()
        BleMonitorService.startMonitoring(getApplication())
    }

    fun onAppMovedToBackground() {
        val currentSettings = settings.value
        val hasTarget = targetDevice.value != null
        val isStopped = monitoringState.value.status == com.example.model.MonitoringStatus.STOPPED
        val ctx = getApplication<Application>()
        if (currentSettings.autoArmInBackground &&
            hasTarget &&
            isStopped &&
            BlePermissionHelper.hasScanPermissions(ctx) &&
            BlePermissionHelper.isBluetoothEnabled(ctx)
        ) {
            BleMonitorService.startMonitoring(ctx)
        }
    }

    fun stopMonitoring() {
        BleMonitorService.stopMonitoring(getApplication())
    }

    fun silenceAlarm() {
        BleMonitorService.silenceAlarm(getApplication())
    }

    fun silenceBluetoothOffAlert() {
        BleMonitorService.silenceBluetoothOffAlert(getApplication())
    }

    fun updateDetectionTimeout(seconds: Int) {
        viewModelScope.launch { app.preferencesRepository.updateDetectionTimeout(seconds) }
    }

    fun updateRealertInterval(seconds: Int) {
        viewModelScope.launch { app.preferencesRepository.updateRealertInterval(seconds) }
    }

    fun updateAlarmVolume(percent: Int) {
        viewModelScope.launch { app.preferencesRepository.updateAlarmVolume(percent) }
    }

    fun updateAlarmSoundType(soundType: AlarmSoundType) {
        viewModelScope.launch { app.preferencesRepository.updateAlarmSoundType(soundType) }
    }

    fun updateVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch { app.preferencesRepository.updateVibrationEnabled(enabled) }
    }

    fun updateAutoStopAlarm(enabled: Boolean) {
        viewModelScope.launch { app.preferencesRepository.updateAutoStopAlarm(enabled) }
    }

    fun updateAutoStartOnBoot(enabled: Boolean) {
        viewModelScope.launch { app.preferencesRepository.updateAutoStartOnBoot(enabled) }
    }

    fun updateScreenOffWakeGuard(enabled: Boolean) {
        viewModelScope.launch { app.preferencesRepository.updateScreenOffWakeGuard(enabled) }
    }

    fun updateAutoArmInBackground(enabled: Boolean) {
        viewModelScope.launch { app.preferencesRepository.updateAutoArmInBackground(enabled) }
    }

    fun updateBluetoothOffAlertEnabled(enabled: Boolean) {
        viewModelScope.launch { app.preferencesRepository.updateBluetoothOffAlertEnabled(enabled) }
    }

    fun previewAlarmSound() {
        val current = settings.value
        app.alarmAudioController.playPreview(
            soundType = current.alarmSoundType,
            volumePercent = current.alarmVolumePercent,
            vibrationEnabled = current.vibrationEnabled
        )
    }

    fun stopSoundPreview() {
        app.alarmAudioController.stopAlarm()
    }

    fun clearHistory() {
        viewModelScope.launch { app.historyRepository.clearHistory() }
    }

    override fun onCleared() {
        app.discoveryManager.stopDiscovery()
        super.onCleared()
    }
}
