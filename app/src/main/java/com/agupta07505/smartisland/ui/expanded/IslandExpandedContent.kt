/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.agupta07505.smartisland.ui.expanded

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agupta07505.smartisland.model.IslandMode
import com.agupta07505.smartisland.model.IslandNotification
import com.agupta07505.smartisland.data.SmartIslandSettings
import com.agupta07505.smartisland.data.LaunchableApp
import com.agupta07505.smartisland.data.AppLaunchMode
import com.agupta07505.smartisland.data.IslandHomeTab
import com.agupta07505.smartisland.data.WidgetHeight
import com.agupta07505.smartisland.data.WidgetLayoutSpec
import com.agupta07505.smartisland.data.WidgetWidth
import com.agupta07505.smartisland.util.SmartIslandWidgetHost
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.launch

@Composable
fun IslandExpandedContent(
    notifications: List<IslandNotification>,
    launcherApps: List<LaunchableApp>?,
    selectedIndex: Int,
    onPageSelected: (Int) -> Unit,
    onOpenNotification: (IslandNotification, AppLaunchMode) -> Unit,
    onNotificationActionCompleted: (String, String?) -> Unit,
    onNotificationBanned: (String) -> Unit,
    onNotificationPinned: (String) -> Unit,
    onNotificationSnoozed: (String, Long) -> Unit,
    onLaunchApp: (String, AppLaunchMode) -> Unit,
    onCollapse: () -> Unit,
    statusBarHeight: Dp,
    maxWidgetPageHeight: Dp,
    onHeightMeasured: (Dp) -> Unit,
    settings: SmartIslandSettings,
    homeTab: String,
    onHomeTabChanged: (String) -> Unit,
    onAppsPageVisibilityChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onReplyStateChanged: (Boolean) -> Unit = {}
) {
    DisposableEffect(Unit) {
        onDispose { onAppsPageVisibilityChanged(false) }
    }
    if (homeTab == IslandHomeTab.Widgets.id) {
        WidgetHomePage(
            widgetPages = settings.widgetPages.ifEmpty { settings.widgetIds.map { listOf(it) } },
            widgetLayouts = settings.widgetLayouts,
            settings = settings,
            notifications = notifications,
            onHomeTabChanged = onHomeTabChanged,
            maxPageHeight = maxWidgetPageHeight,
            onHeightMeasured = onHeightMeasured,
            modifier = modifier
        )
        LaunchedEffect(Unit) { onAppsPageVisibilityChanged(false) }
        return
    }

    val pageNotifications = if (homeTab == IslandHomeTab.Media.id) {
        notifications.filter { it.mode == IslandMode.Music }
    } else {
        notifications.filterNot { it.mode == IslandMode.Music }
    }
    val includeAppsPage = homeTab == IslandHomeTab.Home.id

    if (pageNotifications.isEmpty()) {
        LaunchedEffect(includeAppsPage) { onAppsPageVisibilityChanged(includeAppsPage) }
        val density = LocalDensity.current
        Column(
            modifier = modifier
                .fillMaxWidth()
                .wrapContentHeight(unbounded = true)
                .onSizeChanged {
                    val measuredHeight = with(density) { it.height.toDp() }
                    if (measuredHeight > 0.dp) {
                        val clamped = measuredHeight.coerceIn(110.dp, 220.dp)
                        onHeightMeasured(clamped)
                    }
                }
        ) {
            if (includeAppsPage) {
                EmptyExpanded(settings = settings, apps = launcherApps, onLaunchApp = onLaunchApp, onCollapse = onCollapse)
            } else {
                EmptyMediaExpanded()
            }
            IslandHomeTabs(
                selectedTab = homeTab,
                settings = settings,
                notifications = notifications,
                onTabSelected = onHomeTabChanged
            )
        }
        return
    }

    val density = LocalDensity.current
    var pageHeights by remember { mutableStateOf(emptyMap<String, Dp>()) }

    val appsPageKey = "__apps_page__"
    val totalPages = pageNotifications.size + if (includeAppsPage) 1 else 0
    val selectedKey = notifications.getOrNull(selectedIndex)?.key
    val selectedPage = pageNotifications.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)

    // Clean up stale keys not present in this tab.
    val activeKeys = remember(pageNotifications, includeAppsPage) {
        pageNotifications.map { it.key }.toSet() + if (includeAppsPage) setOf(appsPageKey) else emptySet()
    }
    LaunchedEffect(activeKeys) {
        pageHeights = pageHeights.filterKeys { it in activeKeys }
    }

    val pagerState = rememberPagerState(
        initialPage = selectedPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0)),
        pageCount = { totalPages }
    )

    // Sync external selectedIndex updates ONLY when not currently user-scrolling,
    // preventing gesture interrupts mid-swipe that cause half-page frozen states.
    LaunchedEffect(selectedIndex) {
        val target = pageNotifications.indexOfFirst { it.key == notifications.getOrNull(selectedIndex)?.key }
        if (target in pageNotifications.indices &&
            !pagerState.isScrollInProgress &&
            pagerState.currentPage != target
        ) {
            pagerState.animateScrollToPage(target)
        }
    }

    // Sync settled page updates back to caller ONLY when scroll has settled
    LaunchedEffect(homeTab, totalPages, pagerState.settledPage) {
        onAppsPageVisibilityChanged(includeAppsPage && pagerState.settledPage == totalPages - 1)
        val settledNotification = pageNotifications.getOrNull(pagerState.settledPage)
        if (settledNotification != null) {
            val originalIndex = notifications.indexOfFirst { it.key == settledNotification.key }
            if (originalIndex >= 0) onPageSelected(originalIndex)
        }
    }

    LaunchedEffect(homeTab) {
        if (!pagerState.isScrollInProgress && pagerState.currentPage != selectedPage) {
            pagerState.scrollToPage(selectedPage.coerceIn(0, totalPages - 1))
        }
    }

    // Safety net: Ensure pager never stays stuck at a non-zero offset fraction when scroll finishes
    LaunchedEffect(pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress && pagerState.currentPageOffsetFraction != 0f) {
            val targetPage = pagerState.settledPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
            if (targetPage in 0 until totalPages) {
                pagerState.animateScrollToPage(targetPage)
            }
        }
    }

    val bottomPadding = 16.dp

    Column(modifier = modifier.fillMaxWidth().wrapContentHeight()) {

        // Interpolate height between pages based on swipe progress
        // FIX: Clamp battery/call heights to match music/notification style to avoid
        // glitch where battery/call expand more (taller) than other modes.
        val currentPage = pagerState.currentPage
        val offsetFraction = pagerState.currentPageOffsetFraction
        val currentNotification = pageNotifications.getOrNull(currentPage)
        val currentPageKey = currentNotification?.key ?: appsPageKey

        fun clampHeightForMode(notif: IslandNotification?, height: Dp): Dp {
            return when (notif?.mode) {
                IslandMode.Battery, IslandMode.IncomingCall -> height.coerceIn(72.dp, 125.dp)
                IslandMode.Notification -> height.coerceIn(95.dp, 145.dp)
                IslandMode.Music -> height.coerceIn(115.dp, 180.dp)
                IslandMode.LiveActivity -> height.coerceIn(140.dp, 205.dp)
                IslandMode.Navigation -> height.coerceIn(135.dp, 195.dp)
                IslandMode.DownloadUpload -> height.coerceIn(120.dp, 195.dp)
                IslandMode.Hotspot -> height.coerceIn(120.dp, 195.dp)
                IslandMode.Bluetooth -> height.coerceIn(72.dp, 130.dp)
                IslandMode.Flashlight -> height.coerceIn(72.dp, 130.dp)
                IslandMode.ScreenRecording -> height.coerceIn(72.dp, 130.dp)
                IslandMode.Timer -> height.coerceIn(72.dp, 130.dp)
                IslandMode.Stopwatch -> height.coerceIn(72.dp, 130.dp)
                else -> height.coerceIn(80.dp, 160.dp)
            }
        }

        val currentPageHeightRaw = pageHeights[currentPageKey]
        val currentPageHeight = currentPageHeightRaw?.let { clampHeightForMode(currentNotification, it) }

        val targetHeight = if (currentPageHeight != null) {
            val nextPage = if (offsetFraction > 0f) {
                (currentPage + 1).coerceAtMost((totalPages - 1).coerceAtLeast(0))
            } else if (offsetFraction < 0f) {
                (currentPage - 1).coerceAtLeast(0)
            } else {
                currentPage
            }
            val nextNotification = pageNotifications.getOrNull(nextPage)
            val nextPageKey = nextNotification?.key ?: appsPageKey
            val nextHeightRaw = pageHeights[nextPageKey]
            val nextHeight = (nextHeightRaw?.let { clampHeightForMode(nextNotification, it) } ?: currentPageHeight)
            val fraction = kotlin.math.abs(offsetFraction)
            (currentPageHeight + (nextHeight - currentPageHeight) * fraction).coerceIn(72.dp, 240.dp)
        } else {
            null
        }

        LaunchedEffect(targetHeight) {
            if (targetHeight != null) {
                val notificationPillsHeight = if (
                    settings.showNotificationPagePills && totalPages > 1
                ) 17.dp else 0.dp
                onHeightMeasured(targetHeight + notificationPillsHeight + 34.dp)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (targetHeight != null) Modifier.height(targetHeight) else Modifier.wrapContentHeight()
                )
        ) {
            HorizontalPager(
                state = pagerState,
                // Do not compose neighbouring cards during the first expansion.  Some app
                // actions/icons are expensive to inflate; compose the next page only when the
                // user begins moving towards it.
                beyondViewportPageCount = 0,
                modifier = Modifier
                    .fillMaxWidth()
                    // unbounded = true: pages measure at natural height even when parent Box has explicit height
                    .wrapContentHeight(unbounded = true)
            ) { page ->
                val notification = pageNotifications.getOrNull(page)
                val pageKey = notification?.key ?: appsPageKey
                Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight()
                            .onSizeChanged { size ->
                                val heightDp = with(density) { size.height.toDp() }
                                if (pageHeights[pageKey] != heightDp) {
                                    pageHeights = pageHeights.toMutableMap().apply { put(pageKey, heightDp) }
                                }
                            }
                    ) {
                        if (notification == null) {
                            EmptyExpanded(settings = settings, apps = launcherApps, onLaunchApp = onLaunchApp, onCollapse = onCollapse)
                        } else when (notification.mode) {
                            IslandMode.Notification -> NotificationExpanded(
                                notification = notification,
                                bottomPadding = bottomPadding,
                                onOpenNotification = { mode -> onOpenNotification(notification, mode) },
                                onCollapse = onCollapse,
                                onActionCompleted = { feedback ->
                                    onNotificationActionCompleted(notification.key, feedback)
                                },
                                onBanned = { onNotificationBanned(notification.packageName) },
                                onPinned = { onNotificationPinned(notification.key) },
                                onSnoozed = { durationMillis -> onNotificationSnoozed(notification.key, durationMillis) },
                                showActions = settings.showNotificationActions,
                                settings = settings,
                                onReplyStateChanged = onReplyStateChanged
                            )
                            IslandMode.IncomingCall -> IncomingCallExpanded(
                                notification = notification,
                                bottomPadding = bottomPadding,
                                onCollapse = onCollapse,
                                onActionCompleted = { onNotificationActionCompleted(notification.key, null) },
                                settings = settings
                            )
                            IslandMode.Music -> MusicExpanded(
                                notification = notification,
                                bottomPadding = bottomPadding,
                                settings = settings
                            )
                            IslandMode.Battery -> BatteryExpanded(
                                notification = notification,
                                bottomPadding = bottomPadding,
                                settings = settings
                            )
                            IslandMode.LiveActivity -> LiveActivityExpanded(
                                notification = notification,
                                bottomPadding = bottomPadding,
                                onOpenNotification = { onOpenNotification(notification, AppLaunchMode.Fullscreen) },
                                onCollapse = onCollapse,
                                onActionCompleted = { onNotificationActionCompleted(notification.key, null) },
                                settings = settings
                            )
                            IslandMode.Navigation -> NavigationExpanded(
                                notification = notification,
                                bottomPadding = bottomPadding,
                                onOpenNotification = { onOpenNotification(notification, AppLaunchMode.Fullscreen) },
                                onCollapse = onCollapse,
                                onActionCompleted = { onNotificationActionCompleted(notification.key, null) },
                                settings = settings
                            )
                            IslandMode.DownloadUpload -> DownloadExpanded(
                                notification = notification,
                                bottomPadding = bottomPadding,
                                onOpenNotification = { onOpenNotification(notification, AppLaunchMode.Fullscreen) },
                                onCollapse = onCollapse,
                                onActionCompleted = { onNotificationActionCompleted(notification.key, null) },
                                settings = settings
                            )
                            IslandMode.Hotspot -> HotspotExpanded(
                                notification = notification,
                                bottomPadding = bottomPadding,
                                onOpenNotification = { onOpenNotification(notification, AppLaunchMode.Fullscreen) },
                                onCollapse = onCollapse,
                                settings = settings
                            )
                            IslandMode.Bluetooth -> BluetoothExpanded(
                                notification = notification,
                                bottomPadding = bottomPadding,
                                onCollapse = onCollapse,
                                settings = settings
                            )
                            IslandMode.Flashlight -> FlashlightExpanded(
                                notification = notification,
                                bottomPadding = bottomPadding,
                                onCollapse = onCollapse,
                                settings = settings
                            )
                            IslandMode.ScreenRecording -> ScreenRecordingExpanded(
                                notification = notification,
                                bottomPadding = bottomPadding,
                                onCollapse = onCollapse,
                                settings = settings
                            )
                            IslandMode.Timer -> TimerExpanded(
                                notification = notification,
                                bottomPadding = bottomPadding,
                                onOpenNotification = { onOpenNotification(notification, AppLaunchMode.Fullscreen) },
                                onCollapse = onCollapse,
                                settings = settings
                            )
                            IslandMode.Stopwatch -> StopwatchExpanded(
                                notification = notification,
                                bottomPadding = bottomPadding,
                                onOpenNotification = { onOpenNotification(notification, AppLaunchMode.Fullscreen) },
                                onCollapse = onCollapse,
                                settings = settings
                            )
                            IslandMode.Empty -> EmptyExpanded(
                                settings = settings,
                                apps = launcherApps,
                                onLaunchApp = onLaunchApp,
                                onCollapse = onCollapse
                            )
                        }
                }
            }
        }
        if (settings.showNotificationPagePills && totalPages > 1) {
            NotificationPagePills(
                pageCount = totalPages,
                selectedPage = pagerState.currentPage
            )
        }
        IslandHomeTabs(
            selectedTab = homeTab,
            settings = settings,
            notifications = notifications,
            onTabSelected = onHomeTabChanged
        )
    }
}

