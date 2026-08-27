/*
 * Smart Island (2026)
 * Copyright Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.ui

import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

/** True only while continuous decorative animation is worth its battery cost. */
val LocalContinuousAnimationsEnabled = staticCompositionLocalOf { true }

/** Runs decorative infinite animation only when the overlay's power policy allows it. */
@Composable
fun InfiniteTransition.animateFloatWhenAllowed(
    initialValue: Float,
    targetValue: Float,
    animationSpec: InfiniteRepeatableSpec<Float>,
    label: String,
    idleValue: Float = initialValue
): State<Float> = if (LocalContinuousAnimationsEnabled.current) {
    animateFloat(initialValue, targetValue, animationSpec, label)
} else {
    remember(idleValue) { mutableFloatStateOf(idleValue) }
}
