/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.util

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.agupta07505.smartisland.data.INotificationRepository
import com.agupta07505.smartisland.data.NotificationSwipeAction
import com.agupta07505.smartisland.data.SmartIslandSettings
import com.agupta07505.smartisland.data.conversationScopeKey
import com.agupta07505.smartisland.model.IslandMode
import com.agupta07505.smartisland.model.IslandNotification
import com.agupta07505.smartisland.model.IslandNotificationAction
import com.agupta07505.smartisland.receiver.SwipeSuggestionReceiver

object SwipeActionSuggestionManager {
    private const val PREFS = "swipe_action_learning"
    private const val THRESHOLD = 3

    fun recordManualMarkRead(
        context: Context,
        notification: IslandNotification,
        settings: SmartIslandSettings,
        repository: INotificationRepository
    ) {
        val conversationId = notification.conversationId
        val scopeType = if (conversationId != null) SCOPE_CONVERSATION else SCOPE_APP
        val scopeKey = if (conversationId != null) {
            conversationScopeKey(notification.packageName, conversationId)
        } else {
            notification.packageName
        }
        val alreadyConfigured = when (scopeType) {
            SCOPE_CONVERSATION -> settings.notificationSwipeUpConversationOverrides[scopeKey]
            else -> settings.notificationSwipeUpAppOverrides[scopeKey]
        } == NotificationSwipeAction.MarkRead.storedValue ||
            NotificationSwipeAction.fromStored(settings.notificationSwipeUpAction) == NotificationSwipeAction.MarkRead
        if (alreadyConfigured) return

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean("declined:$scopeType:$scopeKey", false)) return
        val countKey = "count:$scopeType:$scopeKey"
        val count = prefs.getInt(countKey, 0) + 1
        prefs.edit().putInt(countKey, count).apply()
        if (count < THRESHOLD) return

        val label = if (conversationId != null) {
            "${notification.conversationTitle ?: "cette conversation"} sur ${notification.appName}"
        } else {
            notification.appName
        }
        val suggestionKey = "smart_island:swipe_read:${scopeKey.hashCode()}"
        repository.postNotification(
            IslandNotification(
                key = suggestionKey,
                packageName = context.packageName,
                appName = "Smart Island",
                title = "Simplifier le swipe vers le haut ?",
                text = "Tu as utilisé « Marquer comme lu » 3 fois pour $label. L'utiliser par défaut ici ?",
                timeMillis = System.currentTimeMillis(),
                mode = IslandMode.Notification,
                actionIntents = listOf(
                    IslandNotificationAction(
                        title = "Oui, utiliser Lu",
                        pendingIntent = suggestionIntent(context, scopeType, scopeKey, true)
                    ),
                    IslandNotificationAction(
                        title = "Non merci",
                        pendingIntent = suggestionIntent(context, scopeType, scopeKey, false)
                    )
                )
            ),
            autoExpand = false
        )
    }

    fun markHandled(context: Context, scopeType: String, scopeKey: String, accepted: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("count:$scopeType:$scopeKey")
            .putBoolean("declined:$scopeType:$scopeKey", !accepted)
            .apply()
    }

    fun reset(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun suggestionIntent(
        context: Context,
        scopeType: String,
        scopeKey: String,
        accepted: Boolean
    ): PendingIntent {
        val intent = Intent(context, SwipeSuggestionReceiver::class.java).apply {
            action = if (accepted) SwipeSuggestionReceiver.ACTION_ACCEPT else SwipeSuggestionReceiver.ACTION_DECLINE
            putExtra(SwipeSuggestionReceiver.EXTRA_SCOPE_TYPE, scopeType)
            putExtra(SwipeSuggestionReceiver.EXTRA_SCOPE_KEY, scopeKey)
        }
        return PendingIntent.getBroadcast(
            context,
            ("$scopeType:$scopeKey:$accepted").hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    const val SCOPE_APP = "app"
    const val SCOPE_CONVERSATION = "conversation"
}
