package com.example.ui.screens

import android.text.format.DateFormat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.ElectricMoped
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AlarmState
import com.example.model.AppSettings
import com.example.model.IdentifierReliability
import com.example.model.MonitoringState
import com.example.model.MonitoringStatus
import com.example.model.SignalStrengthBand
import com.example.model.TargetDevice
import com.example.ui.EnvironmentStatus
import com.example.ui.components.BlueAppTopBar
import com.example.ui.components.RssiSignalBars
import com.example.ui.components.SectionCard
import com.example.ui.theme.AlertRed
import com.example.ui.theme.AlertRedBright
import com.example.ui.theme.AlertRedContainer
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.SecureGreen
import com.example.ui.theme.SecureGreenBright
import com.example.ui.theme.SecureGreenContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import kotlinx.coroutines.delay
import java.util.Date

@Composable
fun DashboardScreen(
    targetDevice: TargetDevice?,
    monitoringState: MonitoringState,
    settings: AppSettings,
    environmentStatus: EnvironmentStatus,
    onNavigateToScan: () -> Unit,
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit,
    onSilenceAlarm: () -> Unit,
    onSilenceBluetoothOffAlert: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val isActiveSession = monitoringState.status != MonitoringStatus.STOPPED
    LaunchedEffect(isActiveSession, monitoringState.monitoringStartedMillis) {
        while (isActiveSession) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
        nowMillis = System.currentTimeMillis()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DeepNavy, VoidBlack)
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        BlueAppTopBar(status = monitoringState.status)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Permission / Bluetooth hardware warning banner if anything is missing
            EnvironmentReadinessBanner(
                environmentStatus = environmentStatus,
                monitoringState = monitoringState,
                onRequestPermissions = onRequestPermissions,
                onOpenBluetoothSettings = onOpenBluetoothSettings,
                onSilenceBluetoothOffAlert = onSilenceBluetoothOffAlert
            )

            if (targetDevice == null) {
                EmptyTargetHeroCard(onSelectDevice = onNavigateToScan)
            } else {
                // Hero Security Shield Card
                SecurityShieldHeroCard(
                    monitoringState = monitoringState,
                    settings = settings,
                    onSilenceAlarm = onSilenceAlarm
                )

                // Selected Motorbike Device Card
                SelectedBikeDeviceCard(
                    targetDevice = targetDevice,
                    onChangeDevice = onNavigateToScan
                )

                // Telemetry Grid (Signal Strength, Last Detected, Monitoring Duration, Alarm Status)
                TelemetryStatsGrid(
                    monitoringState = monitoringState,
                    settings = settings,
                    nowMillis = nowMillis,
                    formatTime = { millis ->
                        DateFormat.getTimeFormat(context).format(Date(millis))
                    }
                )

                // Primary Monitoring Controls
                MonitoringControlsRow(
                    monitoringState = monitoringState,
                    canStart = environmentStatus.isBleSupported &&
                        environmentStatus.hasScanPermissions &&
                        environmentStatus.isBluetoothEnabled,
                    onStartMonitoring = {
                        if (!environmentStatus.hasScanPermissions) {
                            onRequestPermissions()
                        } else if (!environmentStatus.isBluetoothEnabled) {
                            onOpenBluetoothSettings()
                        } else {
                            onStartMonitoring()
                        }
                    },
                    onStopMonitoring = onStopMonitoring,
                    onSilenceAlarm = onSilenceAlarm
                )

                // Background Activity & Battery Status Card
                BackgroundActivityStatusCard(
                    monitoringState = monitoringState,
                    settings = settings,
                    environmentStatus = environmentStatus,
                    onOpenBatterySettings = onOpenBatterySettings
                )
            }
        }
    }
}

