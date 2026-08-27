/*
 * Smart Island (2026)
 * Copyright Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.ui

import androidx.compose.runtime.staticCompositionLocalOf

/** True only while continuous decorative animation is worth its battery cost. */
val LocalContinuousAnimationsEnabled = staticCompositionLocalOf { true }
