/*
 * Smart Island (2026)
 * Copyright Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.ui

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.delay

/** True only while continuous decorative animation is worth its battery cost. */
val LocalContinuousAnimationsEnabled = staticCompositionLocalOf { true }

/**
 * Low-rate ticker for tiny decorative loops. Compose infinite transitions follow the display's
 * refresh rate (120 Hz on recent Pixels), which is excessive for a pulse or rotating dotted ring.
 */
@Composable
fun rememberDecorativeFloat(
    initialValue: Float,
    targetValue: Float,
    durationMillis: Int,
    repeatMode: RepeatMode = RepeatMode.Restart,
    easing: Easing = LinearEasing,
    idleValue: Float = initialValue,
    frameIntervalMillis: Long = DECORATIVE_FRAME_INTERVAL_MS
): State<Float> {
    val enabled = LocalContinuousAnimationsEnabled.current
    val state = remember { mutableFloatStateOf(idleValue) }
    LaunchedEffect(enabled, initialValue, targetValue, durationMillis, repeatMode, easing, frameIntervalMillis) {
        if (!enabled || durationMillis <= 0) {
            state.floatValue = idleValue
            return@LaunchedEffect
        }
        val startedAt = android.os.SystemClock.elapsedRealtime()
        while (true) {
            val elapsed = android.os.SystemClock.elapsedRealtime() - startedAt
            val fraction = when (repeatMode) {
                RepeatMode.Reverse -> {
                    val cycle = elapsed % (durationMillis * 2L)
                    if (cycle <= durationMillis) {
                        cycle.toFloat() / durationMillis
                    } else {
                        2f - cycle.toFloat() / durationMillis
                    }
                }
                else -> (elapsed % durationMillis).toFloat() / durationMillis
            }
            val eased = easing.transform(fraction.coerceIn(0f, 1f))
            state.floatValue = initialValue + (targetValue - initialValue) * eased
            delay(frameIntervalMillis)
        }
    }
    return state
}

private const val DECORATIVE_FRAME_INTERVAL_MS = 33L
