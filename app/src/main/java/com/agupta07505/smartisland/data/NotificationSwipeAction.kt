/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.data

import com.agupta07505.smartisland.model.IslandNotification

enum class NotificationSwipeAction(val storedValue: String) {
    Dismiss("Dismiss"),
    MarkRead("MarkRead");

    companion object {
        fun fromStored(value: String?): NotificationSwipeAction =
            entries.firstOrNull { it.storedValue == value } ?: Dismiss
    }
}

fun conversationScopeKey(packageName: String, conversationId: String): String =
    "$packageName::$conversationId"

fun SmartIslandSettings.swipeUpActionFor(notification: IslandNotification): NotificationSwipeAction {
    val conversationOverride = notification.conversationId?.let { conversationId ->
        notificationSwipeUpConversationOverrides[conversationScopeKey(notification.packageName, conversationId)]
    }
    return NotificationSwipeAction.fromStored(
        conversationOverride
            ?: notificationSwipeUpAppOverrides[notification.packageName]
            ?: notificationSwipeUpAction
    )
}
