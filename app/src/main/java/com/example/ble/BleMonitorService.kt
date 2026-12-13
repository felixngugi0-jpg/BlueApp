package com.example.ble

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.BlueAppApplication
import com.example.MainActivity
import com.example.R
import com.example.data.local.SecurityEventType
import com.example.model.AlarmState
import com.example.model.AppSettings
import com.example.model.MonitoringState
import com.example.model.MonitoringStatus
import com.example.model.SignalStrengthBand
import com.example.model.TargetDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class BleMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var app: BlueAppApplication
    private lateinit var notificationManager: NotificationManager
    private var wakeLock: PowerManager.WakeLock? = null

    private var activeScanner: BluetoothLeScanner? = null
    private var isBleScanning = false
    private var currentTarget: TargetDevice? = null
    private var currentSettings: AppSettings = AppSettings()

    private var referenceSeenMillis: Long = 0L
    private var lastSilencedMillis: Long = 0L
    private var lastNotificationUpdateMillis: Long = 0L
    private var activeScanMode: Int = ScanSettings.SCAN_MODE_LOW_LATENCY

    private var tickerJob: Job? = null
    private var settingsJob: Job? = null
    private var receiverRegistered = false

    private val bluetoothStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            when (state) {
                BluetoothAdapter.STATE_OFF, BluetoothAdapter.STATE_TURNING_OFF -> {
                    val currentStatus = app.monitoringStateHolder.state.value.status
                    if (currentStatus == MonitoringStatus.STOPPED ||
                        currentStatus == MonitoringStatus.ERROR_BLUETOOTH_DISABLED
                    ) {
                        return
                    }
                    handleMonitoringInterrupt(
                        status = MonitoringStatus.ERROR_BLUETOOTH_DISABLED,
                        detail = "Bluetooth was turned off. Monitoring paused — tap Enable Bluetooth immediately."
                    )
                }
                BluetoothAdapter.STATE_ON -> {
                    val target = currentTarget
                    if (target != null && app.monitoringStateHolder.state.value.status == MonitoringStatus.ERROR_BLUETOOTH_DISABLED) {
                        cancelBluetoothOffNotification()
                        app.alarmAudioController.stopAlarm()
                        resumeMonitoringAfterRecovery(target)
                    }
                }
            }
        }
    }

    private val bleScanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            processScanResult(result)
        }

        override fun onBatchScanResults(results: List<ScanResult>) {
            results.forEach { processScanResult(it) }
        }

        override fun onScanFailed(errorCode: Int) {
            // Code 1 (SCAN_FAILED_ALREADY_STARTED) can happen on fast restart; treat others as interruption
            if (errorCode == ScanCallback.SCAN_FAILED_ALREADY_STARTED) return
            isBleScanning = false
            handleMonitoringInterrupt(
                status = MonitoringStatus.ERROR_SCAN_FAILED,
                detail = BleDeviceDiscoveryManager.scanErrorMessage(errorCode)
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        app = application as BlueAppApplication
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannels()

        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BlueApp::BleMonitorWakeLock")?.apply {
            setReferenceCounted(false)
        }

        if (!receiverRegistered) {
            val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(bluetoothStateReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(bluetoothStateReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_MONITORING -> {
                stopMonitoringAndShutdown(logEvent = true)
                return START_NOT_STICKY
            }
            ACTION_SILENCE_ALARM -> {
                silenceAlarmOnly()
                return START_STICKY
            }
            ACTION_SILENCE_BT_ALERT -> {
                silenceBluetoothOffAlertOnly()
                return START_STICKY
            }
            ACTION_START_MONITORING, null -> {
                promoteToForeground("Initializing motorbike BLE monitor…", isAlert = false)
                startOrEnsureMonitoring()
                return START_STICKY
            }
            else -> return START_STICKY
        }
    }

    private fun startOrEnsureMonitoring() {
        settingsJob?.cancel()
        settingsJob = serviceScope.launch {
            app.preferencesRepository.settingsFlow.collectLatest { updated ->
                val previousTimeout = currentSettings.detectionTimeoutSeconds
                val previousWakeGuard = currentSettings.screenOffWakeGuard
                currentSettings = updated
                if (previousWakeGuard != updated.screenOffWakeGuard) {
                    syncWakeLockForSession()
                }
                if (isBleScanning && previousTimeout != updated.detectionTimeoutSeconds) {
                    val target = currentTarget
                    if (target != null) {
                        restartBleScanWithOptimalMode(target)
                    }
                }
            }
        }

        serviceScope.launch {
            val target = app.preferencesRepository.getTargetDeviceOnce()
            if (target == null) {
                app.monitoringStateHolder.set(
                    MonitoringState(
                        status = MonitoringStatus.STOPPED,
                        errorDetail = "No motorbike BLE device selected."
                    )
                )
                stopSelf()
                return@launch
            }
            currentTarget = target
            currentSettings = app.preferencesRepository.getSettingsOnce()
            app.preferencesRepository.setMonitoringDesired(true)

            beginMonitoringSession(target)
        }
    }

    private fun beginMonitoringSession(target: TargetDevice) {
        if (!BlePermissionHelper.isBleSupported(this)) {
            handleMonitoringInterrupt(
                status = MonitoringStatus.ERROR_BLE_UNSUPPORTED,
                detail = "This phone does not support Bluetooth Low Energy hardware."
            )
            return
        }
        if (!BlePermissionHelper.hasScanPermissions(this)) {
            handleMonitoringInterrupt(
                status = MonitoringStatus.ERROR_PERMISSIONS_MISSING,
                detail = "Bluetooth or Location permissions are missing. Grant permissions to monitor."
            )
            return
        }
        if (!BlePermissionHelper.isBluetoothEnabled(this)) {
            handleMonitoringInterrupt(
                status = MonitoringStatus.ERROR_BLUETOOTH_DISABLED,
                detail = "Bluetooth is disabled. Turn on Bluetooth to monitor your motorbike."
            )
            return
        }

        val now = System.currentTimeMillis()
        referenceSeenMillis = now
        lastSilencedMillis = 0L

        app.monitoringStateHolder.set(
            MonitoringState(
                status = MonitoringStatus.SCANNING_INITIAL,
                alarmState = AlarmState.IDLE,
                monitoringStartedMillis = now,
                lastDetectedMillis = null,
                secondsSinceLastSeen = 0L
            )
        )

        serviceScope.launch {
            app.historyRepository.logEvent(
                type = SecurityEventType.MONITORING_STARTED,
                deviceName = target.displayName,
                deviceIdentifier = target.address,
                details = "Timeout ${currentSettings.detectionTimeoutSeconds}s • Re-alert ${currentSettings.realertIntervalSeconds}s"
            )
        }

        BackgroundWatchdogReceiver.cancelScheduledRestart(this)
        syncWakeLockForSession()
        startBleScan(target, ScanSettings.SCAN_MODE_LOW_LATENCY)
        startWatchdogTicker()
        updateMonitoringNotification(
            "Background guard active • Searching for ${target.displayName}…",
            force = true
        )
    }

    private fun resumeMonitoringAfterRecovery(target: TargetDevice) {
        if (!BlePermissionHelper.hasScanPermissions(this) || !BlePermissionHelper.isBluetoothEnabled(this)) {
            return
        }
        val now = System.currentTimeMillis()
        referenceSeenMillis = now
        app.monitoringStateHolder.update {
            it.copy(
                status = MonitoringStatus.SCANNING_INITIAL,
                alarmState = AlarmState.IDLE,
                errorDetail = null,
                secondsSinceLastSeen = 0L,
                isBluetoothOffAlertSounding = false
            )
        }
        syncWakeLockForSession()
        startBleScan(target, ScanSettings.SCAN_MODE_LOW_LATENCY)
        startWatchdogTicker()
        updateMonitoringNotification("Bluetooth restored — scanning for ${target.displayName}", force = true)
    }

    private fun startBleScan(target: TargetDevice, scanMode: Int) {
        stopBleScanOnly()
        val manager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val scanner = manager?.adapter?.bluetoothLeScanner
        if (scanner == null) {
            handleMonitoringInterrupt(
                status = MonitoringStatus.ERROR_SCAN_FAILED,
                detail = "Bluetooth LE scanner unavailable."
            )
            return
        }

        val settings = ScanSettings.Builder()
            .setScanMode(scanMode)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
                    setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                }
            }
            .build()

        val filters = BleDeviceDiscoveryManager.buildFiltersForTarget(target)
        activeScanner = scanner
        activeScanMode = scanMode

        try {
            scanner.startScan(filters, settings, bleScanCallback)
            isBleScanning = true
        } catch (se: SecurityException) {
            isBleScanning = false
            handleMonitoringInterrupt(
                status = MonitoringStatus.ERROR_PERMISSIONS_MISSING,
                detail = "BLE scan permission revoked by system."
            )
        } catch (e: Exception) {
            isBleScanning = false
            handleMonitoringInterrupt(
                status = MonitoringStatus.ERROR_SCAN_FAILED,
                detail = "Failed to start BLE scan: ${e.message ?: "Unknown error"}"
            )
        }
    }

    private fun restartBleScanWithOptimalMode(target: TargetDevice) {
        val currentStatus = app.monitoringStateHolder.state.value.status
        val desiredMode = when {
            currentStatus != MonitoringStatus.AVAILABLE -> ScanSettings.SCAN_MODE_LOW_LATENCY
            currentSettings.detectionTimeoutSeconds <= 7 -> ScanSettings.SCAN_MODE_LOW_LATENCY
            else -> ScanSettings.SCAN_MODE_BALANCED
        }
        if (desiredMode != activeScanMode) {
            startBleScan(target, desiredMode)
        }
    }

    private fun stopBleScanOnly() {
        if (!isBleScanning) return
        isBleScanning = false
        try {
            if (BlePermissionHelper.hasScanPermissions(this)) {
                activeScanner?.stopScan(bleScanCallback)
            }
        } catch (_: Exception) {
        }
    }

    private fun startWatchdogTicker() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            while (isActive) {
                delay(1000L)
                val target = currentTarget ?: continue
                val current = app.monitoringStateHolder.state.value

                // Verify Bluetooth & permissions haven't failed silently
                if (!BlePermissionHelper.hasScanPermissions(this@BleMonitorService)) {
                    if (current.status != MonitoringStatus.ERROR_PERMISSIONS_MISSING) {
                        handleMonitoringInterrupt(
                            status = MonitoringStatus.ERROR_PERMISSIONS_MISSING,
                            detail = "Required Bluetooth or Location permission was denied."
                        )
                    }
                    continue
                }
                if (!BlePermissionHelper.isBluetoothEnabled(this@BleMonitorService)) {
                    if (current.status != MonitoringStatus.ERROR_BLUETOOTH_DISABLED) {
                        handleMonitoringInterrupt(
                            status = MonitoringStatus.ERROR_BLUETOOTH_DISABLED,
                            detail = "Bluetooth is turned off. Turn on Bluetooth to resume monitoring."
                        )
                    }
                    continue
                }

                if (!isBleScanning && (current.status == MonitoringStatus.AVAILABLE ||
                        current.status == MonitoringStatus.SCANNING_INITIAL ||
                        current.status == MonitoringStatus.NOT_AVAILABLE)
                ) {
                    handleMonitoringInterrupt(
                        status = MonitoringStatus.ERROR_SCAN_FAILED,
                        detail = "BLE scanning stopped unexpectedly."
                    )
                    continue
                }

                val now = System.currentTimeMillis()
                val step = MonitoringEngineEvaluator.onTick(
                    current = current,
                    nowMillis = now,
                    referenceSeenMillis = referenceSeenMillis,
                    lastSilencedMillis = lastSilencedMillis,
                    settings = currentSettings
                )
                app.monitoringStateHolder.set(step.nextState)

                step.actions.forEach { action ->
                    when (action) {
                        EngineAction.LogDeviceLost -> {
                            app.historyRepository.logEvent(
                                type = SecurityEventType.DEVICE_LOST,
                                deviceName = target.displayName,
                                deviceIdentifier = target.address,
                                details = "No BLE signal detected for ${currentSettings.detectionTimeoutSeconds}s"
                            )
                            restartBleScanWithOptimalMode(target)
                        }
                        EngineAction.TriggerAlarm -> {
                            triggerSecurityAlarm(target, isRealert = false)
                        }
                        EngineAction.TriggerRealert -> {
                            triggerSecurityAlarm(target, isRealert = true)
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    private fun processScanResult(result: ScanResult) {
        val target = currentTarget ?: return
        val parsed = BleFingerprintMatcher.fromScanResult(result)
        if (!BleFingerprintMatcher.matchesTarget(parsed, target)) return

        val now = System.currentTimeMillis()
        referenceSeenMillis = now
        val current = app.monitoringStateHolder.state.value
        val step = MonitoringEngineEvaluator.onTargetAdvertisement(
            current = current,
            rssi = parsed.rssi,
            nowMillis = now,
            settings = currentSettings
        )
        app.monitoringStateHolder.set(step.nextState)

        step.actions.forEach { action ->
            when (action) {
                EngineAction.LogDeviceDetected -> {
                    serviceScope.launch {
                        app.historyRepository.logEvent(
                            type = SecurityEventType.DEVICE_DETECTED,
                            deviceName = target.displayName,
                            deviceIdentifier = parsed.address,
                            details = "Initial BLE signal locked (${SignalStrengthBand.fromRssi(parsed.rssi).label})",
                            rssi = parsed.rssi
                        )
                    }
                    restartBleScanWithOptimalMode(target)
                }
                EngineAction.LogDeviceReconnected -> {
                    serviceScope.launch {
                        app.historyRepository.logEvent(
                            type = SecurityEventType.DEVICE_RECONNECTED,
                            deviceName = target.displayName,
                            deviceIdentifier = parsed.address,
                            details = "Motorbike BLE beacon detected again",
                            rssi = parsed.rssi
                        )
                    }
                    restartBleScanWithOptimalMode(target)
                }
                EngineAction.StopAlarmOnReconnect -> {
                    app.alarmAudioController.stopAlarm()
                    cancelAlarmNotification()
                    syncWakeLockForSession()
                }
                else -> Unit
            }
        }

        val band = SignalStrengthBand.fromRssi(parsed.rssi)
        updateMonitoringNotification(
            "PROTECTED: ${target.displayName} • ${band.label} (${parsed.rssi} dBm)",
            force = step.actions.isNotEmpty()
        )
    }

    private fun triggerSecurityAlarm(target: TargetDevice, isRealert: Boolean) {
        acquireWakeLockBrief()
        app.alarmAudioController.startAlarm(
            soundType = currentSettings.alarmSoundType,
            volumePercent = currentSettings.alarmVolumePercent,
            vibrationEnabled = currentSettings.vibrationEnabled
        )
        postUrgentAlarmNotification(target, isRealert)
        updateMonitoringNotification(
            "ALERT: ${target.displayName} OUT OF RANGE!",
            force = true
        )

        serviceScope.launch {
            app.historyRepository.logEvent(
                type = SecurityEventType.ALARM_ACTIVATED,
                deviceName = target.displayName,
                deviceIdentifier = target.address,
                details = if (isRealert) {
                    "Re-alert triggered after ${currentSettings.realertIntervalSeconds}s"
                } else {
                    "Security alarm triggered — device out of range"
                }
            )
        }
    }

    private fun silenceAlarmOnly() {
        app.alarmAudioController.stopAlarm()
        cancelAlarmNotification()
        syncWakeLockForSession()
        val now = System.currentTimeMillis()
        lastSilencedMillis = now

        val current = app.monitoringStateHolder.state.value
        val nextAlarmState = if (current.status == MonitoringStatus.NOT_AVAILABLE) {
            AlarmState.SILENCED_STILL_MISSING
        } else {
            AlarmState.IDLE
        }
        app.monitoringStateHolder.update { it.copy(alarmState = nextAlarmState) }

        val target = currentTarget
        if (target != null) {
            serviceScope.launch {
                app.historyRepository.logEvent(
                    type = SecurityEventType.ALARM_SILENCED,
                    deviceName = target.displayName,
                    deviceIdentifier = target.address,
                    details = if (nextAlarmState == AlarmState.SILENCED_STILL_MISSING) {
                        "Alarm silenced manually; monitoring continues (re-alert in ${currentSettings.realertIntervalSeconds}s)"
                    } else {
                        "Alarm silenced manually"
                    }
                )
            }
            updateMonitoringNotification(
                if (nextAlarmState == AlarmState.SILENCED_STILL_MISSING) {
                    "Silenced (still missing): ${target.displayName}"
                } else {
                    "Monitoring ${target.displayName}"
                },
                force = true
            )
        }
    }

    private fun silenceBluetoothOffAlertOnly() {
        app.alarmAudioController.stopAlarm()
        cancelBluetoothOffNotification()
        app.monitoringStateHolder.update { it.copy(isBluetoothOffAlertSounding = false) }
    }

    private fun handleMonitoringInterrupt(status: MonitoringStatus, detail: String) {
        stopBleScanOnly()
        tickerJob?.cancel()
        // Crucial anti-false-alarm rule: never leave a theft alarm ringing because phone Bluetooth dropped!
        app.alarmAudioController.stopAlarm()
        cancelAlarmNotification()
        cancelBluetoothOffNotification()

        val shouldSoundBtAlert = status == MonitoringStatus.ERROR_BLUETOOTH_DISABLED &&
            currentSettings.bluetoothOffAlertEnabled

        if (shouldSoundBtAlert) {
            acquireWakeLockBrief()
            app.alarmAudioController.startBluetoothOffAlert(
                volumePercent = currentSettings.alarmVolumePercent,
                vibrationEnabled = currentSettings.vibrationEnabled
            )
            postBluetoothOffNotification(currentTarget)
        } else {
            releaseWakeLock()
        }

        app.monitoringStateHolder.update {
            it.copy(
                status = status,
                alarmState = AlarmState.IDLE,
                currentRssi = null,
                errorDetail = detail,
                isBluetoothOffAlertSounding = shouldSoundBtAlert
            )
        }

        val target = currentTarget
        if (target != null) {
            serviceScope.launch {
                app.historyRepository.logEvent(
                    type = SecurityEventType.MONITORING_ERROR,
                    deviceName = target.displayName,
                    deviceIdentifier = target.address,
                    details = if (shouldSoundBtAlert) "$detail (Audible warning triggered)" else detail
                )
            }
        }
        updateMonitoringNotification("Monitoring paused: $detail", force = true)
    }

    private fun stopMonitoringAndShutdown(logEvent: Boolean) {
        stopBleScanOnly()
        tickerJob?.cancel()
        settingsJob?.cancel()
        app.alarmAudioController.stopAlarm()
        cancelAlarmNotification()
        cancelBluetoothOffNotification()
        releaseWakeLock()

        val target = currentTarget
        serviceScope.launch {
            app.preferencesRepository.setMonitoringDesired(false)
            if (logEvent && target != null) {
                app.historyRepository.logEvent(
                    type = SecurityEventType.MONITORING_STOPPED,
                    deviceName = target.displayName,
                    deviceIdentifier = target.address,
                    details = "Monitoring stopped by owner"
                )
            }
            app.monitoringStateHolder.set(MonitoringState(status = MonitoringStatus.STOPPED))
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun syncWakeLockForSession() {
        val status = app.monitoringStateHolder.state.value.status
        val isActiveMonitoring = status == MonitoringStatus.SCANNING_INITIAL ||
            status == MonitoringStatus.AVAILABLE ||
            status == MonitoringStatus.NOT_AVAILABLE
        val isAlarming = app.monitoringStateHolder.state.value.alarmState == AlarmState.SOUNDING
        if (isAlarming) {
            acquireWakeLockBrief()
        } else if (isActiveMonitoring && currentSettings.screenOffWakeGuard) {
            acquireWakeLockContinuous()
        } else {
            releaseWakeLock()
        }
    }

    private fun acquireWakeLockContinuous() {
        runCatching {
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(12 * 60 * 60 * 1000L) // Up to 12h parked motorbike session
            }
        }
    }

    private fun acquireWakeLockBrief() {
        runCatching {
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(5 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val status = app.monitoringStateHolder.state.value.status
        if (currentTarget != null && status != MonitoringStatus.STOPPED) {
            BackgroundWatchdogReceiver.scheduleServiceRestartCheck(applicationContext, 1200L)
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val monitorChannel = NotificationChannel(
                CHANNEL_MONITORING,
                getString(R.string.notification_channel_monitoring_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_monitoring_desc)
                setShowBadge(false)
            }

            val alarmChannel = NotificationChannel(
                CHANNEL_ALARM,
                getString(R.string.notification_channel_alarm_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.notification_channel_alarm_desc)
                enableLights(true)
                enableVibration(false) // Handled by AlarmAudioController for precise alarm pattern
                setSound(null, null)   // Handled by AlarmAudioController with USAGE_ALARM
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            notificationManager.createNotificationChannel(monitorChannel)
            notificationManager.createNotificationChannel(alarmChannel)
        }
    }

    private fun promoteToForeground(text: String, isAlert: Boolean) {
        val notification = buildMonitoringNotification(text, isAlert)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID_MONITORING,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
        } else {
            startForeground(NOTIF_ID_MONITORING, notification)
        }
    }

    private fun updateMonitoringNotification(text: String, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastNotificationUpdateMillis < 3000L) return
        lastNotificationUpdateMillis = now
        if (!BlePermissionHelper.hasNotificationPermission(this)) return
        val isAlert = app.monitoringStateHolder.state.value.status == MonitoringStatus.NOT_AVAILABLE
        notificationManager.notify(NOTIF_ID_MONITORING, buildMonitoringNotification(text, isAlert))
    }

    private fun buildMonitoringNotification(text: String, isAlert: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, BleMonitorService::class.java).apply { action = ACTION_STOP_MONITORING },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_MONITORING)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(if (isAlert) "BlueApp Security Alert" else "BlueApp Shield Active")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun postUrgentAlarmNotification(target: TargetDevice, isRealert: Boolean) {
        if (!BlePermissionHelper.hasNotificationPermission(this)) return
        val openIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val silenceIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, BleMonitorService::class.java).apply { action = ACTION_SILENCE_ALARM },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(this, CHANNEL_ALARM)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("DEVICE OUT OF RANGE!")
            .setContentText(
                if (isRealert) {
                    "Re-alert: ${target.displayName} is still missing!"
                } else {
                    "${target.displayName} signal lost! Check your motorbike immediately."
                }
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(false)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Silence Alarm", silenceIntent)
            .build()

        notificationManager.notify(NOTIF_ID_ALARM, notif)
    }

    private fun cancelAlarmNotification() {
        notificationManager.cancel(NOTIF_ID_ALARM)
    }

    private fun postBluetoothOffNotification(target: TargetDevice?) {
        if (!BlePermissionHelper.hasNotificationPermission(this)) return
        val enableBtIntent = PendingIntent.getActivity(
            this,
            4,
            Intent(this, MainActivity::class.java).apply {
                putExtra(EXTRA_REQUEST_BLUETOOTH_ENABLE, true)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val silenceBtIntent = PendingIntent.getService(
            this,
            5,
            Intent(this, BleMonitorService::class.java).apply { action = ACTION_SILENCE_BT_ALERT },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val deviceLabel = target?.displayName ?: "your motorbike"
        val notif = NotificationCompat.Builder(this, CHANNEL_ALARM)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("BLUETOOTH TURNED OFF — SHIELD PAUSED!")
            .setContentText("Phone Bluetooth was disabled while monitoring $deviceLabel. Tap to turn Bluetooth back on.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Phone Bluetooth was turned off while protecting $deviceLabel. Android prevents apps from locking Bluetooth—tap Turn On Bluetooth immediately to resume protection."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(enableBtIntent)
            .addAction(0, "Turn On Bluetooth", enableBtIntent)
            .addAction(0, "Silence", silenceBtIntent)
            .build()

        notificationManager.notify(NOTIF_ID_BT_OFF, notif)
    }

    private fun cancelBluetoothOffNotification() {
        notificationManager.cancel(NOTIF_ID_BT_OFF)
    }

    override fun onDestroy() {
        stopBleScanOnly()
        tickerJob?.cancel()
        settingsJob?.cancel()
        app.alarmAudioController.stopAlarm()
        cancelAlarmNotification()
        cancelBluetoothOffNotification()
        releaseWakeLock()
        if (receiverRegistered) {
            runCatching { unregisterReceiver(bluetoothStateReceiver) }
            receiverRegistered = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START_MONITORING = "com.example.ble.ACTION_START_MONITORING"
        const val ACTION_STOP_MONITORING = "com.example.ble.ACTION_STOP_MONITORING"
        const val ACTION_SILENCE_ALARM = "com.example.ble.ACTION_SILENCE_ALARM"
        const val ACTION_SILENCE_BT_ALERT = "com.example.ble.ACTION_SILENCE_BT_ALERT"
        const val EXTRA_REQUEST_BLUETOOTH_ENABLE = "extra_request_bluetooth_enable"

        const val CHANNEL_MONITORING = "blueapp_monitoring_channel"
        const val CHANNEL_ALARM = "blueapp_alarm_channel"

        const val NOTIF_ID_MONITORING = 4101
        const val NOTIF_ID_ALARM = 4102
        const val NOTIF_ID_BT_OFF = 4103

        fun startMonitoring(context: Context) {
            val intent = Intent(context, BleMonitorService::class.java).apply {
                action = ACTION_START_MONITORING
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopMonitoring(context: Context) {
            val intent = Intent(context, BleMonitorService::class.java).apply {
                action = ACTION_STOP_MONITORING
            }
            context.startService(intent)
        }

        fun silenceAlarm(context: Context) {
            val intent = Intent(context, BleMonitorService::class.java).apply {
                action = ACTION_SILENCE_ALARM
            }
            context.startService(intent)
        }

        fun silenceBluetoothOffAlert(context: Context) {
            val intent = Intent(context, BleMonitorService::class.java).apply {
                action = ACTION_SILENCE_BT_ALERT
            }
            context.startService(intent)
        }
    }
}
