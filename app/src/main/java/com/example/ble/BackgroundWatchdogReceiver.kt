package com.example.ble

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.example.BlueAppApplication
import com.example.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BackgroundWatchdogReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RESTART_MONITORING) return

        val pendingResult = goAsync()
        val app = context.applicationContext as? BlueAppApplication ?: run {
            pendingResult.finish()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val monitoringDesired = app.preferencesRepository.isMonitoringDesiredOnce()
                val target = app.preferencesRepository.getTargetDeviceOnce()
                if (!monitoringDesired || target == null) {
                    return@launch
                }

                if (!BlePermissionHelper.hasScanPermissions(context) ||
                    !BlePermissionHelper.isBluetoothEnabled(context)
                ) {
                    postInterruptedNotification(
                        context,
                        "Permissions or Bluetooth unavailable. Tap to restore BlueApp protection."
                    )
                    return@launch
                }

                runCatching {
                    BleMonitorService.startMonitoring(context)
                }.onFailure {
                    postInterruptedNotification(
                        context,
                        "BlueApp was closed from Recents. Tap to resume monitoring ${target.displayName}."
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postInterruptedNotification(context: Context, message: String) {
        if (!BlePermissionHelper.hasNotificationPermission(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                BleMonitorService.CHANNEL_ALARM,
                "Anti-Theft Security Alerts",
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(channel)
        }
        val openIntent = PendingIntent.getActivity(
            context,
            42,
            Intent(context, MainActivity::class.java).apply {
                putExtra(BootCompletedReceiver.EXTRA_AUTO_ARM_PROMPT, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, BleMonitorService.CHANNEL_ALARM)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("BlueApp Background Protection Paused")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        nm.notify(4110, notification)
    }

    companion object {
        const val ACTION_RESTART_MONITORING = "com.example.ble.ACTION_RESTART_MONITORING"

        fun scheduleServiceRestartCheck(context: Context, delayMs: Long = 1200L) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, BackgroundWatchdogReceiver::class.java).apply {
                action = ACTION_RESTART_MONITORING
            }
            val pi = PendingIntent.getBroadcast(
                context,
                4111,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val triggerAt = SystemClock.elapsedRealtime() + delayMs
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
            } else {
                alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
            }
        }

        fun cancelScheduledRestart(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, BackgroundWatchdogReceiver::class.java).apply {
                action = ACTION_RESTART_MONITORING
            }
            val pi = PendingIntent.getBroadcast(
                context,
                4111,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            ) ?: return
            alarmManager.cancel(pi)
        }
    }
}
