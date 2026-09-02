/*
 * Smart Island (2026)
 * Copyright Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.ui.sections

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agupta07505.smartisland.data.AppShortcutProvider
import com.agupta07505.smartisland.data.LaunchableApp
import com.agupta07505.smartisland.data.IslandHomeTab
import com.agupta07505.smartisland.data.SmartIslandSettings
import com.agupta07505.smartisland.data.SmartIslandSettingsRepository
import com.agupta07505.smartisland.util.safeStartActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppShortcutsSection(
    settings: SmartIslandSettings,
    repository: SmartIslandSettingsRepository
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    val installedApps by produceState(initialValue = emptyList<LaunchableApp>(), context) {
        value = withContext(Dispatchers.IO) { AppShortcutProvider.installedApps(context) }
    }
    val usageAccess = AppShortcutProvider.hasUsageAccess(context)
    val filteredApps = remember(installedApps, query) {
        if (query.isBlank()) installedApps
        else installedApps.filter {
            it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Card 1: Launcher Configuration & Recent Apps
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Empty Island Quick Launcher",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "When there are no active alerts, tapping the island reveals your quick-launch apps grid (up to 8 apps).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                IslandTabOrderSetting(
                    order = settings.islandTabOrder,
                    onOrderChanged = { order -> scope.launch { repository.setIslandTabOrder(order) } }
                )

                LauncherBehaviorToggle(
                    title = "Reopen last Island tab",
                    subtitle = "Return to Apps, Media, or Widgets where you last left it instead of always opening Apps.",
                    checked = settings.reopenLastIslandTab,
                    onCheckedChange = { scope.launch { repository.setReopenLastIslandTab(it) } }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Auto-fill with Recent Apps",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (usageAccess) "Fills open slots with your most recently used apps"
                                else "Usage stats permission required for recent apps",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = settings.showRecentApps,
                        onCheckedChange = { enabled ->
                            if (enabled && !usageAccess) {
                                context.safeStartActivity(
                                    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                                    "Cannot open Usage access settings on this device."
                                )
                            }
                            scope.launch { repository.setShowRecentApps(enabled) }
                        }
                    )
                }

                if (!usageAccess && settings.showRecentApps) {
                    OutlinedButton(
                        onClick = {
                            context.safeStartActivity(
                                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                                "Cannot open Usage access settings on this device."
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Grant Usage Access Permission", fontWeight = FontWeight.SemiBold)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                LauncherBehaviorToggle(
                    title = "Collapse island after launching",
                    subtitle = "Keeps the island out of the way once an app has been selected.",
                    checked = settings.collapseIslandAfterAppLaunch,
                    onCheckedChange = { scope.launch { repository.setCollapseIslandAfterAppLaunch(it) } }
                )
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(
                        text = "Automatic collapse",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Choose how long the expanded island stays open. Off leaves it open until you close it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        listOf(0 to "Off", 5 to "5 s", 10 to "10 s", 20 to "20 s", 30 to "30 s")
                            .forEach { (seconds, label) ->
                                FilterChip(
                                    selected = settings.autoCollapseDelaySeconds == seconds,
                                    onClick = { scope.launch { repository.setAutoCollapseDelaySeconds(seconds) } },
                                    label = { Text(label) }
                                )
                            }
                    }
                }
                LauncherBehaviorToggle(
                    title = "Show notification page pills",
                    subtitle = "Displays the number of pending notification pages at the bottom of the expanded island.",
                    checked = settings.showNotificationPagePills,
                    onCheckedChange = { scope.launch { repository.setShowNotificationPagePills(it) } }
                )
                LauncherBehaviorToggle(
                    title = "Experimental window handles",
                    subtitle = "Move with the bottom bar and resize from a corner. Snap a centered window to the top to reduce it behind Smart Island, snap to a side to park it as a bubble, or snap to the bottom for fullscreen. The bar confirms ⌄, ◀, ▶ or ⛶. Double-tap it to minimize the controls. Requires Shizuku.",
                    checked = settings.enableExperimentalWindowControls,
                    onCheckedChange = { scope.launch { repository.setEnableExperimentalWindowControls(it) } }
                )
            }
        }

        AndroidWidgetsSettings(settings = settings, repository = repository)

        // Card 2: App Selection Grid
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Select Pin Apps",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Box(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${settings.shortcutPackages.size}/8 pinned",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search apps to pin...") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                if (filteredApps.isEmpty()) {
                    Text(
                        text = if (query.isBlank()) "No installed apps found" else "No apps matching \"$query\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    filteredApps.forEach { app ->
                        val selected = app.packageName in settings.shortcutPackages
                        val canSelect = selected || settings.shortcutPackages.size < 8

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = canSelect) {
                                    val updated = if (selected) {
                                        settings.shortcutPackages - app.packageName
                                    } else {
                                        settings.shortcutPackages + app.packageName
                                    }
                                    scope.launch { repository.setShortcutPackages(updated) }
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = selected,
                                enabled = canSelect,
                                onCheckedChange = { checked ->
                                    val updated = if (checked) {
                                        settings.shortcutPackages + app.packageName
                                    } else {
                                        settings.shortcutPackages - app.packageName
                                    }
                                    scope.launch { repository.setShortcutPackages(updated) }
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (canSelect) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IslandTabOrderSetting(
    order: List<String>,
    onOrderChanged: (List<String>) -> Unit
) {
    val tabs = order.mapNotNull(IslandHomeTab::fromId)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Ordre des onglets", fontWeight = FontWeight.SemiBold)
        Text(
            "Réorganise Apps / Notifications, Média et Widgets dans l’Island déployée.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        tabs.forEachIndexed { index, tab ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${index + 1}. ${tab.label}", modifier = Modifier.weight(1f))
                TextButton(
                    enabled = index > 0,
                    onClick = {
                        val updated = order.toMutableList()
                        val item = updated.removeAt(index)
                        updated.add(index - 1, item)
                        onOrderChanged(updated)
                    }
                ) { Text("↑") }
                TextButton(
                    enabled = index < tabs.lastIndex,
                    onClick = {
                        val updated = order.toMutableList()
                        val item = updated.removeAt(index)
                        updated.add(index + 1, item)
                        onOrderChanged(updated)
                    }
                ) { Text("↓") }
            }
        }
    }
}

@Composable
private fun LauncherBehaviorToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