@Composable
private fun EnvironmentReadinessBanner(
    environmentStatus: EnvironmentStatus,
    monitoringState: MonitoringState,
    onRequestPermissions: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onSilenceBluetoothOffAlert: () -> Unit
) {
    when {
        !environmentStatus.isBleSupported -> {
            AlertInfoBanner(
                title = "BLE Hardware Unsupported",
                message = "This device lacks Bluetooth Low Energy scanning support required for BlueApp.",
                color = AlertRed,
                containerColor = AlertRedContainer,
                actionLabel = null,
                onAction = {}
            )
        }
        !environmentStatus.hasScanPermissions -> {
            AlertInfoBanner(
                title = "Bluetooth & Location Permissions Needed",
                message = "BlueApp requires Nearby Devices & Location permissions to passively detect BLE motorbike beacons.",
                color = WarningAmber,
                containerColor = WarningAmberContainer,
                actionLabel = "Grant Permissions",
                onAction = onRequestPermissions
            )
        }
        !environmentStatus.isBluetoothEnabled ||
            monitoringState.status == MonitoringStatus.ERROR_BLUETOOTH_DISABLED -> {
            AlertInfoBanner(
                title = "Bluetooth Disabled — Monitoring Paused",
                message = "Phone Bluetooth is off. Android prevents apps from locking Bluetooth on, so BlueApp pauses theft alarms and triggers a warning alert until you re-enable Bluetooth.",
                color = WarningAmber,
                containerColor = WarningAmberContainer,
                actionLabel = "Enable Bluetooth",
                onAction = onOpenBluetoothSettings,
                secondaryActionLabel = if (monitoringState.isBluetoothOffAlertSounding) "Silence Alert" else null,
                onSecondaryAction = onSilenceBluetoothOffAlert
            )
        }
        monitoringState.status == MonitoringStatus.ERROR_SCAN_FAILED ||
            monitoringState.status == MonitoringStatus.ERROR_PERMISSIONS_MISSING -> {
            AlertInfoBanner(
                title = "Monitoring Error",
                message = monitoringState.errorDetail ?: "BLE scanning was interrupted.",
                color = WarningAmber,
                containerColor = WarningAmberContainer,
                actionLabel = "Fix Permissions",
                onAction = onRequestPermissions
            )
        }
        !environmentStatus.isLocationServiceEnabled -> {
            AlertInfoBanner(
                title = "System Location Toggle is Off",
                message = "On many Android devices, BLE beacons will not appear unless Location Services are enabled.",
                color = ElectricCyan,
                containerColor = NavySurfaceElevated,
                actionLabel = null,
                onAction = {}
            )
        }
    }
}

