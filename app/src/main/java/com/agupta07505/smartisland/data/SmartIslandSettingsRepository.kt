/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.smartIslandDataStore by preferencesDataStore(
    name = "smart_island_settings",
    corruptionHandler = ReplaceFileCorruptionHandler {
        Log.e("SmartIslandSettings", "Settings were corrupted; restoring safe defaults")
        emptyPreferences()
    }
)

class SmartIslandSettingsRepository(private val context: Context) {
    private object Keys {
        val Enabled = booleanPreferencesKey("enabled")
        val Width = floatPreferencesKey("width")
        val Height = floatPreferencesKey("height")
        val XOffset = floatPreferencesKey("x_offset")
        val YOffset = floatPreferencesKey("y_offset")
        val ExpandedPanelGap = floatPreferencesKey("expanded_panel_gap")
        val CornerRadius = floatPreferencesKey("corner_radius")
        val BatteryColor = longPreferencesKey("battery_color")
        val NotificationDotColor = longPreferencesKey("notification_dot_color")
        val MusicVisualizerColor = longPreferencesKey("music_visualizer_color")
        val HotspotColor = longPreferencesKey("hotspot_color")
        val CallColor = longPreferencesKey("call_color")
        val LiveActivityColor = longPreferencesKey("live_activity_color")
        val TransferColor = longPreferencesKey("transfer_color")
        val NavigationColor = longPreferencesKey("navigation_color")
        val BluetoothColor = longPreferencesKey("bluetooth_color")
        val FlashlightColor = longPreferencesKey("flashlight_color")
        val ScreenRecordingColor = longPreferencesKey("screen_recording_color")
        val TimerColor = longPreferencesKey("timer_color")
        val StopwatchColor = longPreferencesKey("stopwatch_color")
        val ShortcutPackages = stringSetPreferencesKey("shortcut_packages")
        val ShowRecentApps = booleanPreferencesKey("show_recent_apps")
        val PreferWindowedShortcutLaunch = booleanPreferencesKey("prefer_windowed_shortcut_launch")
        val LongPressShortcutOpensSplitScreen = booleanPreferencesKey("long_press_shortcut_opens_split_screen")
        val CollapseIslandAfterAppLaunch = booleanPreferencesKey("collapse_island_after_app_launch")
        val AutoCollapseDelaySeconds = intPreferencesKey("auto_collapse_delay_seconds")
        val ShowNotificationPagePills = booleanPreferencesKey("show_notification_page_pills")
        val EnableExperimentalWindowControls = booleanPreferencesKey("enable_experimental_window_controls")
        val WidgetIds = stringPreferencesKey("widget_ids")
        val WidgetPages = stringPreferencesKey("widget_pages")
        val WidgetLayouts = stringPreferencesKey("widget_layouts")
        val WidgetPageHeightPercent = floatPreferencesKey("widget_page_height_percent")
        val IslandTabOrder = stringPreferencesKey("island_tab_order")
        val ReopenLastIslandTab = booleanPreferencesKey("reopen_last_island_tab")
        val WelcomeDialogShown = booleanPreferencesKey("welcome_dialog_shown")
        val ShowOnLockScreen = booleanPreferencesKey("show_on_lock_screen")
        val LockScreenPrivacy = stringPreferencesKey("lock_screen_privacy")
        val ShowNotificationActions = booleanPreferencesKey("show_notification_actions")
        val NotificationSwipeUpAction = stringPreferencesKey("notification_swipe_up_action")
        val NotificationSwipeUpAppOverrides = stringSetPreferencesKey("notification_swipe_up_app_overrides")
        val NotificationSwipeUpConversationOverrides = stringSetPreferencesKey("notification_swipe_up_conversation_overrides")
        val HideFromNotificationShade = booleanPreferencesKey("hide_from_notification_shade")
        val LiveActivitiesEnabled = booleanPreferencesKey("live_activities_enabled")
        val NavigationEnabled = booleanPreferencesKey("navigation_enabled")
        val MediaNotificationsEnabled = booleanPreferencesKey("media_notifications_enabled")
        val DisabledNotificationPackages = stringSetPreferencesKey("disabled_notification_packages")
        val AllowedNotificationPackages = stringSetPreferencesKey("allowed_notification_packages")
        val UseNotificationAllowlist = booleanPreferencesKey("use_notification_allowlist")
        val ShowNotificationBlockButton = booleanPreferencesKey("show_notification_block_button")
        val DisabledSoundPackages = stringSetPreferencesKey("disabled_sound_packages")
        val HideWhenIdle = booleanPreferencesKey("hide_when_idle")
        val AutoExpandOnNotification = booleanPreferencesKey("auto_expand_on_notification")
        val EnableShadow = booleanPreferencesKey("enable_shadow")
        val EnableMusicArtworkBackground = booleanPreferencesKey("enable_music_artwork_background")
        val DeviceType = stringPreferencesKey("device_type")
        val AllowNetworkChecks = booleanPreferencesKey("allow_network_checks")
        val EnableNotificationHistory = booleanPreferencesKey("enable_notification_history")
        val NotificationHistoryRetentionHours = intPreferencesKey("notification_history_retention_hours")
        val DeveloperOptionsEnabled = booleanPreferencesKey("developer_options_enabled")
    }

