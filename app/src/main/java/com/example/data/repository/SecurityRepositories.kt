package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.local.SecurityEventDao
import com.example.data.local.SecurityEventEntity
import com.example.data.local.SecurityEventType
import com.example.model.AlarmSoundType
import com.example.model.AppSettings
import com.example.model.TargetDevice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.blueAppDataStore: DataStore<Preferences> by preferencesDataStore(name = "blueapp_prefs")

class SecurityPreferencesRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val TARGET_DEVICE_JSON = stringPreferencesKey("target_device_json")
        val MONITORING_DESIRED = booleanPreferencesKey("monitoring_desired")
        val DETECTION_TIMEOUT_SEC = intPreferencesKey("detection_timeout_sec")
        val REALERT_INTERVAL_SEC = intPreferencesKey("realert_interval_sec")
        val ALARM_VOLUME_PCT = intPreferencesKey("alarm_volume_pct")
        val ALARM_SOUND_TYPE = stringPreferencesKey("alarm_sound_type")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val AUTO_STOP_ALARM = booleanPreferencesKey("auto_stop_alarm")
        val AUTO_START_ON_BOOT = booleanPreferencesKey("auto_start_on_boot")
        val SCREEN_OFF_WAKE_GUARD = booleanPreferencesKey("screen_off_wake_guard")
        val AUTO_ARM_IN_BACKGROUND = booleanPreferencesKey("auto_arm_in_background")
        val BLUETOOTH_OFF_ALERT_ENABLED = booleanPreferencesKey("bluetooth_off_alert_enabled")
    }

    val targetDeviceFlow: Flow<TargetDevice?> = context.blueAppDataStore.data.map { prefs ->
        prefs[Keys.TARGET_DEVICE_JSON]?.let { raw ->
            runCatching { json.decodeFromString<TargetDevice>(raw) }.getOrNull()
        }
    }

    val isMonitoringDesiredFlow: Flow<Boolean> = context.blueAppDataStore.data.map { prefs ->
        prefs[Keys.MONITORING_DESIRED] ?: false
    }

    val settingsFlow: Flow<AppSettings> = context.blueAppDataStore.data.map { prefs ->
        val soundName = prefs[Keys.ALARM_SOUND_TYPE]
        val soundType = AlarmSoundType.entries.find { it.name == soundName }
            ?: AlarmSoundType.HIGH_PITCH_SIREN
        AppSettings(
            detectionTimeoutSeconds = (prefs[Keys.DETECTION_TIMEOUT_SEC] ?: 10).coerceIn(3, 60),
            realertIntervalSeconds = (prefs[Keys.REALERT_INTERVAL_SEC] ?: 30).coerceIn(10, 180),
            alarmVolumePercent = (prefs[Keys.ALARM_VOLUME_PCT] ?: 100).coerceIn(10, 100),
            alarmSoundType = soundType,
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
            autoStopAlarmOnReconnect = prefs[Keys.AUTO_STOP_ALARM] ?: true,
            autoStartMonitoringOnBoot = prefs[Keys.AUTO_START_ON_BOOT] ?: false,
            screenOffWakeGuard = prefs[Keys.SCREEN_OFF_WAKE_GUARD] ?: true,
            autoArmInBackground = prefs[Keys.AUTO_ARM_IN_BACKGROUND] ?: false,
            bluetoothOffAlertEnabled = prefs[Keys.BLUETOOTH_OFF_ALERT_ENABLED] ?: true
        )
    }

    suspend fun getTargetDeviceOnce(): TargetDevice? = targetDeviceFlow.first()

    suspend fun getSettingsOnce(): AppSettings = settingsFlow.first()

    suspend fun isMonitoringDesiredOnce(): Boolean = isMonitoringDesiredFlow.first()

    suspend fun saveTargetDevice(device: TargetDevice) {
        context.blueAppDataStore.edit { prefs ->
            prefs[Keys.TARGET_DEVICE_JSON] = json.encodeToString(device)
        }
    }

    suspend fun clearTargetDevice() {
        context.blueAppDataStore.edit { prefs ->
            prefs.remove(Keys.TARGET_DEVICE_JSON)
            prefs[Keys.MONITORING_DESIRED] = false
        }
    }

    suspend fun setMonitoringDesired(desired: Boolean) {
        context.blueAppDataStore.edit { prefs ->
            prefs[Keys.MONITORING_DESIRED] = desired
        }
    }

    suspend fun updateDetectionTimeout(seconds: Int) {
        context.blueAppDataStore.edit { prefs ->
            prefs[Keys.DETECTION_TIMEOUT_SEC] = seconds.coerceIn(3, 60)
        }
    }

    suspend fun updateRealertInterval(seconds: Int) {
        context.blueAppDataStore.edit { prefs ->
            prefs[Keys.REALERT_INTERVAL_SEC] = seconds.coerceIn(10, 180)
        }
    }

    suspend fun updateAlarmVolume(percent: Int) {
        context.blueAppDataStore.edit { prefs ->
            prefs[Keys.ALARM_VOLUME_PCT] = percent.coerceIn(10, 100)
        }
    }

    suspend fun updateAlarmSoundType(soundType: AlarmSoundType) {
        context.blueAppDataStore.edit { prefs ->
            prefs[Keys.ALARM_SOUND_TYPE] = soundType.name
        }
    }

    suspend fun updateVibrationEnabled(enabled: Boolean) {
        context.blueAppDataStore.edit { prefs ->
            prefs[Keys.VIBRATION_ENABLED] = enabled
        }
    }

    suspend fun updateAutoStopAlarm(enabled: Boolean) {
        context.blueAppDataStore.edit { prefs ->
            prefs[Keys.AUTO_STOP_ALARM] = enabled
        }
    }

    suspend fun updateAutoStartOnBoot(enabled: Boolean) {
        context.blueAppDataStore.edit { prefs ->
            prefs[Keys.AUTO_START_ON_BOOT] = enabled
        }
    }

    suspend fun updateScreenOffWakeGuard(enabled: Boolean) {
        context.blueAppDataStore.edit { prefs ->
            prefs[Keys.SCREEN_OFF_WAKE_GUARD] = enabled
        }
    }

    suspend fun updateAutoArmInBackground(enabled: Boolean) {
        context.blueAppDataStore.edit { prefs ->
            prefs[Keys.AUTO_ARM_IN_BACKGROUND] = enabled
        }
    }

    suspend fun updateBluetoothOffAlertEnabled(enabled: Boolean) {
        context.blueAppDataStore.edit { prefs ->
            prefs[Keys.BLUETOOTH_OFF_ALERT_ENABLED] = enabled
        }
    }
}

class SecurityHistoryRepository(private val dao: SecurityEventDao) {
    val eventsFlow: Flow<List<SecurityEventEntity>> = dao.observeAllEvents()

    suspend fun logEvent(
        type: SecurityEventType,
        deviceName: String,
        deviceIdentifier: String,
        details: String,
        rssi: Int? = null
    ) {
        dao.insertEvent(
            SecurityEventEntity(
                timestampMillis = System.currentTimeMillis(),
                eventType = type.name,
                deviceName = deviceName,
                deviceIdentifier = deviceIdentifier,
                details = details,
                rssi = rssi
            )
        )
    }

    suspend fun clearHistory() {
        dao.clearAllEvents()
    }
}
