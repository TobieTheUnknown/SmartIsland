/*
 * Smart Island (2026)
 * Copyright Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.ui.expanded

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationExpandedTest {
    @Test
    fun quickActionFeedbackUsesShortConfirmationLabels() {
        assertEquals("Lu", actionFeedbackLabel("Mark as read"))
        assertEquals("Répondu", actionFeedbackLabel("Répondre"))
        assertEquals("Ignoré", actionFeedbackLabel("Archive"))
        assertEquals("Mute", actionFeedbackLabel("Mute"))
    }
}
