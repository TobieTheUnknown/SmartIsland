/*
 * Smart Island (2026)
 * Copyright Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.util

import android.appwidget.AppWidgetHost
import android.content.Context

object SmartIslandWidgetHost {
    data class DiagnosticsSnapshot(val listenerCount: Int, val isListening: Boolean)

    private const val HOST_ID = 0x5349

    @Volatile
    private var instance: AppWidgetHost? = null
    private var listenerCount = 0

    fun get(context: Context): AppWidgetHost = instance ?: synchronized(this) {
        instance ?: AppWidgetHost(context.applicationContext, HOST_ID).also { instance = it }
    }

    @Synchronized
    fun acquire(context: Context): AppWidgetHost {
        val host = get(context)
        if (listenerCount++ == 0) host.startListening()
        return host
    }

    @Synchronized
    fun release() {
        if (listenerCount <= 0) return
        listenerCount--
        if (listenerCount == 0) instance?.stopListening()
    }

    @Synchronized
    fun diagnosticsSnapshot(): DiagnosticsSnapshot = DiagnosticsSnapshot(
        listenerCount = listenerCount,
        isListening = listenerCount > 0
    )
}
