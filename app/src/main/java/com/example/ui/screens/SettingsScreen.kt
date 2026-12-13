package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AlarmSoundType
import com.example.model.AppSettings
import com.example.ui.components.SectionCard
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavyOutlineSubtle
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.SecureGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.WarningAmber
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    isIgnoringBatteryOptimizations: Boolean,
    onUpdateTimeout: (Int) -> Unit,
    onUpdateRealert: (Int) -> Unit,
    onUpdateVolume: (Int) -> Unit,
    onUpdateSoundType: (AlarmSoundType) -> Unit,
    onUpdateVibration: (Boolean) -> Unit,
    onUpdateAutoStop: (Boolean) -> Unit,
    onUpdateAutoStartBoot: (Boolean) -> Unit,
    onUpdateScreenOffWakeGuard: (Boolean) -> Unit,
    onUpdateAutoArmInBackground: (Boolean) -> Unit,
    onUpdateBluetoothOffAlert: (Boolean) -> Unit,
    onPreviewSound: () -> Unit,
    onStopPreview: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    DisposableEffect(Unit) {
        onDispose { onStopPreview() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = listOf(DeepNavy, VoidBlack)))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text(
                text = "Security Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = "Tune detection speed, alarm siren, and background reliability",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        // 1. Monitoring Timers
        SectionCard(borderColor = NavyOutline, containerColor = NavySurface) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SectionHeader(icon = Icons.Filled.Timer, title = "Detection & Re-Alert Timers")

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Detection Timeout",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "${settings.detectionTimeoutSeconds} sec",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan
                        )
                    }
                    Text(
                        text = "Time without BLE signal before triggering alarm (default 10s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Slider(
                        value = settings.detectionTimeoutSeconds.toFloat(),
                        onValueChange = { onUpdateTimeout(it.roundToInt()) },
                        valueRange = 3f..60f,
                        colors = SliderDefaults.colors(
                            thumbColor = ElectricCyan,
                            activeTrackColor = ElectricBlue,
                            inactiveTrackColor = NavySurfaceElevated
                        ),
                        modifier = Modifier.testTag("timeout_slider")
                    )
                }

                HorizontalDivider(color = NavyOutlineSubtle)

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Re-Alert Interval",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "${settings.realertIntervalSeconds} sec",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan
                        )
                    }
                    Text(
                        text = "Re-triggers alarm if silenced while motorbike remains out of range",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Slider(
                        value = settings.realertIntervalSeconds.toFloat(),
                        onValueChange = { onUpdateRealert(it.roundToInt()) },
                        valueRange = 10f..180f,
                        colors = SliderDefaults.colors(
                            thumbColor = ElectricCyan,
                            activeTrackColor = ElectricBlue,
                            inactiveTrackColor = NavySurfaceElevated
                        ),
                        modifier = Modifier.testTag("realert_slider")
                    )
                }
            }
        }

        // 2. Alarm Audio & Vibration
        SectionCard(borderColor = NavyOutline, containerColor = NavySurface) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(icon = Icons.Filled.VolumeUp, title = "Alarm Siren & Volume")
                    OutlinedButton(
                        onClick = onPreviewSound,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("test_alarm_sound_button")
                    ) {
                        Text("Test Sound", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Alarm Volume",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "${settings.alarmVolumePercent}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan
                        )
                    }
                    Slider(
                        value = settings.alarmVolumePercent.toFloat(),
                        onValueChange = { onUpdateVolume(it.roundToInt()) },
                        valueRange = 10f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = ElectricCyan,
                            activeTrackColor = ElectricBlue,
                            inactiveTrackColor = NavySurfaceElevated
                        ),
                        modifier = Modifier.testTag("volume_slider")
                    )
                }

                HorizontalDivider(color = NavyOutlineSubtle)

                Text(
                    text = "Alarm Sound Profile",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )

                AlarmSoundType.entries.forEach { sound ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onUpdateSoundType(sound) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.alarmSoundType == sound,
                            onClick = { onUpdateSoundType(sound) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = ElectricCyan,
                                unselectedColor = TextTertiary
                            )
                        )
                        Spacer(Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sound.displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = sound.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                HorizontalDivider(color = NavyOutlineSubtle)

                SettingsSwitchRow(
                    icon = Icons.Filled.Vibration,
                    title = "Vibration Alert",
                    subtitle = "Vibrate phone continuously with the security alarm",
                    checked = settings.vibrationEnabled,
                    onCheckedChange = onUpdateVibration,
                    tag = "vibration_switch"
                )
            }
        }

        // 3. Automation Behavior
        SectionCard(borderColor = NavyOutline, containerColor = NavySurface) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionHeader(icon = Icons.Filled.NotificationsActive, title = "Alarm & Startup Behavior")

                SettingsSwitchRow(
                    icon = Icons.Filled.Bluetooth,
                    title = "Auto-Stop Alarm on Reconnect",
                    subtitle = "Automatically silence the alarm when your motorbike BLE signal returns",
                    checked = settings.autoStopAlarmOnReconnect,
                    onCheckedChange = onUpdateAutoStop,
                    tag = "auto_stop_switch"
                )

                HorizontalDivider(color = NavyOutlineSubtle)

                SettingsSwitchRow(
                    icon = Icons.Filled.PowerSettingsNew,
                    title = "Auto-Start Monitoring on Boot",
                    subtitle = "Automatically arm monitoring after phone restart where Android permits (Android 14+ posts a one-tap resume alert)",
                    checked = settings.autoStartMonitoringOnBoot,
                    onCheckedChange = onUpdateAutoStartBoot,
                    tag = "auto_start_boot_switch"
                )

                HorizontalDivider(color = NavyOutlineSubtle)

                SettingsSwitchRow(
                    icon = Icons.Filled.LockClock,
                    title = "Screen-Off Wake Guard",
                    subtitle = "Keeps timeout timer accurate while screen is locked so theft detection triggers without Doze delay",
                    checked = settings.screenOffWakeGuard,
                    onCheckedChange = onUpdateScreenOffWakeGuard,
                    tag = "wake_guard_switch"
                )

                HorizontalDivider(color = NavyOutlineSubtle)

                SettingsSwitchRow(
                    icon = Icons.Filled.Layers,
                    title = "Auto-Arm When Minimized",
                    subtitle = "Automatically start background BLE monitoring if you switch apps or lock screen with a bike selected",
                    checked = settings.autoArmInBackground,
                    onCheckedChange = onUpdateAutoArmInBackground,
                    tag = "auto_arm_background_switch"
                )

                HorizontalDivider(color = NavyOutlineSubtle)

                SettingsSwitchRow(
                    icon = Icons.Filled.BluetoothDisabled,
                    title = "Alert & Sound When Bluetooth Goes Off",
                    subtitle = "Plays an urgent warning chime and notification if Bluetooth is disabled while armed (Android does not permit apps to block turning off Bluetooth)",
                    checked = settings.bluetoothOffAlertEnabled,
                    onCheckedChange = onUpdateBluetoothOffAlert,
                    tag = "bluetooth_off_alert_switch"
                )
            }
        }

        // 4. Manufacturer Battery Restrictions & Hardware Guidance
        SectionCard(
            borderColor = if (isIgnoringBatteryOptimizations) SecureGreen.copy(alpha = 0.5f) else WarningAmber.copy(alpha = 0.5f),
            containerColor = NavySurface
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(
                    icon = Icons.Filled.BatterySaver,
                    title = if (isIgnoringBatteryOptimizations) {
                        "Background Battery: Unrestricted"
                    } else {
                        "Background & Battery Optimization Guide"
                    },
                    tint = if (isIgnoringBatteryOptimizations) SecureGreen else WarningAmber
                )
                Text(
                    text = if (isIgnoringBatteryOptimizations) {
                        "BlueApp is set to Unrestricted battery usage and can run continuously in the background."
                    } else {
                        "Android manufacturers aggressively kill background Bluetooth scanners when the screen is off. Set BlueApp to Unrestricted:"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Text(
                    text = "• Samsung (One UI): Settings > Apps > BlueApp > Battery > select \"Unrestricted\".\n" +
                        "• Xiaomi / Redmi (MIUI / HyperOS): Enable \"Autostart\" and set Battery Saver to \"No restrictions\".\n" +
                        "• Oppo / Realme / OnePlus: Enable \"Allow background activity\" and lock BlueApp in Recents.\n" +
                        "• Huawei (EMUI): App Launch > Disable automatic management and enable Run in background.\n" +
                        "• Google Pixel / Stock Android: App Battery Usage > Allow background usage -> \"Unrestricted\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )

                OutlinedButton(
                    onClick = onOpenBatterySettings,
                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = WarningAmber),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_battery_settings_button")
                ) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open Battery Optimization Settings")
                }
            }
        }

        // 5. Electric Motorbike BLE Beacon Best Practices
        SectionCard(borderColor = SecureGreen.copy(alpha = 0.4f), containerColor = NavySurface) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Recommended Motorbike Hardware",
                    style = MaterialTheme.typography.titleSmall,
                    color = SecureGreen
                )
                Text(
                    text = "For dependable electric motorbike security, install a dedicated BLE beacon or an ESP32 BLE transmitter wired to your bike's auxiliary 12V/USB rail. Consumer phones and watches frequently rotate their Bluetooth MAC addresses, which can trigger false out-of-range alarms.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    tint: androidx.compose.ui.graphics.Color = ElectricCyan
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = VoidBlack,
                checkedTrackColor = ElectricCyan,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = NavySurfaceElevated
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}
