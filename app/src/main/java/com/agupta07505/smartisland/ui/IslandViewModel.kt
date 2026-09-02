/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.agupta07505.smartisland.data.INotificationRepository
import com.agupta07505.smartisland.data.SmartIslandCommand
import com.agupta07505.smartisland.data.SmartIslandSettings
import com.agupta07505.smartisland.data.SmartIslandSettingsRepository
import com.agupta07505.smartisland.data.NotificationSwipeAction
import com.agupta07505.smartisland.data.swipeUpActionFor
import com.agupta07505.smartisland.model.IslandMode
import com.agupta07505.smartisland.model.IslandNotification
import com.agupta07505.smartisland.util.runSuspendCatchingLogged
import com.agupta07505.smartisland.util.SwipeActionSuggestionManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class IslandViewModel(
    private val settingsRepo: SmartIslandSettingsRepository,
    val notificationRepo: INotificationRepository,
    private val appContext: Context? = null
) : ViewModel() {

    val settings = settingsRepo.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SmartIslandSettings.Default
    )

    val notifications = notificationRepo.notifications
    val foregroundPackage = MutableStateFlow<String?>(null)

    val visibleNotifications: StateFlow<List<IslandNotification>> = combine(
        notifications,
        foregroundPackage
    ) { list, fgPkg ->
        if (fgPkg.isNullOrEmpty()) {
            list.sortedByDescending { it.isPinned }
        } else {
            list.filterNot { notif ->
                notif.mode == IslandMode.Music && notif.packageName == fgPkg
            }.sortedByDescending { it.isPinned }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val expanded = MutableStateFlow(false)
    val selectedIndex = MutableStateFlow(0)
    val isLocked = MutableStateFlow(false)
    val isInputActive = MutableStateFlow(false)
    val actionFeedback = MutableStateFlow<String?>(null)
    /** Most recent ban can be reverted from the Island for a few seconds. */
    val pendingBanUndoPackage = MutableStateFlow<String?>(null)

    val mode: StateFlow<IslandMode> = combine(visibleNotifications, selectedIndex) { list, idx ->
        list.getOrNull(idx)?.mode ?: IslandMode.Empty
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = IslandMode.Empty
    )

    private var autoCollapseJob: Job? = null
    private var actionFeedbackJob: Job? = null
    private var banUndoJob: Job? = null

    init {
        viewModelScope.launch {
            runSuspendCatchingLogged(TAG, "Notifications collector failed") {
                visibleNotifications.collect { list ->
                    selectedIndex.update { currentSelected ->
                        currentSelected.coerceIn(0, (list.size - 1).coerceAtLeast(0))
                    }
                }
            }
        }
        viewModelScope.launch {
            runSuspendCatchingLogged(TAG, "Auto-expand collector failed") {
                notificationRepo.autoExpandEvent.collect { key ->
                    val list = visibleNotifications.value
                    val index = list.indexOfFirst { it.key == key }
                    if (index >= 0) {
                        selectedIndex.value = index
                        expand()
                    }
                }
            }
        }
        viewModelScope.launch {
            runSuspendCatchingLogged(TAG, "Timer-reset collector failed") {
                notificationRepo.resetTimerEvent.collect {
                    resetAutoCollapseTimer()
                }
            }
        }
        viewModelScope.launch {
            runSuspendCatchingLogged(TAG, "Expanded-state collector failed") {
                expanded.collect { isExpanded ->
                    if (isExpanded) {
                        if (!isInputActive.value) {
                            startAutoCollapseTimer()
                        }
                    } else {
                        stopAutoCollapseTimer()
                        isInputActive.value = false
                    }
                }
            }
        }
        viewModelScope.launch {
            runSuspendCatchingLogged(TAG, "Input-active collector failed") {
                isInputActive.collect { active ->
                    if (active) {
                        stopAutoCollapseTimer()
                    } else if (expanded.value) {
                        startAutoCollapseTimer()
                    }
                }
            }
        }
        viewModelScope.launch {
            runSuspendCatchingLogged(TAG, "Auto-collapse setting collector failed") {
                var previousDelay = settings.value.autoCollapseDelaySeconds
                settings.collect { currentSettings ->
                    if (currentSettings.autoCollapseDelaySeconds != previousDelay) {
                        previousDelay = currentSettings.autoCollapseDelaySeconds
                        if (expanded.value) startAutoCollapseTimer()
                    }
                }
            }
        }
    }

    fun expand() {
        expanded.value = true
    }

    fun collapse() {
        isInputActive.value = false
        expanded.value = false
    }

    fun setInputActive(active: Boolean) {
        if (isInputActive.value != active) {
            isInputActive.value = active
        }
    }

    private var lastToggleTimeMs = 0L

    fun toggleExpanded() {
        val now = System.currentTimeMillis()
        if (now - lastToggleTimeMs < 350L) return
        lastToggleTimeMs = now
        expanded.update { !it }
    }

    private fun startAutoCollapseTimer() {
        autoCollapseJob?.cancel()
        if (isInputActive.value) return
        val delaySeconds = settings.value.autoCollapseDelaySeconds
        if (delaySeconds <= 0) {
            autoCollapseJob = null
            return
        }
        autoCollapseJob = viewModelScope.launch {
            delay(delaySeconds * 1000L)
            collapse()
        }
    }

    private fun stopAutoCollapseTimer() {
        autoCollapseJob?.cancel()
        autoCollapseJob = null
    }

    fun resetAutoCollapseTimer() {
        if (expanded.value) {
            startAutoCollapseTimer()
        }
    }

    fun setSelectedNotificationIndex(index: Int) {
        val list = visibleNotifications.value
        if (index in list.indices) {
            selectedIndex.value = index
            resetAutoCollapseTimer()
        }
    }

    fun dismissCurrentNotification() {
        val list = visibleNotifications.value
        val index = selectedIndex.value
        if (index in list.indices) {
            dismissNotification(list[index].key)
        }
    }

    /** Dismisses exactly the card that initiated a gesture, even if the list changes mid-animation. */
    fun dismissNotification(key: String) {
        val list = visibleNotifications.value
        val index = list.indexOfFirst { it.key == key }
        if (index >= 0) {
            val hasNextNotification = list.size > 1
            if (hasNextNotification && selectedIndex.value >= list.lastIndex) {
                selectedIndex.value = (list.lastIndex - 1).coerceAtLeast(0)
            }
            notificationRepo.removeNotification(key)
            notificationRepo.sendCommand(SmartIslandCommand.CancelNotification(key))
            if (hasNextNotification) {
                resetAutoCollapseTimer()
                return
            }
        }
        collapse()
    }

    /** Executes the configured semantic action and returns the action actually performed. */
    fun swipeUpNotification(key: String): NotificationSwipeAction {
        val notification = visibleNotifications.value.firstOrNull { it.key == key }
            ?: return NotificationSwipeAction.Dismiss
        val configured = settings.value.swipeUpActionFor(notification)
        if (configured == NotificationSwipeAction.MarkRead) {
            val markRead = notification.actionIntents.firstOrNull { it.isMarkAsRead && it.pendingIntent != null }
            if (markRead != null) {
                val sent = runCatching { markRead.pendingIntent?.send() }.isSuccess
                if (sent) {
                    completeNotificationAction(key, "Lu", learnFromAction = false)
                    return NotificationSwipeAction.MarkRead
                }
            }
        }
        dismissNotification(key)
        return NotificationSwipeAction.Dismiss
    }

    fun completeNotificationAction(
        key: String,
        feedback: String? = null,
        learnFromAction: Boolean = true
    ) {
        val list = visibleNotifications.value
        val completedNotification = list.firstOrNull { it.key == key }
        val removedIndex = list.indexOfFirst { it.key == key }
        val hasNextNotification = list.any { it.key != key }
        if (removedIndex >= 0 && selectedIndex.value >= list.lastIndex && hasNextNotification) {
            selectedIndex.value = (list.lastIndex - 1).coerceAtLeast(0)
        }
        notificationRepo.removeNotification(key)
        notificationRepo.sendCommand(SmartIslandCommand.CancelNotification(key))
        if (learnFromAction && feedback == "Lu" && completedNotification != null && appContext != null) {
            SwipeActionSuggestionManager.recordManualMarkRead(
                appContext,
                completedNotification,
                settings.value,
                notificationRepo
            )
        }
        if (hasNextNotification) {
            feedback?.let(::showActionFeedback)
            resetAutoCollapseTimer()
        } else {
            collapse()
        }
    }

    /**
     * Makes an app ineligible for the Island without cancelling its Android notifications.
     * The command is dispatched first so the listener updates its in-memory filter before the
     * next notification callback; DataStore then makes the decision durable across restarts.
     */
    fun banNotificationPackage(packageName: String) {
        if (packageName.isBlank()) return
        if (packageName in settings.value.disabledNotificationPackages) return
        val removed = visibleNotifications.value.any { it.packageName == packageName }
        notificationRepo.removeNotificationsForPackage(packageName)
        notificationRepo.sendCommand(SmartIslandCommand.BanNotificationPackage(packageName))
        viewModelScope.launch {
            settingsRepo.setDisabledNotificationPackages(
                settings.value.disabledNotificationPackages + packageName
            )
        }
        banUndoJob?.cancel()
        pendingBanUndoPackage.value = packageName
        banUndoJob = viewModelScope.launch {
            delay(BAN_UNDO_DURATION_MS)
            pendingBanUndoPackage.value = null
        }
        if (removed && visibleNotifications.value.isEmpty()) {
            collapse()
        } else if (removed) {
            showActionFeedback("Ignoré")
            resetAutoCollapseTimer()
        }
    }

    fun undoLastNotificationBan() {
        val packageName = pendingBanUndoPackage.value ?: return
        banUndoJob?.cancel()
        pendingBanUndoPackage.value = null
        notificationRepo.sendCommand(SmartIslandCommand.UnbanNotificationPackage(packageName))
        viewModelScope.launch {
            settingsRepo.setDisabledNotificationPackages(
                settings.value.disabledNotificationPackages - packageName
            )
        }
        showActionFeedback("App réactivée")
    }

    private fun showActionFeedback(message: String) {
        actionFeedbackJob?.cancel()
        actionFeedback.value = message
        actionFeedbackJob = viewModelScope.launch {
            delay(ACTION_FEEDBACK_DURATION_MS)
            actionFeedback.value = null
        }
    }

    fun toggleNotificationPinned(key: String) {
        val notification = visibleNotifications.value.firstOrNull { it.key == key } ?: return
        notificationRepo.setNotificationPinned(key, !notification.isPinned)
        resetAutoCollapseTimer()
    }

    fun snoozeNotification(key: String, durationMillis: Long) {
        val notification = visibleNotifications.value.firstOrNull { it.key == key } ?: return
        notificationRepo.removeNotification(key)
        selectedIndex.value = selectedIndex.value.coerceIn(0, (visibleNotifications.value.size - 1).coerceAtLeast(0))
        viewModelScope.launch {
            delay(durationMillis)
            notificationRepo.postNotification(notification.copy(isPinned = false), autoExpand = true)
        }
        if (visibleNotifications.value.isEmpty()) collapse() else resetAutoCollapseTimer()
    }

    companion object {
        private const val TAG = "IslandViewModel"
        private const val ACTION_FEEDBACK_DURATION_MS = 1_600L
        private const val BAN_UNDO_DURATION_MS = 5_000L
        fun provideFactory(
            context: Context,
            settingsRepo: SmartIslandSettingsRepository,
            notificationRepo: INotificationRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return IslandViewModel(settingsRepo, notificationRepo, context.applicationContext) as T
            }
        }
    }
}
