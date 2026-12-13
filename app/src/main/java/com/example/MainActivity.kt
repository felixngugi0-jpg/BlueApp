package com.example

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.BluetoothSearching
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ble.BleMonitorService
import com.example.ble.BlePermissionHelper
import com.example.ble.BootCompletedReceiver
import com.example.model.AlarmState
import com.example.ui.BlueAppViewModel
import com.example.ui.components.UrgentOutOfRangeAlertDialog
import com.example.ui.navigation.DashboardRoute
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.ScanDevicesRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeviceDiscoveryScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.BlueAppTheme
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NavySurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack

class MainActivity : ComponentActivity() {
    private var btEnableRequestCounter by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val launchedFromBootPrompt = intent?.getBooleanExtra(
            BootCompletedReceiver.EXTRA_AUTO_ARM_PROMPT,
            false
        ) == true
        if (intent?.getBooleanExtra(BleMonitorService.EXTRA_REQUEST_BLUETOOTH_ENABLE, false) == true) {
            btEnableRequestCounter++
        }

        setContent {
            BlueAppTheme {
                BlueAppRoot(
                    launchedFromBootPrompt = launchedFromBootPrompt,
                    btEnableRequestCounter = btEnableRequestCounter
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(BleMonitorService.EXTRA_REQUEST_BLUETOOTH_ENABLE, false)) {
            btEnableRequestCounter++
        }
    }
}

private data class NavTabItem<T : Any>(
    val route: T,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun BlueAppRoot(
    launchedFromBootPrompt: Boolean = false,
    btEnableRequestCounter: Int = 0,
    viewModel: BlueAppViewModel = viewModel()
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val targetDevice by viewModel.targetDevice.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val monitoringState by viewModel.monitoringState.collectAsStateWithLifecycle()
    val discoveredDevices by viewModel.discoveredDevices.collectAsStateWithLifecycle()
    val discoveryScanState by viewModel.discoveryScanState.collectAsStateWithLifecycle()
    val historyEvents by viewModel.historyEvents.collectAsStateWithLifecycle()
    val environmentStatus by viewModel.environmentStatus.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshEnvironmentStatus()
    }

    val bluetoothEnableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshEnvironmentStatus()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshEnvironmentStatus()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onAppMovedToBackground()
    }

    LaunchedEffect(launchedFromBootPrompt, targetDevice) {
        if (launchedFromBootPrompt &&
            targetDevice != null &&
            BlePermissionHelper.hasScanPermissions(context) &&
            BlePermissionHelper.isBluetoothEnabled(context)
        ) {
            viewModel.startMonitoring()
        }
    }

    val requestBlePermissions: () -> Unit = {
        permissionLauncher.launch(BlePermissionHelper.requiredPermissionsForSetup())
    }

    val openBluetoothEnable: () -> Unit = {
        runCatching {
            bluetoothEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        }.onFailure {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
        }
    }

    LaunchedEffect(btEnableRequestCounter) {
        if (btEnableRequestCounter > 0 && !BlePermissionHelper.isBluetoothEnabled(context)) {
            openBluetoothEnable()
        }
    }

