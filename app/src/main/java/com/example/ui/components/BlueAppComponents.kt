package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ElectricMoped
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.MonitoringStatus
import com.example.model.SignalStrengthBand
import com.example.ui.theme.AlertRed
import com.example.ui.theme.AlertRedBright
import com.example.ui.theme.AlertRedContainer
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.SecureGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.WarningAmber

@Composable
fun BlueAppTopBar(
    status: MonitoringStatus,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BlueAppLogoBadge(size = 40)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "BlueApp",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "MOTO BLE SECURITY",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }
        }

        val (pillColor, pillBg, pillText) = when (status) {
            MonitoringStatus.AVAILABLE -> Triple(SecureGreen, SecureGreen.copy(alpha = 0.16f), "AVAILABLE")
            MonitoringStatus.NOT_AVAILABLE -> Triple(AlertRed, AlertRed.copy(alpha = 0.22f), "OUT OF RANGE")
            MonitoringStatus.SCANNING_INITIAL -> Triple(ElectricCyan, ElectricBlue.copy(alpha = 0.18f), "SCANNING")
            MonitoringStatus.ERROR_BLUETOOTH_DISABLED,
            MonitoringStatus.ERROR_PERMISSIONS_MISSING,
            MonitoringStatus.ERROR_SCAN_FAILED,
            MonitoringStatus.ERROR_BLE_UNSUPPORTED -> Triple(WarningAmber, WarningAmber.copy(alpha = 0.18f), "ERROR")
            MonitoringStatus.STOPPED -> Triple(TextSecondary, NavySurfaceElevated, "STANDBY")
        }

        Surface(
            color = pillBg,
            shape = RoundedCornerShape(50),
            modifier = Modifier.border(1.dp, pillColor.copy(alpha = 0.55f), RoundedCornerShape(50))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(pillColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = pillText,
                    style = MaterialTheme.typography.labelSmall,
                    color = pillColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun BlueAppLogoBadge(size: Int = 40) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(ElectricBlue, Color(0xFF0B3C8C))
                )
            )
            .border(1.dp, ElectricCyan.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Shield,
            contentDescription = stringResource(R.string.cd_blueapp_logo),
            tint = VoidBlack.copy(alpha = 0.35f),
            modifier = Modifier.size((size * 0.78f).dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.ElectricMoped,
                contentDescription = null,
                tint = TextPrimary,
                modifier = Modifier.size((size * 0.44f).dp)
            )
            Icon(
                imageVector = Icons.Filled.Bluetooth,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size((size * 0.34f).dp)
            )
        }
    }
}

@Composable
fun RssiSignalBars(
    rssi: Int?,
    activeColor: Color = ElectricCyan,
    modifier: Modifier = Modifier
) {
    val band = SignalStrengthBand.fromRssi(rssi)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        val heights = listOf(6.dp, 10.dp, 14.dp, 18.dp)
        heights.forEachIndexed { index, barHeight ->
            val lit = index < band.bars
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(barHeight)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (lit) activeColor else NavyOutline.copy(alpha = 0.6f))
            )
        }
    }
}

@Composable
fun UrgentOutOfRangeAlertDialog(
    deviceName: String,
    secondsMissing: Long?,
    onSilenceAlarm: () -> Unit,
    onStopMonitoring: () -> Unit
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(AlertRedContainer, Color(0xFF1F060D))
                    )
                )
                .border(2.dp, AlertRed, RoundedCornerShape(26.dp))
                .padding(24.dp)
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = AlertRed.copy(alpha = 0.14f),
                    radius = size.minDimension * 0.55f,
                    center = Offset(size.width / 2f, size.height * 0.25f)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(AlertRed.copy(alpha = 0.2f))
                        .border(2.dp, AlertRed, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = stringResource(R.string.cd_security_shield),
                        tint = AlertRedBright,
                        modifier = Modifier.size(40.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "DEVICE OUT OF RANGE!",
                    style = MaterialTheme.typography.headlineMedium,
                    color = AlertRedBright,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = deviceName,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (secondsMissing != null) {
                        "BLE beacon signal lost for ${secondsMissing}s. Check your electric motorbike immediately."
                    } else {
                        "BLE beacon signal lost. Check your electric motorbike immediately."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = onSilenceAlarm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AlertRed,
                        contentColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("alert_dialog_silence_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.VolumeOff,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "SILENCE ALARM (KEEP MONITORING)",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onStopMonitoring,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NavyOutline),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("alert_dialog_stop_button")
                ) {
                    Text("Disarm & Stop Monitoring")
                }
            }
        }
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    borderColor: Color = NavyOutline,
    containerColor: Color = NavySurface,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        color = containerColor
    ) {
        content()
    }
}
