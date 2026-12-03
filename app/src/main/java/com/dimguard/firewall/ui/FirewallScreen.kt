package com.dimguard.firewall.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SignalCellularOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButtonColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dimguard.firewall.model.ActiveNetworkType
import com.dimguard.firewall.model.AppFilter
import com.dimguard.firewall.ui.components.AppIconImage
import kotlinx.coroutines.launch

private val RowDividerModifier = Modifier.padding(start = 58.dp)
private val RowItemModifier = Modifier
    .fillMaxWidth()
    .padding(vertical = 10.dp)
private val ToggleButtonSizeModifier = Modifier.size(48.dp)
private val ToggleIconSizeModifier = Modifier.size(22.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FirewallScreen(
    uiState: FirewallUiState,
    onToggleMasterFirewall: (Boolean) -> Unit,
    onToggleWifiRule: (String) -> Unit,
    onToggleMobileRule: (String) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onFilterSelected: (AppFilter) -> Unit,
    onToggleShowSystemApps: (Boolean) -> Unit,
    onToggleAutoStartOnBoot: (Boolean) -> Unit,
    onAllowAll: () -> Unit,
    onResetRules: () -> Unit,
    onRefreshApps: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onOpenBackgroundSettings: () -> Unit,
    onDismissBackgroundCard: () -> Unit,
    onShowBackgroundCard: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val colorScheme = MaterialTheme.colorScheme
    val bodySmallStyle = MaterialTheme.typography.bodySmall
    val packageTextStyle = remember(bodySmallStyle) {
        bodySmallStyle.copy(fontFamily = FontFamily.Monospace)
    }
    val networkToggleColors = IconButtonDefaults.filledTonalIconToggleButtonColors(
        containerColor = colorScheme.surfaceVariant,
        contentColor = colorScheme.secondary,
        checkedContainerColor = colorScheme.errorContainer,
        checkedContentColor = colorScheme.error
    )

    var overflowExpanded by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "DimGuard",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                actions = {
                    IconButton(onClick = onRefreshApps) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh installed apps"
                        )
                    }
                    Box {
                        IconButton(onClick = { overflowExpanded = true }) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More actions"
                            )
                        }
                        DropdownMenu(
                            expanded = overflowExpanded,
                            onDismissRequest = { overflowExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Allow All Apps") },
                                onClick = {
                                    overflowExpanded = false
                                    onAllowAll()
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("All apps are now allowed")
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Reset Rules") },
                                onClick = {
                                    overflowExpanded = false
                                    showResetConfirmDialog = true
                                }
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            DropdownMenuItem(
                                text = { Text("Show System Apps") },
                                trailingIcon = {
                                    Checkbox(
                                        checked = uiState.showSystemApps,
                                        onCheckedChange = null
                                    )
                                },
                                onClick = {
                                    onToggleShowSystemApps(!uiState.showSystemApps)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Auto-Start on Boot") },
                                trailingIcon = {
                                    Checkbox(
                                        checked = uiState.autoStartOnBoot,
                                        onCheckedChange = null
                                    )
                                },
                                onClick = {
                                    onToggleAutoStartOnBoot(!uiState.autoStartOnBoot)
                                }
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            DropdownMenuItem(
                                text = { Text("Background & Battery Settings") },
                                onClick = {
                                    overflowExpanded = false
                                    onShowBackgroundCard()
                                    onOpenBackgroundSettings()
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "summary_card", contentType = "summary_card") {
                FirewallSummaryCard(
                    firewallEnabled = uiState.firewallEnabled,
                    isVpnRunning = uiState.isVpnRunning,
                    activeNetwork = uiState.activeNetwork,
                    activeBlockedCount = uiState.activeNetworkBlockedCount,
                    totalRulesCount = uiState.totalAppsWithRulesCount,
                    onToggleMaster = onToggleMasterFirewall
                )
            }

            if (uiState.showBackgroundHelperCard) {
                item(key = "background_helper", contentType = "background_helper") {
                    BackgroundProtectionCard(
                        onExemptBattery = onRequestBatteryExemption,
                        onOpenBackgroundSettings = onOpenBackgroundSettings,
                        onDismiss = onDismissBackgroundCard
                    )
                }
            }

            item(key = "search_bar", contentType = "search_bar") {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChanged,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    placeholder = { Text("Search apps or package ID") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChanged("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    }
                )
            }

            item(key = "filter_row", contentType = "filter_row") {
                FilterControlsRow(
                    selectedFilter = uiState.selectedFilter,
                    showSystemApps = uiState.showSystemApps,
                    onFilterSelected = onFilterSelected
                )
            }

            item(key = "column_headers", contentType = "column_headers") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${uiState.visibleApps.size} apps",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Wi-Fi",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(52.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Mobile",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(52.dp)
                    )
                }
            }

            if (uiState.isLoading) {
                item(key = "loading_state", contentType = "loading_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (uiState.visibleApps.isEmpty()) {
                item(key = "empty_state", contentType = "empty_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "No matching apps",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Adjust your search query or filter selection.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(
                    items = uiState.visibleApps,
                    key = { it.app.packageName },
                    contentType = { "app_rule_row" }
                ) { row ->
                    AppRuleRow(
                        item = row,
                        packageTextStyle = packageTextStyle,
                        toggleColors = networkToggleColors,
                        onToggleWifi = onToggleWifiRule,
                        onToggleMobile = onToggleMobileRule
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = RowDividerModifier
                    )
                }
            }
        }
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            title = { Text("Reset all firewall rules?") },
            text = {
                Text("This clears every Wi-Fi and Mobile Data block rule and restores default preferences.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirmDialog = false
                        onResetRules()
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("All firewall rules reset")
                        }
                    }
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun FirewallSummaryCard(
    firewallEnabled: Boolean,
    isVpnRunning: Boolean,
    activeNetwork: ActiveNetworkType,
    activeBlockedCount: Int,
    totalRulesCount: Int,
    onToggleMaster: (Boolean) -> Unit
) {
    val active = firewallEnabled && isVpnRunning
    val containerColor = if (active) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (active) "Firewall Active" else "Firewall Off",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                    Text(
                        text = if (active) {
                            "Local blocklist VPN running on device"
                        } else {
                            "Enable to block selected apps locally"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.8f)
                    )
                }
                Switch(
                    checked = firewallEnabled,
                    onCheckedChange = onToggleMaster,
                    modifier = Modifier.semantics {
                        contentDescription = "Master firewall switch"
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = contentColor.copy(alpha = 0.14f))
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Connection",
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.72f)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val netIcon = when (activeNetwork) {
                            ActiveNetworkType.WIFI -> Icons.Rounded.Wifi
                            ActiveNetworkType.MOBILE -> Icons.Rounded.SignalCellularAlt
                            ActiveNetworkType.NONE -> Icons.Rounded.WifiOff
                        }
                        Icon(
                            imageVector = netIcon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = activeNetwork.displayLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Blocked now",
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.72f)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$activeBlockedCount active · $totalRulesCount total",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor
                    )
                }
            }
        }
    }
}

