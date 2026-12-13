package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class IdentifierReliability {
    HIGH,
    MEDIUM,
    LOW_RANDOM_RISK
}

@Serializable
data class TargetDevice(
    val address: String,
    val advertisedName: String?,
    val serviceUuids: List<String> = emptyList(),
    val manufacturerDataHex: String? = null,
    val serviceDataHex: String? = null,
    val isConnectable: Boolean? = null,
    val reliability: IdentifierReliability = IdentifierReliability.MEDIUM,
    val reliabilityReason: String = "",
    val selectedAtMillis: Long = System.currentTimeMillis()
) {
    val displayName: String
        get() = advertisedName?.takeIf { it.isNotBlank() } ?: "Unnamed BLE Beacon ($address)"

    val primaryIdentifierSummary: String
        get() = buildString {
            append(address)
            if (serviceUuids.isNotEmpty()) {
                append(" • UUID ${serviceUuids.first().take(8)}…")
            } else if (!manufacturerDataHex.isNullOrBlank()) {
                append(" • MFG ${manufacturerDataHex.take(10)}")
            }
        }
}

data class ScannedBleDevice(
    val address: String,
    val name: String?,
    val rssi: Int,
    val isConnectable: Boolean?,
    val serviceUuids: List<String>,
    val manufacturerDataHex: String?,
    val serviceDataHex: String?,
    val txPowerLevel: Int?,
    val lastSeenMillis: Long,
    val reliability: IdentifierReliability,
    val reliabilityReason: String
) {
    val displayName: String
        get() = name?.takeIf { it.isNotBlank() } ?: "Unnamed BLE Device"

    fun toTargetDevice(): TargetDevice = TargetDevice(
        address = address,
        advertisedName = name,
        serviceUuids = serviceUuids,
        manufacturerDataHex = manufacturerDataHex,
        serviceDataHex = serviceDataHex,
        isConnectable = isConnectable,
        reliability = reliability,
        reliabilityReason = reliabilityReason,
        selectedAtMillis = System.currentTimeMillis()
    )
}

enum class AlarmSoundType(val displayName: String, val description: String) {
    HIGH_PITCH_SIREN("Dual-Tone Bike Siren", "Piercing sweeping anti-theft siren"),
    PULSED_KLAXON("Pulsed Klaxon Horn", "Sharp rhythmic horn pulses"),
    URGENT_CHIME("High-Urgency Beacon", "Rapid triple-tone security alert"),
    SYSTEM_ALARM("Device Default Alarm", "Uses your Android alarm ringtone")
}

data class AppSettings(
    val detectionTimeoutSeconds: Int = 10,
    val realertIntervalSeconds: Int = 30,
    val alarmVolumePercent: Int = 100,
    val alarmSoundType: AlarmSoundType = AlarmSoundType.HIGH_PITCH_SIREN,
    val vibrationEnabled: Boolean = true,
    val autoStopAlarmOnReconnect: Boolean = true,
    val autoStartMonitoringOnBoot: Boolean = false,
    val screenOffWakeGuard: Boolean = true,
    val autoArmInBackground: Boolean = false,
    val bluetoothOffAlertEnabled: Boolean = true
)

enum class MonitoringStatus {
    STOPPED,
    SCANNING_INITIAL,
    AVAILABLE,
    NOT_AVAILABLE,
    ERROR_BLUETOOTH_DISABLED,
    ERROR_PERMISSIONS_MISSING,
    ERROR_SCAN_FAILED,
    ERROR_BLE_UNSUPPORTED
}

enum class AlarmState {
    IDLE,
    SOUNDING,
    SILENCED_STILL_MISSING
}

data class MonitoringState(
    val status: MonitoringStatus = MonitoringStatus.STOPPED,
    val alarmState: AlarmState = AlarmState.IDLE,
    val currentRssi: Int? = null,
    val lastDetectedMillis: Long? = null,
    val monitoringStartedMillis: Long? = null,
    val lastLostMillis: Long? = null,
    val errorDetail: String? = null,
    val secondsSinceLastSeen: Long? = null,
    val isBluetoothOffAlertSounding: Boolean = false
)

enum class SignalStrengthBand(val label: String, val bars: Int) {
    EXCELLENT("Very Strong", 4),
    GOOD("Strong", 3),
    FAIR("Moderate", 2),
    WEAK("Weak / Edge", 1),
    NONE("No Signal", 0);

    companion object {
        fun fromRssi(rssi: Int?): SignalStrengthBand = when {
            rssi == null -> NONE
            rssi >= -55 -> EXCELLENT
            rssi >= -70 -> GOOD
            rssi >= -85 -> FAIR
            else -> WEAK
        }
    }
}
