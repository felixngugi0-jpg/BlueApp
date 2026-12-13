package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ElectricMoped
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ble.DiscoveryScanState
import com.example.model.IdentifierReliability
import com.example.model.ScannedBleDevice
import com.example.model.SignalStrengthBand
import com.example.model.TargetDevice
import com.example.ui.EnvironmentStatus
import com.example.ui.components.RssiSignalBars
import com.example.ui.components.SectionCard
import com.example.ui.theme.AlertRed
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.SecureGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer

@Composable
fun DeviceDiscoveryScreen(
    devices: List<ScannedBleDevice>,
    scanState: DiscoveryScanState,
    selectedTarget: TargetDevice?,
    environmentStatus: EnvironmentStatus,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onSelectDevice: (ScannedBleDevice) -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onNavigateBackToDashboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingSelection by remember { mutableStateOf<ScannedBleDevice?>(null) }

    LaunchedEffect(environmentStatus.hasScanPermissions, environmentStatus.isBluetoothEnabled) {
        if (environmentStatus.hasScanPermissions && environmentStatus.isBluetoothEnabled) {
            onStartScan()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onStopScan()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = listOf(DeepNavy, VoidBlack)))
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "BLE Device Scanner",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Passive advertising detection • No pairing needed",
                    style = MaterialTheme.typography.bodySmall,
                    color = ElectricCyan
                )
            }

            val isScanning = scanState is DiscoveryScanState.Scanning
            if (isScanning) {
                OutlinedButton(
                    onClick = onStopScan,
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("stop_scan_button")
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pause")
                }
            } else {
                Button(
                    onClick = {
                        if (!environmentStatus.hasScanPermissions) {
                            onRequestPermissions()
                        } else if (!environmentStatus.isBluetoothEnabled) {
                            onOpenBluetoothSettings()
                        } else {
                            onStartScan()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("rescan_devices_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Rescan")
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Scan Status Strip
        Surface(
            color = NavySurfaceElevated,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, NavyOutline, RoundedCornerShape(12.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    if (scanState is DiscoveryScanState.Scanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = ElectricCyan
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Scanning nearby BLE beacons (${devices.size} found)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    } else if (scanState is DiscoveryScanState.Error) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = WarningAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = scanState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = WarningAmber
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.BluetoothSearching,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Scan paused • ${devices.size} BLE devices listed",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (devices.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 20.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bluetooth,
                        contentDescription = null,
                        tint = ElectricBlue.copy(alpha = 0.65f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (scanState is DiscoveryScanState.Scanning) {
                            "Listening for BLE Advertisements..."
                        } else {
                            "No BLE Devices Discovered Yet"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Ensure your motorbike's BLE beacon or ESP32 transmitter is powered on and advertising. Classic-only Bluetooth devices without BLE advertising will not appear.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("device_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(devices, key = { it.address }) { device ->
                    val isCurrentlySelected = selectedTarget?.address.equals(device.address, ignoreCase = true)
                    DiscoveredDeviceCard(
                        device = device,
                        isSelected = isCurrentlySelected,
                        onClick = { pendingSelection = device }
                    )
                }
            }
        }
    }

    pendingSelection?.let { candidate ->
        ConfirmBikeSelectionDialog(
            device = candidate,
            onConfirm = {
                onSelectDevice(candidate)
                pendingSelection = null
                onNavigateBackToDashboard()
            },
            onDismiss = { pendingSelection = null }
        )
    }
}

@Composable
private fun DiscoveredDeviceCard(
    device: ScannedBleDevice,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (isSelected) SecureGreen else NavyOutline
    val bgColor = if (isSelected) SecureGreen.copy(alpha = 0.08f) else NavySurface
    val band = SignalStrengthBand.fromRssi(device.rssi)

    SectionCard(
        borderColor = borderColor,
        containerColor = bgColor,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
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
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) SecureGreen.copy(alpha = 0.2f)
                                else ElectricBlue.copy(alpha = 0.16f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.Bluetooth,
                            contentDescription = null,
                            tint = if (isSelected) SecureGreen else ElectricCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (device.name.isNullOrBlank()) TextSecondary else TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = device.address,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RssiSignalBars(rssi = device.rssi, activeColor = ElectricCyan)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${device.rssi} dBm",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = band.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiary
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val connectableLabel = when (device.isConnectable) {
                    true -> "Connectable"
                    false -> "Beacon (Non-Connectable)"
                    null -> "Connectability Unknown"
                }
                InfoPill(text = connectableLabel, color = TextSecondary, bg = NavySurfaceElevated)

                val (relText, relColor) = when (device.reliability) {
                    IdentifierReliability.HIGH -> "Stable ID" to SecureGreen
                    IdentifierReliability.MEDIUM -> "Name / MAC" to ElectricCyan
                    IdentifierReliability.LOW_RANDOM_RISK -> "Random MAC Risk" to WarningAmber
                }
                InfoPill(text = relText, color = relColor, bg = relColor.copy(alpha = 0.14f))
            }

            if (device.serviceUuids.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "UUID: ${device.serviceUuids.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun InfoPill(text: String, color: Color, bg: Color) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ConfirmBikeSelectionDialog(
    device: ScannedBleDevice,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavySurface,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        icon = {
            Icon(
                imageVector = Icons.Filled.ElectricMoped,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Set Motorbike Security Beacon?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${device.displayName} (${device.address})",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Text(
                    text = device.reliabilityReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (device.reliability == IdentifierReliability.LOW_RANDOM_RISK) {
                        WarningAmber
                    } else {
                        TextSecondary
                    }
                )
                if (device.reliability == IdentifierReliability.LOW_RANDOM_RISK) {
                    Surface(
                        color = WarningAmberContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.border(1.dp, WarningAmber.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            text = "Warning: Phones/wearables often rotate their MAC address every ~15 minutes. For reliable anti-theft protection, use a dedicated BLE beacon or ESP32 transmitter with a fixed Service UUID.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WarningAmber,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
                modifier = Modifier.testTag("confirm_select_device_button")
            ) {
                Text("Select This Device")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