    val settings: Flow<SmartIslandSettings> = context.smartIslandDataStore.data
        .catch { error ->
            if (error is IOException) {
                Log.e(TAG, "Unable to read settings; using safe defaults", error)
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            val defaults = SmartIslandSettings.Default
            val legacyWidgetIds = prefs[Keys.WidgetIds]
                ?.split(',')
                ?.mapNotNull { it.toIntOrNull() }
                ?.filter { it > 0 }
                ?.distinct()
                .orEmpty()
            val widgetPages = prefs[Keys.WidgetPages]
                ?.split('|')
                ?.map { page ->
                    page.split(',').mapNotNull { it.toIntOrNull() }
                        .filter { it > 0 }
                        .distinct()
                        .take(MAX_WIDGETS_PER_PAGE)
                }
                ?.filter { it.isNotEmpty() }
                ?.take(MAX_WIDGET_PAGES)
                ?.takeIf { it.isNotEmpty() }
                ?: legacyWidgetIds.map { listOf(it) }
            val widgetIds = widgetPages.flatten()
            val widgetLayouts = prefs[Keys.WidgetLayouts]
                ?.split(',')
                ?.mapNotNull { entry ->
                    val id = entry.substringBefore(':').toIntOrNull() ?: return@mapNotNull null
                    if (id !in widgetIds) return@mapNotNull null
                    id to WidgetLayoutSpec.decode(entry.substringAfter(':', ""))
                }
                ?.toMap()
                .orEmpty()
            val storedTabs = prefs[Keys.IslandTabOrder]
                ?.split(',')
                ?.filter { IslandHomeTab.fromId(it) != null }
                ?.distinct()
                .orEmpty()
            val islandTabOrder = (storedTabs + IslandHomeTab.defaultOrder)
                .distinct()
                .filter { IslandHomeTab.fromId(it) != null }
            SmartIslandSettings(
                enabled = prefs[Keys.Enabled] ?: defaults.enabled,
                width = validDimension(
                    prefs[Keys.Width],
                    defaults.width,
                    SmartIslandSettings.MIN_WIDTH,
                    SmartIslandSettings.MAX_WIDTH
                ),
                height = validDimension(
                    prefs[Keys.Height],
                    defaults.height,
                    SmartIslandSettings.MIN_HEIGHT,
                    SmartIslandSettings.MAX_HEIGHT
                ),
                xOffset = validDimension(
                    prefs[Keys.XOffset],
                    defaults.xOffset,
                    SmartIslandSettings.MIN_X_OFFSET,
                    SmartIslandSettings.MAX_X_OFFSET
                ),
                yOffset = validDimension(
                    prefs[Keys.YOffset],
                    defaults.yOffset,
                    SmartIslandSettings.MIN_Y_OFFSET,
                    SmartIslandSettings.MAX_Y_OFFSET
                ),
                expandedPanelGap = validDimension(
                    prefs[Keys.ExpandedPanelGap],
                    defaults.expandedPanelGap,
                    SmartIslandSettings.MIN_EXPANDED_PANEL_GAP,
                    SmartIslandSettings.MAX_EXPANDED_PANEL_GAP
                ),
                cornerRadius = validDimension(
                    prefs[Keys.CornerRadius],
                    defaults.cornerRadius,
                    SmartIslandSettings.MIN_CORNER_RADIUS,
                    SmartIslandSettings.MAX_CORNER_RADIUS
                ),
                batteryColor = validColor(prefs[Keys.BatteryColor], defaults.batteryColor),
                notificationDotColor = validColor(
                    prefs[Keys.NotificationDotColor],
                    defaults.notificationDotColor
                ),
                musicVisualizerColor = validColor(
                    prefs[Keys.MusicVisualizerColor],
                    defaults.musicVisualizerColor
                ),
                hotspotColor = validColor(prefs[Keys.HotspotColor], defaults.hotspotColor),
                callColor = validColor(prefs[Keys.CallColor], defaults.callColor),
                liveActivityColor = validColor(prefs[Keys.LiveActivityColor], defaults.liveActivityColor),
                transferColor = validColor(prefs[Keys.TransferColor], defaults.transferColor),
                navigationColor = validColor(prefs[Keys.NavigationColor], defaults.navigationColor),
                bluetoothColor = validColor(prefs[Keys.BluetoothColor], defaults.bluetoothColor),
                flashlightColor = validColor(prefs[Keys.FlashlightColor], defaults.flashlightColor),
                screenRecordingColor = validColor(prefs[Keys.ScreenRecordingColor], defaults.screenRecordingColor),
                timerColor = validColor(prefs[Keys.TimerColor], defaults.timerColor),
                stopwatchColor = validColor(prefs[Keys.StopwatchColor], defaults.stopwatchColor),
                shortcutPackages = prefs[Keys.ShortcutPackages]
                    ?.asSequence()
                    ?.filter { it.isNotBlank() && it.length <= MAX_PACKAGE_NAME_LENGTH }
                    ?.take(MAX_SHORTCUTS)
                    ?.toSet()
                    ?: defaults.shortcutPackages,
                showRecentApps = prefs[Keys.ShowRecentApps] ?: defaults.showRecentApps,
                preferWindowedShortcutLaunch = prefs[Keys.PreferWindowedShortcutLaunch]
                    ?: defaults.preferWindowedShortcutLaunch,
                longPressShortcutOpensSplitScreen = prefs[Keys.LongPressShortcutOpensSplitScreen]
                    ?: defaults.longPressShortcutOpensSplitScreen,
                collapseIslandAfterAppLaunch = prefs[Keys.CollapseIslandAfterAppLaunch]
                    ?: defaults.collapseIslandAfterAppLaunch,
                autoCollapseDelaySeconds = prefs[Keys.AutoCollapseDelaySeconds]
                    ?.takeIf { it in VALID_AUTO_COLLAPSE_DELAYS }
                    ?: defaults.autoCollapseDelaySeconds,
                showNotificationPagePills = prefs[Keys.ShowNotificationPagePills]
                    ?: defaults.showNotificationPagePills,
                enableExperimentalWindowControls = prefs[Keys.EnableExperimentalWindowControls]
                    ?: defaults.enableExperimentalWindowControls,
                widgetIds = widgetIds.ifEmpty { defaults.widgetIds },
                widgetPages = widgetPages.ifEmpty { defaults.widgetPages },
                widgetLayouts = widgetLayouts,
                widgetPageHeightPercent = prefs[Keys.WidgetPageHeightPercent]
                    ?.takeIf { it.isFinite() }
                    ?.let { stored ->
                        if (stored <= 0f) 0f else stored.coerceIn(
                            SmartIslandSettings.MIN_WIDGET_PAGE_HEIGHT_PERCENT,
                            SmartIslandSettings.MAX_WIDGET_PAGE_HEIGHT_PERCENT
                        )
                    }
                    ?: defaults.widgetPageHeightPercent,
                islandTabOrder = islandTabOrder,
                reopenLastIslandTab = prefs[Keys.ReopenLastIslandTab] ?: defaults.reopenLastIslandTab,
                welcomeDialogShown = prefs[Keys.WelcomeDialogShown] ?: defaults.welcomeDialogShown,
                showOnLockScreen = prefs[Keys.ShowOnLockScreen] ?: defaults.showOnLockScreen,
                lockScreenPrivacy = prefs[Keys.LockScreenPrivacy]
                    ?.takeIf { it in VALID_LOCK_SCREEN_PRIVACY_VALUES }
                    ?: defaults.lockScreenPrivacy,
                showNotificationActions = prefs[Keys.ShowNotificationActions]
                    ?: defaults.showNotificationActions,
                notificationSwipeUpAction = NotificationSwipeAction.fromStored(
                    prefs[Keys.NotificationSwipeUpAction]
                ).storedValue,
                notificationSwipeUpAppOverrides = decodeSwipeOverrides(
                    prefs[Keys.NotificationSwipeUpAppOverrides]
                ),
                notificationSwipeUpConversationOverrides = decodeSwipeOverrides(
                    prefs[Keys.NotificationSwipeUpConversationOverrides]
                ),
                hideFromNotificationShade = prefs[Keys.HideFromNotificationShade]
                    ?: defaults.hideFromNotificationShade,
                liveActivitiesEnabled = prefs[Keys.LiveActivitiesEnabled]
                    ?: defaults.liveActivitiesEnabled,
                navigationEnabled = prefs[Keys.NavigationEnabled]
                    ?: defaults.navigationEnabled,
                mediaNotificationsEnabled = prefs[Keys.MediaNotificationsEnabled]
                    ?: defaults.mediaNotificationsEnabled,
                disabledNotificationPackages = prefs[Keys.DisabledNotificationPackages]
                    ?.asSequence()
                    ?.filter { it.isNotBlank() && it.length <= MAX_PACKAGE_NAME_LENGTH }
                    ?.toSet()
                    ?: defaults.disabledNotificationPackages,
                allowedNotificationPackages = prefs[Keys.AllowedNotificationPackages]
                    ?.asSequence()
                    ?.filter { it.isNotBlank() && it.length <= MAX_PACKAGE_NAME_LENGTH }
                    ?.toSet()
                    ?: defaults.allowedNotificationPackages,
                // The former allowlist/learning switch was confusing.  Keep its stored value
                // only for backwards-compatible parsing; filtering is now always allow-all
                // with explicit exclusions.
                useNotificationAllowlist = false,
                showNotificationBlockButton = prefs[Keys.ShowNotificationBlockButton]
                    ?: defaults.showNotificationBlockButton,
                disabledSoundPackages = prefs[Keys.DisabledSoundPackages]
                    ?.asSequence()
                    ?.filter { pkg -> pkg.isNotBlank() && pkg.length <= MAX_PACKAGE_NAME_LENGTH }
                    ?.toSet()
                    ?: defaults.disabledSoundPackages,
                hideWhenIdle = prefs[Keys.HideWhenIdle] ?: defaults.hideWhenIdle,
                autoExpandOnNotification = prefs[Keys.AutoExpandOnNotification] ?: defaults.autoExpandOnNotification,
                enableShadow = prefs[Keys.EnableShadow] ?: defaults.enableShadow,
                enableMusicArtworkBackground = prefs[Keys.EnableMusicArtworkBackground] ?: defaults.enableMusicArtworkBackground,
                deviceType = prefs[Keys.DeviceType] ?: defaults.deviceType,
                allowNetworkChecks = prefs[Keys.AllowNetworkChecks] ?: defaults.allowNetworkChecks,
                enableNotificationHistory = prefs[Keys.EnableNotificationHistory] ?: defaults.enableNotificationHistory,
                notificationHistoryRetentionHours = prefs[Keys.NotificationHistoryRetentionHours] ?: defaults.notificationHistoryRetentionHours,
                developerOptionsEnabled = prefs[Keys.DeveloperOptionsEnabled] ?: defaults.developerOptionsEnabled
            )
        }

    suspend fun setDeviceType(value: String) = editSafely { it[Keys.DeviceType] = value }
    suspend fun setEnabled(value: Boolean) = editSafely { it[Keys.Enabled] = value }
    suspend fun setEnableShadow(value: Boolean) = editSafely { it[Keys.EnableShadow] = value }
    suspend fun setReopenLastIslandTab(value: Boolean) = editSafely { it[Keys.ReopenLastIslandTab] = value }
    suspend fun setEnableMusicArtworkBackground(value: Boolean) = editSafely { it[Keys.EnableMusicArtworkBackground] = value }
    suspend fun setWidth(value: Float) = editSafely {
        it[Keys.Width] = validDimension(
            value,
            SmartIslandSettings.Default.width,
            SmartIslandSettings.MIN_WIDTH,
            SmartIslandSettings.MAX_WIDTH
        )
    }
    suspend fun setHeight(value: Float) = editSafely {
        it[Keys.Height] = validDimension(
            value,
            SmartIslandSettings.Default.height,
            SmartIslandSettings.MIN_HEIGHT,
            SmartIslandSettings.MAX_HEIGHT
        )
    }
    suspend fun setXOffset(value: Float) = editSafely {
        it[Keys.XOffset] = validDimension(
            value,
            SmartIslandSettings.Default.xOffset,
            SmartIslandSettings.MIN_X_OFFSET,
            SmartIslandSettings.MAX_X_OFFSET
        )
    }
    suspend fun setYOffset(value: Float) = editSafely {
        it[Keys.YOffset] = validDimension(
            value,
            SmartIslandSettings.Default.yOffset,
            SmartIslandSettings.MIN_Y_OFFSET,
            SmartIslandSettings.MAX_Y_OFFSET
        )
    }
    suspend fun setExpandedPanelGap(value: Float) = editSafely {
        it[Keys.ExpandedPanelGap] = validDimension(
            value,
            SmartIslandSettings.Default.expandedPanelGap,
            SmartIslandSettings.MIN_EXPANDED_PANEL_GAP,
            SmartIslandSettings.MAX_EXPANDED_PANEL_GAP
        )
    }
    suspend fun setPosition(
        width: Float,
        height: Float,
        xOffset: Float,
        yOffset: Float
    ) = editSafely {
        it[Keys.Width] = validDimension(width, SmartIslandSettings.Default.width, SmartIslandSettings.MIN_WIDTH, SmartIslandSettings.MAX_WIDTH)
        it[Keys.Height] = validDimension(height, SmartIslandSettings.Default.height, SmartIslandSettings.MIN_HEIGHT, SmartIslandSettings.MAX_HEIGHT)
        it[Keys.XOffset] = validDimension(xOffset, SmartIslandSettings.Default.xOffset, SmartIslandSettings.MIN_X_OFFSET, SmartIslandSettings.MAX_X_OFFSET)
        it[Keys.YOffset] = validDimension(yOffset, SmartIslandSettings.Default.yOffset, SmartIslandSettings.MIN_Y_OFFSET, SmartIslandSettings.MAX_Y_OFFSET)
    }
    suspend fun setCornerRadius(value: Float) = editSafely {
        it[Keys.CornerRadius] = validDimension(
            value,
            SmartIslandSettings.Default.cornerRadius,
            SmartIslandSettings.MIN_CORNER_RADIUS,
            SmartIslandSettings.MAX_CORNER_RADIUS
        )
    }
    suspend fun setBatteryColor(value: Long) = editSafely {
        it[Keys.BatteryColor] = validColor(value, SmartIslandSettings.Default.batteryColor)
    }
    suspend fun setNotificationDotColor(value: Long) = editSafely {
        it[Keys.NotificationDotColor] = validColor(
            value,
            SmartIslandSettings.Default.notificationDotColor
        )
    }
    suspend fun setMusicVisualizerColor(value: Long) = editSafely {
        it[Keys.MusicVisualizerColor] = validColor(
            value,
            SmartIslandSettings.Default.musicVisualizerColor
        )
    }
    suspend fun setHotspotColor(value: Long) = editSafely {
        it[Keys.HotspotColor] = validColor(value, SmartIslandSettings.Default.hotspotColor)
    }
    suspend fun setCallColor(value: Long) = editSafely {
        it[Keys.CallColor] = validColor(value, SmartIslandSettings.Default.callColor)
    }
    suspend fun setLiveActivityColor(value: Long) = editSafely {
        it[Keys.LiveActivityColor] = validColor(value, SmartIslandSettings.Default.liveActivityColor)
    }
    suspend fun setTransferColor(value: Long) = editSafely {
        it[Keys.TransferColor] = validColor(value, SmartIslandSettings.Default.transferColor)
    }
    suspend fun setNavigationColor(value: Long) = editSafely {
        it[Keys.NavigationColor] = validColor(value, SmartIslandSettings.Default.navigationColor)
    }
    suspend fun setBluetoothColor(value: Long) = editSafely {
        it[Keys.BluetoothColor] = validColor(value, SmartIslandSettings.Default.bluetoothColor)
    }
    suspend fun setFlashlightColor(value: Long) = editSafely {
        it[Keys.FlashlightColor] = validColor(value, SmartIslandSettings.Default.flashlightColor)
    }
    suspend fun setScreenRecordingColor(value: Long) = editSafely {
        it[Keys.ScreenRecordingColor] = validColor(value, SmartIslandSettings.Default.screenRecordingColor)
    }
    suspend fun setTimerColor(value: Long) = editSafely {
        it[Keys.TimerColor] = validColor(value, SmartIslandSettings.Default.timerColor)
    }
    suspend fun setStopwatchColor(value: Long) = editSafely {
        it[Keys.StopwatchColor] = validColor(value, SmartIslandSettings.Default.stopwatchColor)
    }
    suspend fun setShortcutPackages(value: Set<String>) = editSafely {
        it[Keys.ShortcutPackages] = value
            .asSequence()
            .filter { packageName ->
                packageName.isNotBlank() && packageName.length <= MAX_PACKAGE_NAME_LENGTH
            }
            .take(MAX_SHORTCUTS)
            .toSet()
    }
    suspend fun setShowRecentApps(value: Boolean) = editSafely {
        it[Keys.ShowRecentApps] = value
    }
    suspend fun setPreferWindowedShortcutLaunch(value: Boolean) = editSafely {
        it[Keys.PreferWindowedShortcutLaunch] = value
    }
    suspend fun setLongPressShortcutOpensSplitScreen(value: Boolean) = editSafely {
        it[Keys.LongPressShortcutOpensSplitScreen] = value
    }
    suspend fun setCollapseIslandAfterAppLaunch(value: Boolean) = editSafely {
        it[Keys.CollapseIslandAfterAppLaunch] = value
    }
    suspend fun setAutoCollapseDelaySeconds(value: Int) = editSafely {
        it[Keys.AutoCollapseDelaySeconds] = value.takeIf { seconds ->
            seconds in VALID_AUTO_COLLAPSE_DELAYS
        } ?: SmartIslandSettings.Default.autoCollapseDelaySeconds
    }
    suspend fun setShowNotificationPagePills(value: Boolean) = editSafely {
        it[Keys.ShowNotificationPagePills] = value
    }
    suspend fun setEnableExperimentalWindowControls(value: Boolean) = editSafely {
        it[Keys.EnableExperimentalWindowControls] = value
    }
    suspend fun setWidgetIds(value: List<Int>) = editSafely {
        val ids = value.asSequence().filter { id -> id > 0 }.distinct().toList()
        it[Keys.WidgetIds] = ids.joinToString(",")
        it[Keys.WidgetPages] = ids.joinToString("|")
    }
    suspend fun setWidgetPages(value: List<List<Int>>) = editSafely {
        val pages = value.asSequence()
            .map { page -> page.asSequence().filter { id -> id > 0 }.distinct().take(MAX_WIDGETS_PER_PAGE).toList() }
            .filter { page -> page.isNotEmpty() }
            .take(MAX_WIDGET_PAGES)
            .toList()
        it[Keys.WidgetPages] = pages.joinToString("|") { page -> page.joinToString(",") }
        it[Keys.WidgetIds] = pages.flatten().distinct().joinToString(",")
        val retainedIds = pages.flatten().toSet()
        it[Keys.WidgetLayouts] = it[Keys.WidgetLayouts]
            ?.split(',')
            ?.filter { entry -> entry.substringBefore(':').toIntOrNull() in retainedIds }
            ?.joinToString(",")
            .orEmpty()
    }
    suspend fun setWidgetLayout(id: Int, value: WidgetLayoutSpec) = editSafely { prefs ->
        if (id <= 0) return@editSafely
        val layouts = prefs[Keys.WidgetLayouts]
            ?.split(',')
            ?.mapNotNull { entry ->
                entry.substringBefore(':').toIntOrNull()?.let { widgetId -> widgetId to entry.substringAfter(':', "") }
            }
            ?.toMap()
            ?.toMutableMap()
            ?: mutableMapOf()
        layouts[id] = value.encode()
        prefs[Keys.WidgetLayouts] = layouts.entries.joinToString(",") { (widgetId, spec) -> "$widgetId:$spec" }
    }
    suspend fun setWidgetPageHeightPercent(value: Float) = editSafely { prefs ->
        prefs[Keys.WidgetPageHeightPercent] = if (value <= 0f) {
            0f
        } else {
            value.coerceIn(
                SmartIslandSettings.MIN_WIDGET_PAGE_HEIGHT_PERCENT,
                SmartIslandSettings.MAX_WIDGET_PAGE_HEIGHT_PERCENT
            )
        }
    }
    suspend fun setIslandTabOrder(value: List<String>) = editSafely {
        val order = (value + IslandHomeTab.defaultOrder)
            .distinct()
            .filter { id -> IslandHomeTab.fromId(id) != null }
        it[Keys.IslandTabOrder] = order.joinToString(",")
    }
    suspend fun setWelcomeDialogShown(value: Boolean) = editSafely {
        it[Keys.WelcomeDialogShown] = value
    }

    /**
     * Reads the REAL persisted value (awaits the first on-disk emission) instead of
     * relying on the SmartIslandSettings.Default placeholder that State flows emit on the
     * first frame. Used to decide whether the welcome dialog should show.
     */
    suspend fun isWelcomeDialogShown(): Boolean = settings.first().welcomeDialogShown

    suspend fun setShowOnLockScreen(value: Boolean) = editSafely {
        it[Keys.ShowOnLockScreen] = value
    }
    suspend fun setLockScreenPrivacy(value: String) = editSafely {
        it[Keys.LockScreenPrivacy] = value.takeIf { privacy ->
            privacy in VALID_LOCK_SCREEN_PRIVACY_VALUES
        } ?: SmartIslandSettings.Default.lockScreenPrivacy
    }
    suspend fun setShowNotificationActions(value: Boolean) = editSafely {
        it[Keys.ShowNotificationActions] = value
    }
    suspend fun setNotificationSwipeUpAction(value: NotificationSwipeAction) = editSafely {
        it[Keys.NotificationSwipeUpAction] = value.storedValue
    }
    suspend fun setNotificationSwipeUpAppOverride(packageName: String, value: NotificationSwipeAction?) =
        editSafely { prefs ->
            val overrides = decodeSwipeOverrides(prefs[Keys.NotificationSwipeUpAppOverrides]).toMutableMap()
            if (value == null) overrides.remove(packageName) else overrides[packageName] = value.storedValue
            prefs[Keys.NotificationSwipeUpAppOverrides] = encodeSwipeOverrides(overrides)
        }
    suspend fun setNotificationSwipeUpConversationOverride(scopeKey: String, value: NotificationSwipeAction?) =
        editSafely { prefs ->
            val overrides = decodeSwipeOverrides(prefs[Keys.NotificationSwipeUpConversationOverrides]).toMutableMap()
            if (value == null) overrides.remove(scopeKey) else overrides[scopeKey] = value.storedValue
            prefs[Keys.NotificationSwipeUpConversationOverrides] = encodeSwipeOverrides(overrides)
        }
    suspend fun resetNotificationSwipeOverrides() = editSafely { prefs ->
        prefs.remove(Keys.NotificationSwipeUpAppOverrides)
        prefs.remove(Keys.NotificationSwipeUpConversationOverrides)
    }
    suspend fun setHideFromNotificationShade(value: Boolean) = editSafely {
        it[Keys.HideFromNotificationShade] = value
    }
    suspend fun setLiveActivitiesEnabled(value: Boolean) = editSafely {
        it[Keys.LiveActivitiesEnabled] = value
    }
    suspend fun setNavigationEnabled(value: Boolean) = editSafely {
        it[Keys.NavigationEnabled] = value
    }
    suspend fun setMediaNotificationsEnabled(value: Boolean) = editSafely {
        it[Keys.MediaNotificationsEnabled] = value
    }
    suspend fun setDisabledNotificationPackages(value: Set<String>) = editSafely {
        it[Keys.DisabledNotificationPackages] = value
            .asSequence()
            .filter { pkg -> pkg.isNotBlank() && pkg.length <= MAX_PACKAGE_NAME_LENGTH }
            .toSet()
    }
    suspend fun setAllowedNotificationPackages(value: Set<String>) = editSafely {
        it[Keys.AllowedNotificationPackages] = value
            .asSequence()
            .filter { pkg -> pkg.isNotBlank() && pkg.length <= MAX_PACKAGE_NAME_LENGTH }
            .toSet()
    }
    @Suppress("UNUSED_PARAMETER")
    suspend fun setUseNotificationAllowlist(value: Boolean) = editSafely {
        // Migration cleanup: a legacy allowlist must never silently suppress notifications.
        it[Keys.UseNotificationAllowlist] = false
    }
    suspend fun setShowNotificationBlockButton(value: Boolean) = editSafely {
        it[Keys.ShowNotificationBlockButton] = value
    }
    suspend fun setDisabledSoundPackages(value: Set<String>) = editSafely {
        it[Keys.DisabledSoundPackages] = value
            .asSequence()
            .filter { pkg -> pkg.isNotBlank() && pkg.length <= MAX_PACKAGE_NAME_LENGTH }
            .toSet()
    }
    suspend fun setHideWhenIdle(value: Boolean) = editSafely {
        it[Keys.HideWhenIdle] = value
    }
    suspend fun setAutoExpandOnNotification(value: Boolean) = editSafely {
        it[Keys.AutoExpandOnNotification] = value
    }
    suspend fun setAllowNetworkChecks(value: Boolean) = editSafely {
        it[Keys.AllowNetworkChecks] = value
    }
    suspend fun setEnableNotificationHistory(value: Boolean) = editSafely {
        it[Keys.EnableNotificationHistory] = value
    }
    suspend fun setNotificationHistoryRetentionHours(value: Int) = editSafely {
        it[Keys.NotificationHistoryRetentionHours] = value
    }
    suspend fun setDeveloperOptionsEnabled(value: Boolean) = editSafely {
        it[Keys.DeveloperOptionsEnabled] = value
    }

    suspend fun resetPosition() = editSafely {
        it[Keys.Width] = SmartIslandSettings.Default.width
        it[Keys.Height] = SmartIslandSettings.Default.height
        it[Keys.XOffset] = SmartIslandSettings.Default.xOffset
        it[Keys.YOffset] = SmartIslandSettings.Default.yOffset
        it[Keys.ExpandedPanelGap] = SmartIslandSettings.Default.expandedPanelGap
        it[Keys.CornerRadius] = SmartIslandSettings.Default.cornerRadius
    }

    private suspend fun editSafely(transform: suspend (MutablePreferences) -> Unit) {
        try {
            context.smartIslandDataStore.edit(transform)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e(TAG, "Unable to persist settings", error)
        }
    }

    private fun validDimension(
        value: Float?,
        fallback: Float,
        min: Float,
        max: Float
    ): Float = value?.takeIf { it.isFinite() }?.coerceIn(min, max) ?: fallback

    private fun validColor(value: Long?, fallback: Long): Long =
        value?.takeIf { it != 0L } ?: fallback

    private fun decodeSwipeOverrides(entries: Set<String>?): Map<String, String> =
        entries.orEmpty().mapNotNull { entry ->
            val separator = entry.indexOf(OVERRIDE_SEPARATOR)
            if (separator <= 0) return@mapNotNull null
            val key = entry.substring(0, separator).takeIf { it.length <= MAX_OVERRIDE_KEY_LENGTH }
                ?: return@mapNotNull null
            val action = NotificationSwipeAction.fromStored(entry.substring(separator + 1)).storedValue
            key to action
        }.toMap()

    private fun encodeSwipeOverrides(overrides: Map<String, String>): Set<String> =
        overrides.mapNotNullTo(mutableSetOf()) { (key, value) ->
            key.takeIf { it.isNotBlank() && it.length <= MAX_OVERRIDE_KEY_LENGTH }
                ?.let { "$it$OVERRIDE_SEPARATOR${NotificationSwipeAction.fromStored(value).storedValue}" }
        }

    private companion object {
        const val TAG = "SmartIslandSettings"
        const val MAX_SHORTCUTS = 8
        const val MAX_WIDGETS_PER_PAGE = 3
        const val MAX_WIDGET_PAGES = 12
        const val MAX_PACKAGE_NAME_LENGTH = 255
        const val MAX_OVERRIDE_KEY_LENGTH = 768
        const val OVERRIDE_SEPARATOR = '\t'
        const val MIN_ARGB_COLOR = 0x01000000L
        const val MAX_ARGB_COLOR = 0xFFFFFFFFL
        const val ALPHA_SHIFT = 24
        val VALID_LOCK_SCREEN_PRIVACY_VALUES = setOf("AppIconOnly", "FullContent")
        val VALID_AUTO_COLLAPSE_DELAYS = setOf(0, 5, 10, 20, 30)
    }
}