@Composable
private fun AlertInfoBanner(
    title: String,
    message: String,
    color: Color,
    containerColor: Color,
    actionLabel: String?,
    onAction: () -> Unit,
    secondaryActionLabel: String? = null,
    onSecondaryAction: () -> Unit = {}
) {
    SectionCard(borderColor = color.copy(alpha = 0.65f), containerColor = containerColor) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = color
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary.copy(alpha = 0.9f)
            )
            if (actionLabel != null || secondaryActionLabel != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (actionLabel != null) {
                        OutlinedButton(
                            onClick = onAction,
                            border = BorderStroke(1.dp, color),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("banner_action_button")
                        ) {
                            Text(text = actionLabel, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (secondaryActionLabel != null) {
                        OutlinedButton(
                            onClick = onSecondaryAction,
                            border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.8f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertRedBright),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("banner_secondary_action_button")
                        ) {
                            Text(text = secondaryActionLabel, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyTargetHeroCard(onSelectDevice: () -> Unit) {
    SectionCard(borderColor = ElectricBlue.copy(alpha = 0.45f), containerColor = NavySurface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(14.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_moto_security_hero_1797190739394),
                    contentDescription = stringResource(R.string.cd_moto_hero),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, VoidBlack.copy(alpha = 0.85f))
                            )
                        )
                )
                Text(
                    text = "NO MOTORBIKE BEACON LINKED",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Protect Your Electric Motorbike",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Scan for a BLE beacon or ESP32 transmitter mounted on your motorbike. BlueApp monitors its passive Bluetooth signal continuously—no pairing required.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = onSelectDevice,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricBlue,
                    contentColor = TextPrimary
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("select_device_button")
            ) {
                Icon(imageVector = Icons.Filled.BluetoothSearching, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "SCAN & SELECT BIKE DEVICE",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun SecurityShieldHeroCard(
    monitoringState: MonitoringState,
    settings: AppSettings,
    onSilenceAlarm: () -> Unit
) {
    val accentColor by animateColorAsState(
        targetValue = when (monitoringState.status) {
            MonitoringStatus.AVAILABLE -> SecureGreen
            MonitoringStatus.NOT_AVAILABLE -> AlertRed
            MonitoringStatus.SCANNING_INITIAL -> ElectricCyan
            MonitoringStatus.ERROR_BLUETOOTH_DISABLED,
            MonitoringStatus.ERROR_PERMISSIONS_MISSING,
            MonitoringStatus.ERROR_SCAN_FAILED,
            MonitoringStatus.ERROR_BLE_UNSUPPORTED -> WarningAmber
            MonitoringStatus.STOPPED -> ElectricBlue
        },
        label = "shieldAccent"
    )

    val cardBg = when (monitoringState.status) {
        MonitoringStatus.AVAILABLE -> SecureGreenContainer.copy(alpha = 0.45f)
        MonitoringStatus.NOT_AVAILABLE -> AlertRedContainer.copy(alpha = 0.72f)
        MonitoringStatus.ERROR_BLUETOOTH_DISABLED,
        MonitoringStatus.ERROR_PERMISSIONS_MISSING,
        MonitoringStatus.ERROR_SCAN_FAILED,
        MonitoringStatus.ERROR_BLE_UNSUPPORTED -> WarningAmberContainer.copy(alpha = 0.55f)
        else -> NavySurface
    }

    val infiniteTransition = rememberInfiniteTransition(label = "radarPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (monitoringState.status == MonitoringStatus.NOT_AVAILABLE) 900 else 2200,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseFactor"
    )

    val statusTitle = when (monitoringState.status) {
        MonitoringStatus.AVAILABLE -> "AVAILABLE"
        MonitoringStatus.NOT_AVAILABLE -> "NOT AVAILABLE"
        MonitoringStatus.SCANNING_INITIAL -> "SCANNING..."
        MonitoringStatus.ERROR_BLUETOOTH_DISABLED -> "BLUETOOTH OFF"
        MonitoringStatus.ERROR_PERMISSIONS_MISSING -> "PERMISSION NEEDED"
        MonitoringStatus.ERROR_SCAN_FAILED -> "SCAN INTERRUPTED"
        MonitoringStatus.ERROR_BLE_UNSUPPORTED -> "BLE UNSUPPORTED"
        MonitoringStatus.STOPPED -> "MONITORING STOPPED"
    }

    val statusSubtitle = when (monitoringState.status) {
        MonitoringStatus.AVAILABLE ->
            "Motorbike BLE beacon detected within range"
        MonitoringStatus.NOT_AVAILABLE ->
            "DEVICE OUT OF RANGE! Signal lost beyond ${settings.detectionTimeoutSeconds}s timeout"
        MonitoringStatus.SCANNING_INITIAL ->
            "Listening passively for your motorbike beacon..."
        MonitoringStatus.ERROR_BLUETOOTH_DISABLED,
        MonitoringStatus.ERROR_PERMISSIONS_MISSING,
        MonitoringStatus.ERROR_SCAN_FAILED,
        MonitoringStatus.ERROR_BLE_UNSUPPORTED ->
            monitoringState.errorDetail ?: "Monitoring paused due to system error"
        MonitoringStatus.STOPPED ->
            "Tap Start Monitoring before leaving your motorbike"
    }

    val shieldIcon = when (monitoringState.status) {
        MonitoringStatus.AVAILABLE -> Icons.Filled.VerifiedUser
        MonitoringStatus.NOT_AVAILABLE -> Icons.Filled.GppBad
        MonitoringStatus.SCANNING_INITIAL -> Icons.Filled.BluetoothSearching
        MonitoringStatus.ERROR_BLUETOOTH_DISABLED -> Icons.Filled.BluetoothDisabled
        MonitoringStatus.ERROR_PERMISSIONS_MISSING,
        MonitoringStatus.ERROR_SCAN_FAILED,
        MonitoringStatus.ERROR_BLE_UNSUPPORTED -> Icons.Filled.GppMaybe
        MonitoringStatus.STOPPED -> Icons.Filled.Shield
    }

    SectionCard(
        borderColor = accentColor.copy(alpha = 0.65f),
        containerColor = cardBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(164.dp),
                contentAlignment = Alignment.Center
            ) {
                val shouldAnimate = monitoringState.status != MonitoringStatus.STOPPED
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val baseRadius = size.minDimension * 0.30f
                    val maxRadius = size.minDimension * 0.49f

                    drawCircle(
                        color = accentColor.copy(alpha = 0.14f),
                        radius = baseRadius,
                        center = center
                    )

                    if (shouldAnimate) {
                        val r1 = baseRadius + (maxRadius - baseRadius) * pulse
                        val a1 = (1f - pulse) * 0.55f
                        drawCircle(
                            color = accentColor.copy(alpha = a1),
                            radius = r1,
                            center = center,
                            style = Stroke(width = 3.dp.toPx())
                        )

                        val p2 = (pulse + 0.5f) % 1f
                        val r2 = baseRadius + (maxRadius - baseRadius) * p2
                        val a2 = (1f - p2) * 0.35f
                        drawCircle(
                            color = accentColor.copy(alpha = a2),
                            radius = r2,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    } else {
                        drawCircle(
                            color = accentColor.copy(alpha = 0.35f),
                            radius = baseRadius + 10.dp.toPx(),
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(VoidBlack.copy(alpha = 0.72f))
                        .border(2.dp, accentColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = shieldIcon,
                        contentDescription = stringResource(R.string.cd_security_shield),
                        tint = accentColor,
                        modifier = Modifier.size(48.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = statusTitle,
                style = MaterialTheme.typography.displaySmall,
                color = if (monitoringState.status == MonitoringStatus.NOT_AVAILABLE) {
                    AlertRedBright
                } else if (monitoringState.status == MonitoringStatus.AVAILABLE) {
                    SecureGreenBright
                } else {
                    accentColor
                },
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("dashboard_status_title")
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = statusSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = if (monitoringState.status == MonitoringStatus.NOT_AVAILABLE) {
                    TextPrimary
                } else {
                    TextSecondary
                },
                textAlign = TextAlign.Center
            )

            if (monitoringState.alarmState == AlarmState.SOUNDING) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onSilenceAlarm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AlertRed,
                        contentColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("hero_silence_alarm_button")
                ) {
                    Icon(imageVector = Icons.Filled.VolumeOff, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("SILENCE ALARM", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SelectedBikeDeviceCard(
    targetDevice: TargetDevice,
    onChangeDevice: () -> Unit
) {
    SectionCard(borderColor = NavyOutline, containerColor = NavySurface) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ElectricBlue.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ElectricMoped,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PROTECTED MOTORBIKE",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                        Text(
                            text = targetDevice.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = targetDevice.primaryIdentifierSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                TextButton(
                    onClick = onChangeDevice,
                    modifier = Modifier.testTag("change_device_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = null,
                        tint = ElectricBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Change", color = ElectricBlue)
                }
            }

            if (targetDevice.reliability == IdentifierReliability.LOW_RANDOM_RISK) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = WarningAmberContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, WarningAmber.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                ) {
                    Text(
                        text = "Reliability Warning: ${targetDevice.reliabilityReason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = WarningAmber,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryStatsGrid(
    monitoringState: MonitoringState,
    settings: AppSettings,
    nowMillis: Long,
    formatTime: (Long) -> String
) {
    val signalBand = SignalStrengthBand.fromRssi(monitoringState.currentRssi)
    val signalValue = if (monitoringState.currentRssi != null) {
        "${signalBand.label} (${monitoringState.currentRssi} dBm)"
    } else {
        "No Signal"
    }

    val lastDetectedValue = monitoringState.lastDetectedMillis?.let { ts ->
        val agoSec = ((nowMillis - ts).coerceAtLeast(0L)) / 1000L
        if (agoSec < 60) "${formatTime(ts)} (${agoSec}s ago)" else formatTime(ts)
    } ?: "Not yet seen"

    val durationText = if (monitoringState.monitoringStartedMillis != null &&
        monitoringState.status != MonitoringStatus.STOPPED
    ) {
        formatDuration((nowMillis - monitoringState.monitoringStartedMillis).coerceAtLeast(0L))
    } else {
        "00:00:00"
    }

    val alarmText = when (monitoringState.alarmState) {
        AlarmState.SOUNDING -> "ALARM SOUNDING!"
        AlarmState.SILENCED_STILL_MISSING -> "Silenced (Re-alert ${settings.realertIntervalSeconds}s)"
        AlarmState.IDLE -> if (monitoringState.status == MonitoringStatus.STOPPED) "Disarmed" else "Armed & Ready"
    }
    val alarmColor = when (monitoringState.alarmState) {
        AlarmState.SOUNDING -> AlertRedBright
        AlarmState.SILENCED_STILL_MISSING -> WarningAmber
        AlarmState.IDLE -> if (monitoringState.status == MonitoringStatus.AVAILABLE) SecureGreen else TextSecondary
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryTile(
                title = "Signal Strength",
                value = signalValue,
                subtitle = "Approximate RF indicator",
                icon = Icons.Filled.SignalCellularAlt,
                accent = if (monitoringState.currentRssi != null) ElectricCyan else TextTertiary,
                trailing = {
                    RssiSignalBars(
                        rssi = monitoringState.currentRssi,
                        activeColor = if (monitoringState.status == MonitoringStatus.AVAILABLE) SecureGreen else ElectricCyan
                    )
                },
                modifier = Modifier.weight(1f)
            )
            TelemetryTile(
                title = "Last Detected",
                value = lastDetectedValue,
                subtitle = "Timeout: ${settings.detectionTimeoutSeconds}s",
                icon = Icons.Filled.Security,
                accent = ElectricBlue,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryTile(
                title = "Monitoring Time",
                value = durationText,
                subtitle = if (monitoringState.status == MonitoringStatus.STOPPED) "Session idle" else "Foreground active",
                icon = Icons.Filled.Timer,
                accent = ElectricCyan,
                modifier = Modifier.weight(1f)
            )
            TelemetryTile(
                title = "Alarm Status",
                value = alarmText,
                subtitle = if (settings.vibrationEnabled) "Siren + Vibration" else "Audio Siren Only",
                icon = Icons.Filled.NotificationsActive,
                accent = alarmColor,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TelemetryTile(
    title: String,
    value: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    SectionCard(
        modifier = modifier,
        borderColor = NavyOutline,
        containerColor = NavySurface
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
                trailing?.invoke()
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MonitoringControlsRow(
    monitoringState: MonitoringState,
    canStart: Boolean,
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit,
    onSilenceAlarm: () -> Unit
) {
    val isRunning = monitoringState.status != MonitoringStatus.STOPPED
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onStartMonitoring,
                enabled = !isRunning || monitoringState.status == MonitoringStatus.ERROR_BLUETOOTH_DISABLED ||
                    monitoringState.status == MonitoringStatus.ERROR_PERMISSIONS_MISSING ||
                    monitoringState.status == MonitoringStatus.ERROR_SCAN_FAILED,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (canStart) ElectricBlue else WarningAmber,
                    contentColor = if (canStart) TextPrimary else VoidBlack,
                    disabledContainerColor = NavySurfaceElevated,
                    disabledContentColor = TextTertiary
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("start_monitoring_button")
            ) {
                Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "START MONITORING",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = onStopMonitoring,
                enabled = isRunning,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = AlertRedBright,
                    disabledContentColor = TextTertiary
                ),
                border = BorderStroke(
                    1.dp,
                    if (isRunning) AlertRed.copy(alpha = 0.7f) else NavyOutline
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("stop_monitoring_button")
            ) {
                Icon(imageVector = Icons.Filled.Stop, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "STOP MONITORING",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (monitoringState.alarmState == AlarmState.SOUNDING) {
            Button(
                onClick = onSilenceAlarm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AlertRed,
                    contentColor = TextPrimary
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("silence_alarm_button")
            ) {
                Icon(imageVector = Icons.Filled.VolumeOff, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("SILENCE ALARM", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun BackgroundActivityStatusCard(
    monitoringState: MonitoringState,
    settings: AppSettings,
    environmentStatus: EnvironmentStatus,
    onOpenBatterySettings: () -> Unit
) {
    val isBackgroundActive = monitoringState.status == MonitoringStatus.AVAILABLE ||
        monitoringState.status == MonitoringStatus.SCANNING_INITIAL ||
        monitoringState.status == MonitoringStatus.NOT_AVAILABLE
    val unrestricted = environmentStatus.isIgnoringBatteryOptimizations

    val accent = when {
        !unrestricted -> WarningAmber
        isBackgroundActive -> SecureGreen
        else -> ElectricCyan
    }

    SectionCard(
        borderColor = accent.copy(alpha = 0.45f),
        containerColor = NavySurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (unrestricted) Icons.Filled.Layers else Icons.Filled.BatteryChargingFull,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (isBackgroundActive) {
                                "Background Protection Active"
                            } else {
                                "Background Activity Readiness"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = buildString {
                                append(if (unrestricted) "Battery: Unrestricted" else "Battery: Restricted")
                                append(" • ")
                                append(if (settings.screenOffWakeGuard) "Wake Guard On" else "Wake Guard Off")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = accent
                        )
                    }
                }
            }

            Text(
                text = if (isBackgroundActive) {
                    "Foreground service stays active when BlueApp is minimized, switched away, or the screen is locked."
                } else {
                    "Once armed, BlueApp runs as a persistent background service even while minimized or screen-locked."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            if (!unrestricted) {
                OutlinedButton(
                    onClick = onOpenBatterySettings,
                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = WarningAmber),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_allow_background_button")
                ) {
                    Text(
                        text = "Allow Unrestricted Background Activity",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

private fun formatDuration(millis: Long): String {
    val totalSeconds = millis / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return "%02d:%02d:%02d".format(hours, minutes, seconds)
}
