package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SettingsCell
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.radio.RadioInfoTarget
import com.example.radio.TargetProbeResult
import com.example.ui.FiveGForceUiState
import com.example.ui.components.DnsBenchmarkCard
import com.example.ui.components.QuickNetworkShortcutsCard
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.MonoCodeStyle

private data class NetworkModeGuideItem(
    val id: String,
    val codeRes: Int,
    val titleRes: Int,
    val badgeRes: Int,
    val descriptionRes: Int,
    val isRecommended: Boolean = false
)

private val modeGuideItems = listOf(
    NetworkModeGuideItem(
        id = "nr_only",
        codeRes = R.string.mode_nr_only_code,
        titleRes = R.string.mode_nr_only_title,
        badgeRes = R.string.mode_nr_only_badge,
        descriptionRes = R.string.mode_nr_only_desc
    ),
    NetworkModeGuideItem(
        id = "nr_lte",
        codeRes = R.string.mode_nr_lte_code,
        titleRes = R.string.mode_nr_lte_title,
        badgeRes = R.string.mode_nr_lte_badge,
        descriptionRes = R.string.mode_nr_lte_desc,
        isRecommended = true
    ),
    NetworkModeGuideItem(
        id = "lte_only",
        codeRes = R.string.mode_lte_only_code,
        titleRes = R.string.mode_lte_title,
        badgeRes = R.string.mode_lte_only_badge,
        descriptionRes = R.string.mode_lte_only_desc
    ),
    NetworkModeGuideItem(
        id = "auto_default",
        codeRes = R.string.mode_auto_code,
        titleRes = R.string.mode_auto_title,
        badgeRes = R.string.mode_auto_badge,
        descriptionRes = R.string.mode_auto_desc
    )
)

@Composable
fun ModesAndTargetsScreen(
    uiState: FiveGForceUiState,
    onSelectTarget: (RadioInfoTarget) -> Unit,
    onLaunchRadioInfo: () -> Unit,
    onRunDnsBenchmark: () -> Unit,
    onOpenApnSettings: () -> Unit,
    onOpenHotspotSettings: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onOpenWirelessSettings: () -> Unit,
    onOpenDialer: () -> Unit,
    onCopyDialCode: () -> Unit,
    onOpenMobileSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expandedModeId by rememberSaveable { mutableStateOf("nr_lte") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section 0: Quick System Network Shortcuts & DNS Benchmarker
        item(key = "quick_network_shortcuts") {
            QuickNetworkShortcutsCard(
                onOpenApn = onOpenApnSettings,
                onOpenHotspot = onOpenHotspotSettings,
                onOpenMobileNetwork = onOpenMobileSettings,
                onOpenWifi = onOpenWifiSettings
            )
        }

        item(key = "dns_benchmark_card") {
            DnsBenchmarkCard(
                targets = uiState.dnsTargets,
                isBenchmarking = uiState.isBenchmarkingDns,
                onRunBenchmark = onRunDnsBenchmark,
                onOpenPrivateDnsSettings = onOpenWirelessSettings
            )
        }

        // Section 1: Radio Info Preferred Network Mode Reference
        item(key = "modes_header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.section_modes_guide),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.modes_guide_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(key = "modes_list") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                modeGuideItems.forEach { item ->
                    val expanded = expandedModeId == item.id
                    NetworkModeCard(
                        item = item,
                        expanded = expanded,
                        onToggle = {
                            expandedModeId = if (expanded) "" else item.id
                        }
                    )
                }

                Button(
                    onClick = onLaunchRadioInfo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .padding(top = 4.dp)
                        .testTag("modes_launch_radio_info_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.action_open_radio_info))
                }
            }
        }

        // Section 2: System Intent Target Selector
        item(key = "target_selector") {
            TargetConfigCard(
                selectedTarget = uiState.preferences.preferredTarget,
                probes = uiState.diagnostics.targetProbes,
                onSelectTarget = onSelectTarget
            )
        }

        // Section 3: OEM Fallback Tools
        item(key = "oem_fallbacks") {
            OemFallbacksCard(
                onOpenDialer = onOpenDialer,
                onCopyDialCode = onCopyDialCode,
                onOpenMobileSettings = onOpenMobileSettings
            )
        }
    }
}

@Composable
private fun NetworkModeCard(
    item: NetworkModeGuideItem,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onToggle)
            .testTag("mode_card_${item.id}"),
        shape = MaterialTheme.shapes.medium,
        color = if (item.isRecommended) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (item.isRecommended) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (item.isRecommended) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                ) {
                    Text(
                        text = stringResource(item.codeRes),
                        style = MonoCodeStyle,
                        color = if (item.isRecommended) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = stringResource(item.badgeRes),
                        style = MonoBadgeStyle,
                        color = if (item.isRecommended) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = stringResource(R.string.cd_expand_mode),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = stringResource(item.titleRes),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            AnimatedVisibility(visible = expanded) {
                Text(
                    text = stringResource(item.descriptionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TargetConfigCard(
    selectedTarget: RadioInfoTarget,
    probes: List<TargetProbeResult>,
    onSelectTarget: (RadioInfoTarget) -> Unit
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.section_target_config),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.target_config_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            RadioInfoTarget.entries.forEach { target ->
                val isSelected = target == selectedTarget
                val probe = probes.firstOrNull { it.target == target }
                val title = when (target) {
                    RadioInfoTarget.AUTO -> stringResource(R.string.target_auto_title)
                    RadioInfoTarget.PHONE_RADIO_INFO -> stringResource(R.string.target_phone_radio_title)
                    RadioInfoTarget.SETTINGS_RADIO_INFO -> stringResource(R.string.target_settings_radio_title)
                    RadioInfoTarget.TESTING_SETTINGS -> stringResource(R.string.target_testing_settings_title)
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectTarget(target) }
                        .testTag("target_option_${target.storageKey}"),
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (isSelected) {
                                Icons.Rounded.RadioButtonChecked
                            } else {
                                Icons.Rounded.RadioButtonUnchecked
                            },
                            contentDescription = null,
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (target == RadioInfoTarget.AUTO) {
                                    stringResource(R.string.target_auto_desc)
                                } else {
                                    target.displayComponent
                                },
                                style = if (target == RadioInfoTarget.AUTO) {
                                    MaterialTheme.typography.bodySmall
                                } else {
                                    MonoCodeStyle
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (probe != null && probe.isResolvable) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = stringResource(R.string.diag_intent_ready),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OemFallbacksCard(
    onOpenDialer: () -> Unit,
    onCopyDialCode: () -> Unit,
    onOpenMobileSettings: () -> Unit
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.section_oem_fallbacks),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.oem_fallbacks_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FilledTonalButton(
                onClick = onOpenDialer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("dial_testing_code_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Dialpad,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.action_dial_code))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCopyDialCode,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("copy_testing_code_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "*#*#4636#*#*",
                        style = MonoCodeStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onOpenMobileSettings,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("open_mobile_settings_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SettingsCell,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_mobile_network_settings),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
