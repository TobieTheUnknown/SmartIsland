/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.agupta07505.smartisland.data.NotificationSwipeAction
import com.agupta07505.smartisland.di.SmartIslandRepositories
import com.agupta07505.smartisland.util.SwipeActionSuggestionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SwipeSuggestionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scopeType = intent.getStringExtra(EXTRA_SCOPE_TYPE) ?: return
        val scopeKey = intent.getStringExtra(EXTRA_SCOPE_KEY) ?: return
        val accepted = intent.action == ACTION_ACCEPT
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (accepted) {
                    val repository = SmartIslandRepositories.settingsRepository(context)
                    if (scopeType == SwipeActionSuggestionManager.SCOPE_CONVERSATION) {
                        repository.setNotificationSwipeUpConversationOverride(
                            scopeKey,
                            NotificationSwipeAction.MarkRead
                        )
                    } else {
                        repository.setNotificationSwipeUpAppOverride(
                            scopeKey,
                            NotificationSwipeAction.MarkRead
                        )
                    }
                }
                SwipeActionSuggestionManager.markHandled(context, scopeType, scopeKey, accepted)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_ACCEPT = "com.agupta07505.smartisland.action.ACCEPT_SWIPE_READ"
        const val ACTION_DECLINE = "com.agupta07505.smartisland.action.DECLINE_SWIPE_READ"
        const val EXTRA_SCOPE_TYPE = "scope_type"
        const val EXTRA_SCOPE_KEY = "scope_key"
    }
}