@Composable
private fun WidgetHomePage(
    widgetPages: List<List<Int>>,
    widgetLayouts: Map<Int, WidgetLayoutSpec>,
    settings: SmartIslandSettings,
    notifications: List<IslandNotification>,
    onHomeTabChanged: (String) -> Unit,
    maxPageHeight: Dp,
    onHeightMeasured: (Dp) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val manager = remember(context) { AppWidgetManager.getInstance(context) }
    val host = remember(context) { SmartIslandWidgetHost.acquire(context) }
    DisposableEffect(host) { onDispose { SmartIslandWidgetHost.release() } }
    val pages = remember(widgetPages, widgetLayouts) {
        widgetPages.filter { it.isNotEmpty() }.map { page ->
            page.map { id -> Triple(id, manager.getAppWidgetInfo(id), widgetLayouts[id] ?: WidgetLayoutSpec.Default) }
        }
    }
    val pagerState = rememberPagerState(pageCount = { pages.size.coerceAtLeast(1) })
    val currentWidgets = pages.getOrNull(pagerState.currentPage).orEmpty()
    val contentHeight = widgetPageContentHeight(currentWidgets)
    val automaticHeight = if (pages.isEmpty()) {
        250.dp
    } else {
        (contentHeight + if (pages.size > 1) 58 else 42).coerceIn(250, 620).dp
    }
    val pageHeight = if (settings.widgetPageHeightPercent <= 0f) {
        automaticHeight.coerceAtMost(maxPageHeight)
    } else {
        (maxPageHeight * (settings.widgetPageHeightPercent / 100f))
            .coerceIn(250.dp, maxPageHeight)
    }

    LaunchedEffect(pageHeight) { onHeightMeasured(pageHeight) }

    Column(modifier = modifier.fillMaxWidth().height(pageHeight)) {
        if (pages.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Widgets Android", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Ajoute un widget depuis Réglages › Raccourcis d’apps.",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) { page ->
                val widgets = pages[page]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WidgetPageLayout(widgets = widgets, host = host)
                }
            }
            if (pages.size > 1) {
                NotificationPagePills(
                    pageCount = pages.size,
                    selectedPage = pagerState.currentPage
                )
            }
        }
        IslandHomeTabs(
            selectedTab = IslandHomeTab.Widgets.id,
            settings = settings,
            notifications = notifications,
            onTabSelected = onHomeTabChanged
        )
    }
}

