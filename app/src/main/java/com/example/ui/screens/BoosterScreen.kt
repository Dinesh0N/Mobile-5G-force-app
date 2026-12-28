package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.radio.BoosterCategory
import com.example.radio.BoosterItemState
import com.example.radio.BoosterStatus
import com.example.radio.SpeedBoosterId
import com.example.ui.FiveGForceUiState
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.MonoCodeStyle
import java.util.Locale

private enum class BoosterFilter {
    ALL,
    AUTO_ONLY,
    SYSTEM_ONLY
}

@Composable
fun BoosterScreen(
    uiState: FiveGForceUiState,
    onRunAllAutoBoosters: () -> Unit,
    onRunSingleBooster: (SpeedBoosterId) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeFilter by rememberSaveable { mutableStateOf(BoosterFilter.ALL) }

    val filteredBoosters = when (activeFilter) {
        BoosterFilter.ALL -> uiState.boosterStates
        BoosterFilter.AUTO_ONLY -> uiState.boosterStates.filter {
            it.id.category == BoosterCategory.AUTO_NETWORK
        }
        BoosterFilter.SYSTEM_ONLY -> uiState.boosterStates.filter {
            it.id.category == BoosterCategory.SYSTEM_TUNING
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Smart Auto-Boost Hero Card
        item(key = "booster_hero") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RocketLaunch,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.booster_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "${uiState.optimizedBoosterCount}/10",
                                style = MonoBadgeStyle,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.booster_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = onRunAllAutoBoosters,
                        enabled = !uiState.isAutoBoostingAll,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("run_all_boosters_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        if (uiState.isAutoBoostingAll) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.booster_running_all),
                                style = MaterialTheme.typography.labelLarge
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.booster_run_all),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    AnimatedVisibility(visible = uiState.lastAutoBoostSummary.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = uiState.lastAutoBoostSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // Category Filter Row
        item(key = "booster_filters") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = activeFilter == BoosterFilter.ALL,
                    onClick = { activeFilter = BoosterFilter.ALL },
                    modifier = Modifier.testTag("booster_filter_all"),
                    label = { Text(stringResource(R.string.booster_filter_all)) }
                )
                FilterChip(
                    selected = activeFilter == BoosterFilter.AUTO_ONLY,
                    onClick = { activeFilter = BoosterFilter.AUTO_ONLY },
                    modifier = Modifier.testTag("booster_filter_auto"),
                    label = { Text(stringResource(R.string.booster_filter_auto)) }
                )
                FilterChip(
                    selected = activeFilter == BoosterFilter.SYSTEM_ONLY,
                    onClick = { activeFilter = BoosterFilter.SYSTEM_ONLY },
                    modifier = Modifier.testTag("booster_filter_system"),
                    label = { Text(stringResource(R.string.booster_filter_system)) }
                )
            }
        }

        // 10 Numbered Speed Booster Method Cards
        items(
            items = filteredBoosters,
            key = { it.id.key }
        ) { boosterState ->
            BoosterMethodCard(
                item = boosterState,
                disableAction = uiState.isAutoBoostingAll || boosterState.status == BoosterStatus.RUNNING,
                onExecute = { onRunSingleBooster(boosterState.id) }
            )
        }
    }
}

@Composable
private fun BoosterMethodCard(
    item: BoosterItemState,
    disableAction: Boolean,
    onExecute: () -> Unit
) {
    val isOptimized = item.status == BoosterStatus.OPTIMIZED ||
        item.status == BoosterStatus.ACTION_OPENED
    val isWarning = item.status == BoosterStatus.WARNING
    val isRunning = item.status == BoosterStatus.RUNNING

    val borderColor = when {
        isRunning -> MaterialTheme.colorScheme.primary
        isOptimized -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
        isWarning -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: Index # + Icon + Title + Live Metric Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isOptimized) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = String.format(Locale.US, "%02d", item.id.number),
                            style = MonoBadgeStyle,
                            color = if (isOptimized) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                        Icon(
                            imageVector = boosterIconFor(item.id),
                            contentDescription = null,
                            tint = if (isOptimized) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.id.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = item.id.shortMethod,
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val badgeText = item.metricBadge ?: item.id.category.label
                Surface(
                    shape = RoundedCornerShape(50),
                    color = when {
                        isOptimized -> MaterialTheme.colorScheme.secondaryContainer
                        isWarning -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = badgeText,
                        style = MonoBadgeStyle,
                        color = when {
                            isOptimized -> MaterialTheme.colorScheme.onSecondaryContainer
                            isWarning -> MaterialTheme.colorScheme.onTertiaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = item.id.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Live Real Result Feedback Banner
            AnimatedVisibility(visible = item.resultSummary.isNotBlank() && !isRunning) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isWarning) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isWarning) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (isWarning) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = item.resultSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = onExecute,
                enabled = !disableAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("booster_action_${item.id.key}"),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (isRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Running…")
                } else {
                    Text(
                        text = item.id.actionLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

private fun boosterIconFor(id: SpeedBoosterId): ImageVector = when (id) {
    SpeedBoosterId.CELLULAR_ROUTE_REBIND -> Icons.Rounded.WifiTethering
    SpeedBoosterId.FIVE_G_NR_LOCK -> Icons.Rounded.SettingsInputAntenna
    SpeedBoosterId.DNS_FASTEST_RESOLVER -> Icons.Rounded.Dns
    SpeedBoosterId.TCP_RRC_WAKE -> Icons.Rounded.Bolt
    SpeedBoosterId.MTU_PATH_CHECK -> Icons.Rounded.NetworkCheck
    SpeedBoosterId.DUAL_STACK_PROBE -> Icons.Rounded.CompareArrows
    SpeedBoosterId.LINK_REVALIDATOR -> Icons.Rounded.VerifiedUser
    SpeedBoosterId.DATA_SAVER_SHIELD -> Icons.Rounded.DataSaverOn
    SpeedBoosterId.APN_OPTIMIZER -> Icons.Rounded.Router
    SpeedBoosterId.WIFI_BAND_ESCAPE -> Icons.Rounded.Wifi
}
