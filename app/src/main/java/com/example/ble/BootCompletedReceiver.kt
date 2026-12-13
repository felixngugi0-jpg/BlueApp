package com.example.ble

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.BlueAppApplication
import com.example.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as? BlueAppApplication ?: run {
            pendingResult.finish()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = app.preferencesRepository.getSettingsOnce()
                val target = app.preferencesRepository.getTargetDeviceOnce()
                if (!settings.autoStartMonitoringOnBoot || target == null) {
                    return@launch
                }

                // Android 14+ restricts launching connectedDevice FGS directly from BOOT_COMPLETED.
                // Attempt where permitted, and gracefully post a one-tap arm prompt if restricted.
                val canAttemptDirectStart = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                if (canAttemptDirectStart &&
                    BlePermissionHelper.hasScanPermissions(context) &&
                    BlePermissionHelper.isBluetoothEnabled(context)
                ) {
                    runCatching {
                        BleMonitorService.startMonitoring(context)
                    }.onFailure {
                        postResumePromptNotification(context, target.displayName)
                    }
                } else {
                    postResumePromptNotification(context, target.displayName)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postResumePromptNotification(context: Context, deviceName: String) {
        if (!BlePermissionHelper.hasNotificationPermission(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                BleMonitorService.CHANNEL_MONITORING,
                "Bike Security Monitoring",
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(channel)
        }
        val openIntent = PendingIntent.getActivity(
            context,
            99,
            Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_AUTO_ARM_PROMPT, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, BleMonitorService.CHANNEL_MONITORING)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Tap to arm BlueApp protection")
            .setContentText("Device rebooted. Tap to resume monitoring $deviceName.")
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        nm.notify(4109, notification)
    }

    companion object {
        const val EXTRA_AUTO_ARM_PROMPT = "extra_auto_arm_prompt"
    }
}