@Composable
private fun WidgetPageLayout(
    widgets: List<Triple<Int, AppWidgetProviderInfo?, WidgetLayoutSpec>>,
    host: android.appwidget.AppWidgetHost
) {
    var index = 0
    while (index < widgets.size) {
        val widget = widgets[index]
        if (widget.third.width == WidgetWidth.Full) {
            HostedWidget(widget = widget, host = host, modifier = Modifier.fillMaxWidth())
            index++
        } else {
            val next = widgets.getOrNull(index + 1)?.takeIf { it.third.width == WidgetWidth.Half }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HostedWidget(widget = widget, host = host, modifier = Modifier.weight(1f))
                if (next != null) {
                    HostedWidget(widget = next, host = host, modifier = Modifier.weight(1f))
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
            index += if (next == null) 1 else 2
        }
    }
}

@Composable
private fun HostedWidget(
    widget: Triple<Int, AppWidgetProviderInfo?, WidgetLayoutSpec>,
    host: android.appwidget.AppWidgetHost,
    modifier: Modifier
) {
    val (widgetId, info, layout) = widget
    val requestedHeight = widgetHeight(layout.height)
    val requestedWidth = if (layout.width == WidgetWidth.Half) 160 else 340
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
    if (info == null) {
        Box(
            modifier = modifier
                .height(requestedHeight.dp)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.1f))
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Widget indisponible\nRetire-le dans les réglages",
                color = Color.White.copy(alpha = 0.68f),
                fontSize = 11.sp
            )
        }
        return
    }
    val nestedScrollConnection = rememberNestedScrollInteropConnection()
    AndroidView(
        factory = { viewContext ->
            host.createView(viewContext, widgetId, info).apply {
                setAppWidget(widgetId, info)
                setPadding(0, 0, 0, 0)
                updateAppWidgetSize(Bundle(), requestedWidth, requestedHeight, requestedWidth, requestedHeight)
            }
        },
        update = { hostView ->
            hostView.setAppWidget(widgetId, info)
            hostView.updateAppWidgetSize(Bundle(), requestedWidth, requestedHeight, requestedWidth, requestedHeight)
        },
        modifier = modifier
            .height(requestedHeight.dp)
            .nestedScroll(nestedScrollConnection)
            .clip(shape)
    )
}

