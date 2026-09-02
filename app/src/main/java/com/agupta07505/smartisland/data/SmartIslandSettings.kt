/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.data

data class SmartIslandSettings(
    val enabled: Boolean = false,
    val width: Float = 112f,
    val height: Float = 34f,
    val xOffset: Float = 0f,
    val yOffset: Float = 12f,
    /** Extra clearance between the camera pill and expanded Island content. */
    val expandedPanelGap: Float = 0f,
    val cornerRadius: Float = 22f,
    val batteryColor: Long = 0xFF10B981L,
    val notificationDotColor: Long = 0xFF2563EBL,
    val musicVisualizerColor: Long = 0xFFFF6B9AL,
    val hotspotColor: Long = 0xFFF59E0BL,
    val callColor: Long = 0xFF22C55EL,
    val liveActivityColor: Long = 0xFF8B5CF6L,
    val transferColor: Long = 0xFF06B6D4L,
    val navigationColor: Long = 0xFF10B981L,
    val bluetoothColor: Long = 0xFF2563EBL,
    val flashlightColor: Long = 0xFFF59E0BL,
    val screenRecordingColor: Long = 0xFFEF4444L,
    val timerColor: Long = 0xFFF59E0BL,
    val stopwatchColor: Long = 0xFF06B6D4L,
    val shortcutPackages: Set<String> = emptySet(),
    val showRecentApps: Boolean = false,
    val preferWindowedShortcutLaunch: Boolean = true,
    val longPressShortcutOpensSplitScreen: Boolean = true,
    val collapseIslandAfterAppLaunch: Boolean = true,
    val autoCollapseDelaySeconds: Int = 5,
    val showNotificationPagePills: Boolean = true,
    val enableExperimentalWindowControls: Boolean = true,
    val widgetIds: List<Int> = emptyList(),
    val widgetPages: List<List<Int>> = emptyList(),
    val widgetLayouts: Map<Int, WidgetLayoutSpec> = emptyMap(),
    /** 0 keeps content-driven sizing; otherwise percentage of available screen height. */
    val widgetPageHeightPercent: Float = 0f,
    val islandTabOrder: List<String> = IslandHomeTab.defaultOrder,
    val reopenLastIslandTab: Boolean = true,
    val welcomeDialogShown: Boolean = false,
    val showOnLockScreen: Boolean = false,
    val lockScreenPrivacy: String = "AppIconOnly",
    val showNotificationActions: Boolean = true,
    val notificationSwipeUpAction: String = NotificationSwipeAction.Dismiss.storedValue,
    val notificationSwipeUpAppOverrides: Map<String, String> = emptyMap(),
    val notificationSwipeUpConversationOverrides: Map<String, String> = emptyMap(),
    val hideFromNotificationShade: Boolean = true,
    val liveActivitiesEnabled: Boolean = true,
    val navigationEnabled: Boolean = true,
    val mediaNotificationsEnabled: Boolean = true,
    val disabledNotificationPackages: Set<String> = emptySet(),
    /** Legacy storage retained for a safe settings migration; it no longer controls filtering. */
    val allowedNotificationPackages: Set<String> = emptySet(),
    /** Smart Island now always starts from allow-all and uses disabledNotificationPackages only. */
    val useNotificationAllowlist: Boolean = false,
    val showNotificationBlockButton: Boolean = true,
    val disabledSoundPackages: Set<String> = emptySet(),
    val hideWhenIdle: Boolean = false,
    val autoExpandOnNotification: Boolean = true,
    val enableShadow: Boolean = true,
    val enableMusicArtworkBackground: Boolean = true,
    val deviceType: String = "AUTO",
    val allowNetworkChecks: Boolean = true,
    val enableNotificationHistory: Boolean = false,
    val notificationHistoryRetentionHours: Int = 72,
    val developerOptionsEnabled: Boolean = false
) {
    companion object {
        val Default = SmartIslandSettings()

        const val MIN_WIDTH = 76f
        const val MAX_WIDTH = 180f
        const val MIN_HEIGHT = 24f
        const val MAX_HEIGHT = 60f
        const val MIN_X_OFFSET = -140f
        const val MAX_X_OFFSET = 140f
        const val MIN_Y_OFFSET = 0f
        const val MAX_Y_OFFSET = 80f
        // Negative values bring the expanded panel closer to the camera pill.
        const val MIN_EXPANDED_PANEL_GAP = -32f
        const val MAX_EXPANDED_PANEL_GAP = 80f
        const val MIN_WIDGET_PAGE_HEIGHT_PERCENT = 30f
        const val MAX_WIDGET_PAGE_HEIGHT_PERCENT = 80f
        const val DEFAULT_WIDGET_PAGE_HEIGHT_PERCENT = 60f
        const val MIN_CORNER_RADIUS = 8f
        const val MAX_CORNER_RADIUS = 40f
    }
}
