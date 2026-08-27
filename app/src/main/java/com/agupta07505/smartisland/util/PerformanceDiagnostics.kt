/*
 * Smart Island (2026)
 * Copyright Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.util

import android.content.Context
import android.os.Debug
import android.os.PowerManager
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** Lightweight counters only. A full snapshot is computed exclusively when diagnostics are open. */
object PerformanceDiagnostics {
    data class Snapshot(
        val pssMb: Int,
        val javaHeapMb: Int,
        val shizukuCommands: Long,
        val resizeCommands: Long,
        val averageResizeMs: Long,
        val maximumResizeMs: Long,
        val commandFailures: Long,
        val windowControlsVisible: Boolean,
        val widgetHostListeners: Int,
        val widgetHostListening: Boolean,
        val screenInteractive: Boolean,
        val powerSaveMode: Boolean
    )

    private val shizukuCommands = AtomicLong()
    private val resizeCommands = AtomicLong()
    private val resizeTotalMs = AtomicLong()
    private val resizeMaxMs = AtomicLong()
    private val commandFailures = AtomicLong()
    private val controlsVisible = AtomicBoolean(false)

    fun recordShizukuCommand(isResize: Boolean, elapsedMs: Long, succeeded: Boolean) {
        shizukuCommands.incrementAndGet()
        if (!succeeded) commandFailures.incrementAndGet()
        if (isResize) {
            resizeCommands.incrementAndGet()
            resizeTotalMs.addAndGet(elapsedMs.coerceAtLeast(0L))
            resizeMaxMs.updateAndGet { current -> maxOf(current, elapsedMs) }
        }
    }

    fun setWindowControlsVisible(visible: Boolean) {
        controlsVisible.set(visible)
    }

    fun snapshot(context: Context): Snapshot {
        val resizeCount = resizeCommands.get()
        val runtime = Runtime.getRuntime()
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val widgetState = SmartIslandWidgetHost.diagnosticsSnapshot()
        return Snapshot(
            pssMb = (Debug.getPss() / 1024L).coerceAtLeast(0L).toInt(),
            javaHeapMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)).toInt(),
            shizukuCommands = shizukuCommands.get(),
            resizeCommands = resizeCount,
            averageResizeMs = if (resizeCount > 0) resizeTotalMs.get() / resizeCount else 0,
            maximumResizeMs = resizeMaxMs.get(),
            commandFailures = commandFailures.get(),
            windowControlsVisible = controlsVisible.get(),
            widgetHostListeners = widgetState.listenerCount,
            widgetHostListening = widgetState.isListening,
            screenInteractive = powerManager?.isInteractive == true,
            powerSaveMode = powerManager?.isPowerSaveMode == true
        )
    }

    fun resetCounters() {
        shizukuCommands.set(0)
        resizeCommands.set(0)
        resizeTotalMs.set(0)
        resizeMaxMs.set(0)
        commandFailures.set(0)
    }
}
