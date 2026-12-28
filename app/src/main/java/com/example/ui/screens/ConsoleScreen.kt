package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.radio.NetworkDiagnosticsSnapshot
import com.example.radio.RadioInfoTarget
import com.example.ui.FiveGForceUiState
import com.example.ui.components.HotspotRefreshCard
import com.example.ui.components.SignalAndTrafficCard
import com.example.ui.theme.HeroScrimDeep
import com.example.ui.theme.HeroTextPrimary
import com.example.ui.theme.HeroTextSecondary
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.NrEmeraldDark
import com.example.ui.theme.SignalCyanDark

@Composable
fun ConsoleScreen(
    uiState: FiveGForceUiState,
    onLaunchRadioInfo: () -> Unit,
    onAddQuickSettingsTile: () -> Unit,
    onRefreshNetworkHotspotSafe: () -> Unit,
    onToggleKeepalive: (Boolean) -> Unit,
    onAddRefreshTile: () -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onRequestPhoneStatePermission: () -> Unit,
    onOpenSpeedTestTab: () -> Unit,
    onOpenModesTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "hero_console") {
            HeroLaunchConsoleCard(
                uiState = uiState,
                onLaunchRadioInfo = onLaunchRadioInfo,
                onAddQuickSettingsTile = onAddQuickSettingsTile
            )
        }

        item(key = "hotspot_refresh_card") {
            HotspotRefreshCard(
                hotspotStatus = uiState.diagnostics.hotspotStatus,
                refreshReport = uiState.refreshReport,
                isRefreshing = uiState.isRefreshingNetwork,
                keepaliveEnabled = uiState.keepaliveEnabled,
                supportsOneTapTileAdd = uiState.supportsOneTapTileAdd,
                onRefreshNetwork = onRefreshNetworkHotspotSafe,
                onToggleKeepalive = onToggleKeepalive,
                onDeepModemReset = onLaunchRadioInfo,
                onAddRefreshTile = onAddRefreshTile
            )
        }

        item(key = "signal_traffic_card") {
            SignalAndTrafficCard(
                signal = uiState.diagnostics.signalTelemetry,
                traffic = uiState.liveTrafficRate,
                onOpenSpeedTest = onOpenSpeedTestTab
            )
        }

        item(key = "qs_tile_card") {
            QuickSettingsTilePreviewCard(
                tileAdded = uiState.preferences.tileAdded,
                isCellularActive = uiState.diagnostics.isCellularActive,
                supportsOneTapAdd = uiState.supportsOneTapTileAdd,
                onTapTilePreview = onLaunchRadioInfo,
                onAddTileClick = onAddQuickSettingsTile
            )
        }

        item(key = "diagnostics_card") {
            LiveDiagnosticsCard(
                diagnostics = uiState.diagnostics,
                preferredTarget = uiState.preferences.preferredTarget,
                onRefresh = onRefreshDiagnostics,
                onRequestPhoneStatePermission = onRequestPhoneStatePermission
            )
        }

        item(key = "quick_nr_hint") {
            QuickSelectionHintBanner(
                onOpenModesTab = onOpenModesTab
            )
        }
    }
}

