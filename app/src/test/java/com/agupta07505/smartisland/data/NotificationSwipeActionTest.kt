package com.agupta07505.smartisland.data

import com.agupta07505.smartisland.model.IslandNotification
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationSwipeActionTest {
    private val notification = IslandNotification(
        key = "key",
        packageName = "com.example.chat",
        appName = "Chat",
        title = "Alice",
        text = "Hello",
        timeMillis = 1L,
        conversationId = "alice"
    )

    @Test
    fun conversationOverrideWinsOverAppAndGlobal() {
        val settings = SmartIslandSettings.Default.copy(
            notificationSwipeUpAction = NotificationSwipeAction.Dismiss.storedValue,
            notificationSwipeUpAppOverrides = mapOf(
                notification.packageName to NotificationSwipeAction.Dismiss.storedValue
            ),
            notificationSwipeUpConversationOverrides = mapOf(
                conversationScopeKey(notification.packageName, "alice") to
                    NotificationSwipeAction.MarkRead.storedValue
            )
        )

        assertEquals(NotificationSwipeAction.MarkRead, settings.swipeUpActionFor(notification))
    }

    @Test
    fun appOverrideWinsWhenConversationHasNoOverride() {
        val settings = SmartIslandSettings.Default.copy(
            notificationSwipeUpAppOverrides = mapOf(
                notification.packageName to NotificationSwipeAction.MarkRead.storedValue
            )
        )

        assertEquals(NotificationSwipeAction.MarkRead, settings.swipeUpActionFor(notification))
    }
}