    val openBatterySettings: () -> Unit = {
        runCatching {
            val detailsIntent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            )
            context.startActivity(detailsIntent)
        }.onFailure {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }.onFailure {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
        }
    }

    val navItems = listOf(
        NavTabItem(
            route = DashboardRoute,
            labelRes = R.string.nav_dashboard,
            selectedIcon = Icons.Filled.Shield,
            unselectedIcon = Icons.Outlined.Shield,
            testTag = "nav_dashboard"
        ),
        NavTabItem(
            route = ScanDevicesRoute,
            labelRes = R.string.nav_scan,
            selectedIcon = Icons.Filled.BluetoothSearching,
            unselectedIcon = Icons.Outlined.BluetoothSearching,
            testTag = "nav_scan"
        ),
        NavTabItem(
            route = HistoryRoute,
            labelRes = R.string.nav_history,
            selectedIcon = Icons.Filled.History,
            unselectedIcon = Icons.Outlined.History,
            testTag = "nav_history"
        ),
        NavTabItem(
            route = SettingsRoute,
            labelRes = R.string.nav_settings,
            selectedIcon = Icons.Filled.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            testTag = "nav_settings"
        )
    )

    fun navigateToTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack)
    ) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = VoidBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = DeepNavy,
                        contentColor = TextPrimary
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricBlue.copy(alpha = 0.2f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = DeepNavy,
                        contentColor = TextPrimary,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricBlue.copy(alpha = 0.2f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = DashboardRoute,
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxSize()
                    ) {
                        composable<DashboardRoute> {
                            DashboardScreen(
                                targetDevice = targetDevice,
                                monitoringState = monitoringState,
                                settings = settings,
                                environmentStatus = environmentStatus,
                                onNavigateToScan = { navigateToTab(ScanDevicesRoute) },
                                onStartMonitoring = { viewModel.startMonitoring() },
                                onStopMonitoring = { viewModel.stopMonitoring() },
                                onSilenceAlarm = { viewModel.silenceAlarm() },
                                onSilenceBluetoothOffAlert = { viewModel.silenceBluetoothOffAlert() },
                                onRequestPermissions = requestBlePermissions,
                                onOpenBluetoothSettings = openBluetoothEnable,
                                onOpenBatterySettings = openBatterySettings
                            )
                        }

                        composable<ScanDevicesRoute> {
                            DeviceDiscoveryScreen(
                                devices = discoveredDevices,
                                scanState = discoveryScanState,
                                selectedTarget = targetDevice,
                                environmentStatus = environmentStatus,
                                onStartScan = { viewModel.startDiscovery(clearPrevious = true) },
                                onStopScan = { viewModel.stopDiscovery() },
                                onSelectDevice = { viewModel.selectTargetDevice(it) },
                                onRequestPermissions = requestBlePermissions,
                                onOpenBluetoothSettings = openBluetoothEnable,
                                onNavigateBackToDashboard = { navigateToTab(DashboardRoute) }
                            )
                        }

                        composable<HistoryRoute> {
                            HistoryScreen(
                                events = historyEvents,
                                onClearHistory = { viewModel.clearHistory() }
                            )
                        }

                        composable<SettingsRoute> {
                            SettingsScreen(
                                settings = settings,
                                isIgnoringBatteryOptimizations = environmentStatus.isIgnoringBatteryOptimizations,
                                onUpdateTimeout = { viewModel.updateDetectionTimeout(it) },
                                onUpdateRealert = { viewModel.updateRealertInterval(it) },
                                onUpdateVolume = { viewModel.updateAlarmVolume(it) },
                                onUpdateSoundType = { viewModel.updateAlarmSoundType(it) },
                                onUpdateVibration = { viewModel.updateVibrationEnabled(it) },
                                onUpdateAutoStop = { viewModel.updateAutoStopAlarm(it) },
                                onUpdateAutoStartBoot = { viewModel.updateAutoStartOnBoot(it) },
                                onUpdateScreenOffWakeGuard = { viewModel.updateScreenOffWakeGuard(it) },
                                onUpdateAutoArmInBackground = { viewModel.updateAutoArmInBackground(it) },
                                onUpdateBluetoothOffAlert = { viewModel.updateBluetoothOffAlertEnabled(it) },
                                onPreviewSound = { viewModel.previewAlarmSound() },
                                onStopPreview = { viewModel.stopSoundPreview() },
                                onOpenBatterySettings = openBatterySettings
                            )
                        }
                    }
                }
            }
        }

        if (monitoringState.alarmState == AlarmState.SOUNDING) {
            UrgentOutOfRangeAlertDialog(
                deviceName = targetDevice?.displayName ?: "Motorbike BLE Beacon",
                secondsMissing = monitoringState.secondsSinceLastSeen,
                onSilenceAlarm = { viewModel.silenceAlarm() },
                onStopMonitoring = { viewModel.stopMonitoring() }
            )
        }
    }
}