@Composable
private fun HeroLaunchConsoleCard(
    uiState: FiveGForceUiState,
    onLaunchRadioInfo: () -> Unit,
    onAddQuickSettingsTile: () -> Unit
) {
    val pulseTransition = rememberInfiniteTransition(label = "signal_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_rf_hero_banner_1798124931152)
    } else {
        null
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = HeroScrimDeep,
        border = BorderStroke(
            width = 1.dp,
            color = SignalCyanDark.copy(alpha = 0.28f)
        ),
        tonalElevation = 4.dp
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Atmospheric RF spectrum backdrop
            AsyncImage(
                model = R.drawable.img_rf_hero_banner_1798124931152,
                contentDescription = stringResource(R.string.cd_hero_banner),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(0.82f)
            )

            // Directional dark scrim for sharp readability over the right-sweeping RF art
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.0f to HeroScrimDeep.copy(alpha = 0.94f),
                                0.58f to HeroScrimDeep.copy(alpha = 0.80f),
                                1.0f to HeroScrimDeep.copy(alpha = 0.35f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top telemetry pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = SignalCyanDark.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, SignalCyanDark.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (uiState.diagnostics.hasAnyResolvableTarget) {
                                            NrEmeraldDark.copy(alpha = pulseAlpha)
                                        } else {
                                            SignalCyanDark.copy(alpha = pulseAlpha)
                                        }
                                    )
                            )
                            Text(
                                text = stringResource(R.string.hero_badge_ready),
                                style = MonoBadgeStyle,
                                color = SignalCyanDark
                            )
                        }
                    }

                    if (uiState.diagnostics.isFiveGDetected) {
                        Surface(
                            color = NrEmeraldDark.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, NrEmeraldDark.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "5G NR",
                                style = MonoBadgeStyle,
                                color = NrEmeraldDark,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.hero_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = HeroTextPrimary
                    )
                    Text(
                        text = stringResource(R.string.hero_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = HeroTextSecondary
                    )
                }

                // Target component tag
                val activeTargetLabel = when (uiState.preferences.preferredTarget) {
                    RadioInfoTarget.AUTO -> uiState.diagnostics.primaryResolvableTarget
                        ?.target?.displayComponent
                        ?: RadioInfoTarget.PHONE_RADIO_INFO.displayComponent
                    else -> uiState.preferences.preferredTarget.displayComponent
                }
                Surface(
                    color = Color.Black.copy(alpha = 0.42f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sensors,
                            contentDescription = null,
                            tint = SignalCyanDark,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = activeTargetLabel,
                            style = MonoCodeStyle,
                            color = HeroTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Primary & Secondary Launch Actions
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onLaunchRadioInfo,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("launch_radio_info_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SignalCyanDark,
                            contentColor = Color(0xFF00242C)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = stringResource(R.string.cd_launch_radio),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_open_radio_info),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onAddQuickSettingsTile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_qs_tile_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (uiState.preferences.tileAdded) {
                                NrEmeraldDark.copy(alpha = 0.65f)
                            } else {
                                Color.White.copy(alpha = 0.28f)
                            }
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (uiState.preferences.tileAdded) {
                                NrEmeraldDark
                            } else {
                                HeroTextPrimary
                            }
                        )
                    ) {
                        Icon(
                            imageVector = if (uiState.preferences.tileAdded) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.DashboardCustomize
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                uiState.preferences.tileAdded -> stringResource(R.string.action_tile_added)
                                uiState.supportsOneTapTileAdd -> stringResource(R.string.action_add_qs_tile)
                                else -> stringResource(R.string.action_how_to_add_tile)
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSettingsTilePreviewCard(
    tileAdded: Boolean,
    isCellularActive: Boolean,
    supportsOneTapAdd: Boolean,
    onTapTilePreview: () -> Unit,
    onAddTileClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.section_qs_tile),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Surface(
                    color = if (tileAdded) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = if (tileAdded) {
                            stringResource(R.string.qs_tile_status_added)
                        } else {
                            stringResource(R.string.qs_tile_status_not_added)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (tileAdded) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Interactive Authentic Android Quick Settings Pill Preview
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(onClick = onTapTilePreview)
                    .testTag("qs_tile_preview_button"),
                shape = RoundedCornerShape(24.dp),
                color = if (isCellularActive) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tile_5g),
                                contentDescription = stringResource(R.string.cd_tile_icon),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.tile_label_5g_force),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isCellularActive) {
                                stringResource(R.string.tile_subtitle_cellular)
                            } else {
                                stringResource(R.string.tile_subtitle_ready)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Text(
                text = stringResource(R.string.qs_tile_preview_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            AnimatedVisibility(visible = !tileAdded) {
                FilledTonalButton(
                    onClick = onAddTileClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("qs_card_add_tile_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddToHomeScreen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (supportsOneTapAdd) {
                            stringResource(R.string.action_add_qs_tile)
                        } else {
                            stringResource(R.string.action_how_to_add_tile)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveDiagnosticsCard(
    diagnostics: NetworkDiagnosticsSnapshot,
    preferredTarget: RadioInfoTarget,
    onRefresh: () -> Unit,
    onRequestPhoneStatePermission: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.section_live_diagnostics),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (diagnostics.deviceSummary.isNotBlank()) {
                        Text(
                            text = diagnostics.deviceSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_diagnostics_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh_diagnostics),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // 2x2 Telemetry Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TelemetryMetricTile(
                    icon = Icons.Rounded.NetworkCheck,
                    label = stringResource(R.string.diag_transport_label),
                    value = diagnostics.activeTransport,
                    highlight = diagnostics.isCellularActive,
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricTile(
                    icon = Icons.Rounded.SimCard,
                    label = stringResource(R.string.diag_carrier_label),
                    value = diagnostics.carrierName ?: stringResource(R.string.diag_no_carrier),
                    highlight = false,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TelemetryMetricTile(
                    icon = Icons.Rounded.CellTower,
                    label = stringResource(R.string.diag_radio_type_label),
                    value = diagnostics.radioGeneration
                        ?: stringResource(R.string.diag_radio_permission_needed),
                    highlight = diagnostics.isFiveGDetected,
                    modifier = Modifier.weight(1f)
                )
                val speedText = if (diagnostics.downstreamMbps != null) {
                    "${diagnostics.downstreamMbps}↓ / ${diagnostics.upstreamMbps ?: 0}↑ Mbps"
                } else {
                    "—"
                }
                TelemetryMetricTile(
                    icon = Icons.Rounded.Speed,
                    label = stringResource(R.string.diag_bandwidth_label),
                    value = speedText,
                    highlight = false,
                    modifier = Modifier.weight(1f)
                )
            }

            // Optional Runtime Phone State Inspection button (only if not yet granted)
            if (!diagnostics.hasPhoneStatePermission && diagnostics.radioGeneration == null) {
                OutlinedButton(
                    onClick = onRequestPhoneStatePermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("request_phone_state_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SignalCellularAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.diag_enable_radio_telemetry))
                }
            }

            // Real PackageManager System Intent Probe Summary
            val selectedProbe = if (preferredTarget == RadioInfoTarget.AUTO) {
                diagnostics.primaryResolvableTarget ?: diagnostics.targetProbes.firstOrNull()
            } else {
                diagnostics.targetProbes.firstOrNull { it.target == preferredTarget }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val ready = selectedProbe?.isResolvable == true
                    Icon(
                        imageVector = if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = if (ready) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.diag_intent_probe_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = selectedProbe?.target?.displayComponent
                                ?: RadioInfoTarget.PHONE_RADIO_INFO.displayComponent,
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (ready) {
                            stringResource(R.string.diag_intent_ready)
                        } else {
                            stringResource(R.string.diag_intent_restricted)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (ready) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (highlight) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (highlight) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (highlight) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickSelectionHintBanner(
    onOpenModesTab: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onOpenModesTab)
            .testTag("open_modes_guide_banner"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            ) {
                Text(
                    text = "NR/LTE",
                    style = MonoBadgeStyle,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.section_modes_guide),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Compare NR only vs NR/LTE & configure fallback targets",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
