package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.SettingsCell
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.radio.RadioInfoLauncher
import com.example.ui.screens.BoosterScreen
import com.example.ui.screens.ConsoleScreen
import com.example.ui.screens.ModesAndTargetsScreen
import com.example.ui.screens.SpeedTestScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiveGForceApp(
    viewModel: FiveGForceViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val permissionRationale = stringResource(R.string.diag_permission_rationale)
    val codeCopiedMessage = stringResource(R.string.snackbar_code_copied)

    val phoneStateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshDiagnostics()
        if (!granted) {
            viewModel.emitSnackbar(permissionRationale)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.setForegroundActive(true)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.setForegroundActive(false)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshDiagnostics()
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Handle back press on secondary tab to return cleanly to Console
    BackHandler(enabled = uiState.currentDestination != AppDestination.CONSOLE) {
        viewModel.selectDestination(AppDestination.CONSOLE)
    }

    val copyDialCode: () -> Unit = {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(
            ClipData.newPlainText("Radio Info Code", RadioInfoLauncher.TESTING_DIAL_CODE)
        )
        viewModel.emitSnackbar(codeCopiedMessage)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedWidth = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tile_5g),
                                contentDescription = stringResource(R.string.cd_tile_icon),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = { viewModel.launchRadioInfo(context) },
                            modifier = Modifier.testTag("top_bar_launch_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = "Radio Info")
                        }
                    }
                )
            },
            bottomBar = {
                if (!isExpandedWidth) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = uiState.currentDestination == AppDestination.CONSOLE,
                            onClick = { viewModel.selectDestination(AppDestination.CONSOLE) },
                            modifier = Modifier.testTag("nav_tab_console"),
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.Sensors,
                                    contentDescription = stringResource(R.string.nav_console)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_console)) }
                        )
                        NavigationBarItem(
                            selected = uiState.currentDestination == AppDestination.SPEED_TEST,
                            onClick = { viewModel.selectDestination(AppDestination.SPEED_TEST) },
                            modifier = Modifier.testTag("nav_tab_speed_test"),
                            icon = {
                                Icon(
                                    imageVector = if (uiState.currentDestination == AppDestination.SPEED_TEST) {
                                        Icons.Rounded.Speed
                                    } else {
                                        Icons.Outlined.Speed
                                    },
                                    contentDescription = stringResource(R.string.nav_speed_test)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_speed_test)) }
                        )
                        NavigationBarItem(
                            selected = uiState.currentDestination == AppDestination.BOOSTER,
                            onClick = { viewModel.selectDestination(AppDestination.BOOSTER) },
                            modifier = Modifier.testTag("nav_tab_booster"),
                            icon = {
                                Icon(
                                    imageVector = if (uiState.currentDestination == AppDestination.BOOSTER) {
                                        Icons.Rounded.RocketLaunch
                                    } else {
                                        Icons.Outlined.RocketLaunch
                                    },
                                    contentDescription = stringResource(R.string.nav_booster)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_booster)) }
                        )
                        NavigationBarItem(
                            selected = uiState.currentDestination == AppDestination.MODES,
                            onClick = { viewModel.selectDestination(AppDestination.MODES) },
                            modifier = Modifier.testTag("nav_tab_modes"),
                            icon = {
                                Icon(
                                    imageVector = if (uiState.currentDestination == AppDestination.MODES) {
                                        Icons.Rounded.Tune
                                    } else {
                                        Icons.Outlined.Tune
                                    },
                                    contentDescription = stringResource(R.string.nav_modes)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_modes)) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpandedWidth) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NavigationRailItem(
                            selected = uiState.currentDestination == AppDestination.CONSOLE,
                            onClick = { viewModel.selectDestination(AppDestination.CONSOLE) },
                            modifier = Modifier.testTag("rail_tab_console"),
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.Sensors,
                                    contentDescription = stringResource(R.string.nav_console)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_console)) }
                        )
                        NavigationRailItem(
                            selected = uiState.currentDestination == AppDestination.SPEED_TEST,
                            onClick = { viewModel.selectDestination(AppDestination.SPEED_TEST) },
                            modifier = Modifier.testTag("rail_tab_speed_test"),
                            icon = {
                                Icon(
                                    imageVector = if (uiState.currentDestination == AppDestination.SPEED_TEST) {
                                        Icons.Rounded.Speed
                                    } else {
                                        Icons.Outlined.Speed
                                    },
                                    contentDescription = stringResource(R.string.nav_speed_test)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_speed_test)) }
                        )
                        NavigationRailItem(
                            selected = uiState.currentDestination == AppDestination.BOOSTER,
                            onClick = { viewModel.selectDestination(AppDestination.BOOSTER) },
                            modifier = Modifier.testTag("rail_tab_booster"),
                            icon = {
                                Icon(
                                    imageVector = if (uiState.currentDestination == AppDestination.BOOSTER) {
                                        Icons.Rounded.RocketLaunch
                                    } else {
                                        Icons.Outlined.RocketLaunch
                                    },
                                    contentDescription = stringResource(R.string.nav_booster)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_booster)) }
                        )
                        NavigationRailItem(
                            selected = uiState.currentDestination == AppDestination.MODES,
                            onClick = { viewModel.selectDestination(AppDestination.MODES) },
                            modifier = Modifier.testTag("rail_tab_modes"),
                            icon = {
                                Icon(
                                    imageVector = if (uiState.currentDestination == AppDestination.MODES) {
                                        Icons.Rounded.Tune
                                    } else {
                                        Icons.Outlined.Tune
                                    },
                                    contentDescription = stringResource(R.string.nav_modes)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_modes)) }
                        )
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)

                    when (uiState.currentDestination) {
                        AppDestination.CONSOLE -> ConsoleScreen(
                            uiState = uiState,
                            onLaunchRadioInfo = { viewModel.launchRadioInfo(context) },
                            onAddQuickSettingsTile = { viewModel.requestAddQuickSettingsTile(context) },
                            onRefreshNetworkHotspotSafe = { viewModel.refreshNetworkHotspotSafe() },
                            onToggleKeepalive = viewModel::setKeepaliveEnabled,
                            onAddRefreshTile = { viewModel.requestAddRefreshQuickSettingsTile(context) },
                            onRefreshDiagnostics = { viewModel.refreshDiagnostics() },
                            onRequestPhoneStatePermission = {
                                phoneStateLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                            },
                            onOpenSpeedTestTab = { viewModel.selectDestination(AppDestination.SPEED_TEST) },
                            onOpenModesTab = { viewModel.selectDestination(AppDestination.MODES) },
                            modifier = contentModifier
                        )
                        AppDestination.SPEED_TEST -> SpeedTestScreen(
                            uiState = uiState,
                            onStartOrStopTest = viewModel::startOrStopSpeedTest,
                            onSelectPayload = viewModel::selectSpeedPayload,
                            onClearHistory = viewModel::clearSpeedHistory,
                            modifier = contentModifier
                        )
                        AppDestination.BOOSTER -> BoosterScreen(
                            uiState = uiState,
                            onRunAllAutoBoosters = { viewModel.runAllAutoBoosters(context) },
                            onRunSingleBooster = { id -> viewModel.runSingleBooster(context, id) },
                            modifier = contentModifier
                        )
                        AppDestination.MODES -> ModesAndTargetsScreen(
                            uiState = uiState,
                            onSelectTarget = viewModel::selectPreferredTarget,
                            onLaunchRadioInfo = { viewModel.launchRadioInfo(context) },
                            onRunDnsBenchmark = viewModel::runDnsBenchmark,
                            onOpenApnSettings = { viewModel.openApnSettings(context) },
                            onOpenHotspotSettings = { viewModel.openHotspotSettings(context) },
                            onOpenWifiSettings = { viewModel.openWifiSettings(context) },
                            onOpenWirelessSettings = { viewModel.openWirelessSettings(context) },
                            onOpenDialer = { viewModel.openDialerFallback(context) },
                            onCopyDialCode = copyDialCode,
                            onOpenMobileSettings = { viewModel.openMobileSettingsFallback(context) },
                            modifier = contentModifier
                        )
                    }
                }
            }
        }
    }

    // Manual Quick Settings Tile setup guide for Android 7–12 (API 24–32)
    if (uiState.showManualTileGuide) {
        AlertDialog(
            onDismissRequest = { viewModel.toggleManualTileGuide(false) },
            title = { Text(text = stringResource(R.string.qs_tile_manual_steps_title)) },
            text = { Text(text = stringResource(R.string.qs_tile_manual_steps_body)) },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.toggleManualTileGuide(false) },
                    modifier = Modifier.testTag("manual_guide_dismiss_button")
                ) {
                    Text(text = stringResource(R.string.action_dismiss))
                }
            }
        )
    }

    // OEM Fallback Dialog if direct RadioInfo launch was restricted by manufacturer firmware
    uiState.fallbackDialog?.let { fallback ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissFallbackDialog() },
            title = { Text(text = stringResource(R.string.fallback_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(
                            R.string.fallback_dialog_body,
                            fallback.attemptedTarget
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = fallback.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.openDialerFallback(context) },
                    modifier = Modifier.testTag("fallback_dial_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dialpad,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "*#*#4636#*#*")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.openMobileSettingsFallback(context) },
                    modifier = Modifier.testTag("fallback_mobile_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SettingsCell,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.action_mobile_network_settings))
                }
            }
        )
    }
}