private fun widgetHeight(height: WidgetHeight): Int = when (height) {
    WidgetHeight.Compact -> 110
    WidgetHeight.Standard -> 160
    WidgetHeight.Tall -> 220
    WidgetHeight.ExtraTall -> 320
}

private fun widgetPageContentHeight(
    widgets: List<Triple<Int, AppWidgetProviderInfo?, WidgetLayoutSpec>>
): Int {
    if (widgets.isEmpty()) return 190
    var index = 0
    var rows = 0
    var total = 10 // vertical page padding
    while (index < widgets.size) {
        val widget = widgets[index]
        if (widget.third.width == WidgetWidth.Full) {
            total += widgetHeight(widget.third.height)
            index++
        } else {
            val next = widgets.getOrNull(index + 1)?.takeIf { it.third.width == WidgetWidth.Half }
            total += maxOf(
                widgetHeight(widget.third.height),
                next?.let { widgetHeight(it.third.height) } ?: 0
            )
            index += if (next == null) 1 else 2
        }
        rows++
    }
    return total + ((rows - 1).coerceAtLeast(0) * 6)
}

@Composable
private fun IslandHomeTabs(
    selectedTab: String,
    settings: SmartIslandSettings,
    notifications: List<IslandNotification>,
    onTabSelected: (String) -> Unit
) {
    val tabs = IslandHomeTab.visibleOrder(
        order = settings.islandTabOrder,
        mediaEnabled = settings.mediaNotificationsEnabled
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEach { tab ->
            val count = when (tab) {
                IslandHomeTab.Home -> notifications.count { it.mode != IslandMode.Music }
                IslandHomeTab.Media -> notifications.count { it.mode == IslandMode.Music }
                IslandHomeTab.Widgets -> settings.widgetPages.ifEmpty { settings.widgetIds.map(::listOf) }.size
            }
            val label = if (count > 0) "${tab.label} $count" else tab.label
            Text(
                text = label,
                color = if (selectedTab == tab.id) Color.Black else Color.White.copy(alpha = 0.62f),
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .background(
                        color = if (selectedTab == tab.id) Color.White else Color.White.copy(alpha = 0.12f),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50)
                    )
                    .clickable { onTabSelected(tab.id) }
                    .padding(horizontal = 7.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun NotificationPagePills(pageCount: Int, selectedPage: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 3.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        repeat(pageCount) { index ->
            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .size(width = if (index == selectedPage) 14.dp else 5.dp, height = 5.dp)
                    .background(
                        color = if (index == selectedPage) Color.White else Color.White.copy(alpha = 0.34f),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50)
                    )
            )
        }
    }
}

@Composable
private fun EmptyMediaExpanded() {
    Box(
        modifier = Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Média", color = Color.White, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Aucune lecture en cours",
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun EmptyExpanded(
    settings: SmartIslandSettings,
    apps: List<LaunchableApp>?,
    onLaunchApp: (String, AppLaunchMode) -> Unit,
    onCollapse: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight(unbounded = true)
            .padding(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.Center
    ) {
        val loadedApps = apps
        val hasConfiguration = settings.shortcutPackages.isNotEmpty() || settings.showRecentApps

        if (loadedApps == null) {
            // Keep the configured launcher visually clean while PackageManager and
            // UsageStats are queried. In particular, do not flash the setup state.
            Spacer(Modifier.height(84.dp))
        } else if (loadedApps.isEmpty() && !hasConfiguration) {
            Text("Quick launch", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Choose shortcuts in the Smart Island app",
                color = Color(0xFFB7C0CA),
                fontSize = 13.sp
            )
            Text(
                "Open Smart Island settings",
                color = Color(0xFF67E8F9),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .padding(top = 16.dp)
                    .clickable { onLaunchApp(context.packageName, AppLaunchMode.Fullscreen) }
            )
        } else if (loadedApps.isEmpty()) {
            Text(
                "Selected apps are unavailable. Update App shortcuts in Smart Island.",
                color = Color(0xFFB7C0CA),
                fontSize = 13.sp
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                loadedApps.chunked(4).forEach { rowApps ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        rowApps.forEach { app ->
                            ShortcutApp(
                                app = app,
                                onClick = {
                                    onLaunchApp(app.packageName, AppLaunchMode.Fullscreen)
                                },
                                onLongClick = {
                                    onLaunchApp(app.packageName, AppLaunchMode.SplitScreen)
                                },
                                onSwipeDown = { onLaunchApp(app.packageName, AppLaunchMode.Freeform) },
                                onSwipeUp = onCollapse
                            )
                        }
                        repeat(4 - rowApps.size) { Box(Modifier.size(width = 64.dp, height = 1.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutApp(
    app: LaunchableApp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipeDown: () -> Unit,
    onSwipeUp: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var dragY by remember(app.packageName) { mutableStateOf(0f) }
    var isDragging by remember(app.packageName) { mutableStateOf(false) }
    var settleTarget by remember(app.packageName) { mutableStateOf(0f) }
    var thresholdArmed by remember(app.packageName) { mutableStateOf(false) }
    val animatedDragY by animateFloatAsState(
        targetValue = if (isDragging) dragY else settleTarget,
        animationSpec = if (settleTarget == 0f) {
            spring(dampingRatio = 0.72f, stiffness = 520f)
        } else {
            tween(durationMillis = 145, easing = FastOutSlowInEasing)
        },
        label = "shortcutDrag"
    )
    val icon = remember(app.packageName) {
        runCatching {
            context.packageManager.getApplicationIcon(app.packageName)
                .toBitmap(width = 96, height = 96)
                .asImageBitmap()
        }.getOrNull()
    }
    Box(
        modifier = Modifier
            .size(width = 64.dp, height = 76.dp)
            .pointerInput(app.packageName) {
                detectVerticalDragGestures(
                    onDragStart = { isDragging = true },
                    onVerticalDrag = { change, amount ->
                        dragY = (dragY + amount).coerceIn(-64.dp.toPx(), 64.dp.toPx())
                        if (kotlin.math.abs(dragY) > 10.dp.toPx()) change.consume()
                        val crossed = kotlin.math.abs(dragY) >= 48.dp.toPx()
                        if (crossed && !thresholdArmed) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        thresholdArmed = crossed
                    },
                    onDragEnd = {
                        val direction = when {
                            dragY > 48.dp.toPx() -> 1
                            dragY < -48.dp.toPx() -> -1
                            else -> 0
                        }
                        isDragging = false
                        thresholdArmed = false
                        if (direction != 0) {
                            settleTarget = direction * 92.dp.toPx()
                            scope.launch {
                                kotlinx.coroutines.delay(125)
                                if (direction > 0) onSwipeDown() else onSwipeUp()
                                settleTarget = 0f
                                dragY = 0f
                            }
                        } else {
                            settleTarget = 0f
                            dragY = 0f
                        }
                    },
                    onDragCancel = {
                        isDragging = false
                        thresholdArmed = false
                        settleTarget = 0f
                        dragY = 0f
                    }
                )
            }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center
    ) {
        val gestureProgress = (kotlin.math.abs(animatedDragY) / with(LocalDensity.current) { 48.dp.toPx() })
            .coerceIn(0f, 1f)
        Icon(
            imageVector = if (animatedDragY < 0f) Icons.Rounded.KeyboardArrowUp else Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = Color.White.copy(alpha = gestureProgress * 0.92f),
            modifier = Modifier
                .size(26.dp)
                .background(
                    (if (animatedDragY < 0f) Color(0xFF7C3AED) else Color(0xFF10B981))
                        .copy(alpha = gestureProgress * 0.72f),
                    androidx.compose.foundation.shape.CircleShape
                )
                .padding(4.dp)
        )
        Column(
            modifier = Modifier.graphicsLayer {
                translationY = animatedDragY
                alpha = 1f - gestureProgress * 0.42f
                scaleX = 1f - gestureProgress * 0.08f
                scaleY = scaleX
            },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (icon != null) {
                Image(
                    bitmap = icon,
                    contentDescription = app.label,
                    modifier = Modifier.size(44.dp)
                )
            }
            Text(
                text = app.label,
                color = Color.White,
                fontSize = 10.sp,
                maxLines = 1
            )
        }
    }
}