@Composable
private fun BackgroundProtectionCard(
    onExemptBattery: () -> Unit,
    onOpenBackgroundSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.BatteryChargingFull,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Keep Firewall Active in Background",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss battery recommendation",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Exempt DimGuard from battery optimization and enable manual background/auto-start management so the OS does not pause protection while the screen is off.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onExemptBattery,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(text = "Allow Unrestricted", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onOpenBackgroundSettings,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(text = "App Launch", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun FilterControlsRow(
    selectedFilter: AppFilter,
    showSystemApps: Boolean,
    onFilterSelected: (AppFilter) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppFilter.entries.forEach { filter ->
            val selected = selectedFilter == filter
            FilterChip(
                selected = selected,
                onClick = { onFilterSelected(filter) },
                label = {
                    val text = if (filter == AppFilter.SYSTEM && !showSystemApps) {
                        "System Apps (Hidden)"
                    } else {
                        filter.label
                    }
                    Text(text = text, maxLines = 1)
                },
                leadingIcon = if (selected) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    null
                }
            )
        }
    }
}

@Composable
private fun AppRuleRow(
    item: AppRuleRowItem,
    packageTextStyle: TextStyle,
    toggleColors: IconToggleButtonColors,
    onToggleWifi: (String) -> Unit,
    onToggleMobile: (String) -> Unit
) {
    Row(
        modifier = RowItemModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIconImage(
            packageName = item.app.packageName,
            contentDescription = item.app.label,
            size = 42.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.app.label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (item.app.isSystemApp) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "· System",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = item.app.packageName,
                style = packageTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        NetworkToggleIcon(
            packageName = item.app.packageName,
            blocked = item.blockWifi,
            allowedIcon = Icons.Rounded.Wifi,
            blockedIcon = Icons.Rounded.WifiOff,
            description = if (item.blockWifi) {
                "Wi-Fi blocked for ${item.app.label}"
            } else {
                "Wi-Fi allowed for ${item.app.label}"
            },
            colors = toggleColors,
            onToggle = onToggleWifi
        )

        Spacer(modifier = Modifier.width(8.dp))

        NetworkToggleIcon(
            packageName = item.app.packageName,
            blocked = item.blockMobile,
            allowedIcon = Icons.Rounded.SignalCellularAlt,
            blockedIcon = Icons.Rounded.SignalCellularOff,
            description = if (item.blockMobile) {
                "Mobile Data blocked for ${item.app.label}"
            } else {
                "Mobile Data allowed for ${item.app.label}"
            },
            colors = toggleColors,
            onToggle = onToggleMobile
        )
    }
}

@Composable
private fun NetworkToggleIcon(
    packageName: String,
    blocked: Boolean,
    allowedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    blockedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    colors: IconToggleButtonColors,
    onToggle: (String) -> Unit
) {
    FilledTonalIconToggleButton(
        checked = blocked,
        onCheckedChange = { onToggle(packageName) },
        modifier = ToggleButtonSizeModifier,
        colors = colors
    ) {
        Icon(
            imageVector = if (blocked) blockedIcon else allowedIcon,
            contentDescription = description,
            modifier = ToggleIconSizeModifier
        )
    }
}
