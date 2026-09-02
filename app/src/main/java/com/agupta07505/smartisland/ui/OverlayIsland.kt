/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.agupta07505.smartisland.data.AppShortcutProvider
import com.agupta07505.smartisland.data.AppLaunchMode
import com.agupta07505.smartisland.data.LaunchableApp
import com.agupta07505.smartisland.model.IslandNotification
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun OverlayIsland(
    viewModel: IslandViewModel,
    statusBarHeight: Float,
    onOpenNotification: (IslandNotification, AppLaunchMode) -> Unit,
    onLaunchApp: (String, AppLaunchMode) -> Unit,
    onOpenFloatingWindow: (String) -> Unit,
    onOpenControlCenter: () -> Unit,
    onParkVisibleTasks: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsState()
    val expanded by viewModel.expanded.collectAsState()
    val notifications by viewModel.visibleNotifications.collectAsState()
    val selectedIndex by viewModel.selectedIndex.collectAsState()
    val isLocked by viewModel.isLocked.collectAsState()
    val isInputActive by viewModel.isInputActive.collectAsState()
    val actionFeedback by viewModel.actionFeedback.collectAsState()
    val pendingBanUndoPackage by viewModel.pendingBanUndoPackage.collectAsState()
    val context = LocalContext.current

    val isContentRedacted = isLocked && settings.lockScreenPrivacy == "AppIconOnly"
    val processedNotifications = remember(notifications, isContentRedacted) {
        if (isContentRedacted) {
            notifications.map { notif ->
                if (notif.mode == com.agupta07505.smartisland.model.IslandMode.Notification) {
                    notif.copy(
                        title = notif.appName,
                        text = "Contents hidden",
                        actionIntents = emptyList()
                    )
                } else {
                    notif
                }
            }
        } else {
            notifications
        }
    }

    val selectedApps = remember(settings.shortcutPackages) {
        AppShortcutProvider.selectedApps(context, settings.shortcutPackages)
    }
    val launcherApps by produceState<List<LaunchableApp>?>(
        initialValue = when {
            selectedApps.isNotEmpty() -> selectedApps
            settings.shortcutPackages.isEmpty() && !settings.showRecentApps -> emptyList()
            !AppShortcutProvider.hasUsageAccess(context) -> emptyList()
            else -> null
        },
        settings.shortcutPackages,
        settings.showRecentApps
    ) {
        value = withContext(Dispatchers.IO) {
            AppShortcutProvider.shortcuts(
                context = context,
                selectedPackages = settings.shortcutPackages,
                includeRecent = settings.showRecentApps
            )
        }
    }

    IslandOverlayView(
        settings = settings,
        expanded = expanded,
        notifications = processedNotifications,
        selectedIndex = selectedIndex,
        launcherApps = launcherApps,
        onPageSelected = { index -> viewModel.setSelectedNotificationIndex(index) },
        onOpenNotification = onOpenNotification,
        onNotificationActionCompleted = { key, feedback -> viewModel.completeNotificationAction(key, feedback) },
        onNotificationBanned = { packageName -> viewModel.banNotificationPackage(packageName) },
        onUndoNotificationBan = viewModel::undoLastNotificationBan,
        onNotificationPinned = { key -> viewModel.toggleNotificationPinned(key) },
        onNotificationSnoozed = { key, durationMillis -> viewModel.snoozeNotification(key, durationMillis) },
        onLaunchApp = onLaunchApp,
        onToggleExpanded = { viewModel.toggleExpanded() },
        onSwipeUpNotification = { key -> viewModel.swipeUpNotification(key) },
        onOpenFloatingWindow = onOpenFloatingWindow,
        onOpenControlCenter = onOpenControlCenter,
        onParkVisibleTasks = onParkVisibleTasks,
        statusBarHeight = statusBarHeight,
        isInputActive = isInputActive,
        onReplyStateChanged = { viewModel.setInputActive(it) },
        actionFeedback = actionFeedback,
        pendingBanUndoPackage = pendingBanUndoPackage,
        modifier = modifier
    )
}
