/*
 * Smart Island (2026)
 * Copyright Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.service

import org.junit.Assert.assertEquals
import org.junit.Test

class ExperimentalWindowControlsTest {
    private val screenWidth = 1344
    private val windowWidth = 900
    private val screenHeight = 2992
    private val windowHeight = 1500
    private val push = 84
    private val islandHalfWidth = 450

    @Test
    fun pushingCenteredWindowAboveScreenTargetsIsland() {
        assertEquals(
            ExperimentalWindowControls.MoveTarget.Island,
            ExperimentalWindowControls.resolveMoveTarget(
                rawLeft = 222,
                rawTop = -90,
                windowWidth = windowWidth,
                screenWidth = screenWidth,
                windowHeight = windowHeight,
                screenHeight = screenHeight,
                edgePushPx = push,
                islandHalfWidthPx = islandHalfWidth
            )
        )
    }

    @Test
    fun pushingWindowPastEitherSideTargetsThatEdge() {
        assertEquals(
            ExperimentalWindowControls.MoveTarget.Left,
            ExperimentalWindowControls.resolveMoveTarget(-90, 200, windowWidth, screenWidth, windowHeight, screenHeight, push, islandHalfWidth)
        )
        assertEquals(
            ExperimentalWindowControls.MoveTarget.Right,
            ExperimentalWindowControls.resolveMoveTarget(540, 200, windowWidth, screenWidth, windowHeight, screenHeight, push, islandHalfWidth)
        )
    }

    @Test
    fun merelyTouchingScreenEdgeDoesNotParkWindow() {
        assertEquals(
            ExperimentalWindowControls.MoveTarget.None,
            ExperimentalWindowControls.resolveMoveTarget(0, 200, windowWidth, screenWidth, windowHeight, screenHeight, push, islandHalfWidth)
        )
        assertEquals(
            ExperimentalWindowControls.MoveTarget.None,
            ExperimentalWindowControls.resolveMoveTarget(444, 200, windowWidth, screenWidth, windowHeight, screenHeight, push, islandHalfWidth)
        )
    }

    @Test
    fun pushingWindowPastBottomTargetsFullscreen() {
        assertEquals(
            ExperimentalWindowControls.MoveTarget.Fullscreen,
            ExperimentalWindowControls.resolveMoveTarget(
                rawLeft = 220,
                rawTop = screenHeight - windowHeight + push + 1,
                windowWidth = windowWidth,
                screenWidth = screenWidth,
                windowHeight = windowHeight,
                screenHeight = screenHeight,
                edgePushPx = push,
                islandHalfWidthPx = islandHalfWidth
            )
        )
    }

    @Test
    fun parkedBubbleOnlyDismissesInsideIslandDropZone() {
        assertEquals(
            true,
            ExperimentalWindowControls.isBubbleOverIsland(
                rawX = 672f,
                rawY = 120f,
                screenWidth = 1344,
                islandBottomPx = 300,
                islandHalfWidthPx = 450
            )
        )
        assertEquals(
            false,
            ExperimentalWindowControls.isBubbleOverIsland(
                rawX = 100f,
                rawY = 120f,
                screenWidth = 1344,
                islandBottomPx = 300,
                islandHalfWidthPx = 450
            )
        )
        assertEquals(
            false,
            ExperimentalWindowControls.isBubbleOverIsland(
                rawX = 672f,
                rawY = 600f,
                screenWidth = 1344,
                islandBottomPx = 300,
                islandHalfWidthPx = 450
            )
        )
    }

    @Test
    fun parkedBubbleSeparatesTapLongPressAndDrag() {
        assertEquals(
            ExperimentalWindowControls.BubbleReleaseAction.Windowed,
            ExperimentalWindowControls.resolveBubbleReleaseAction(moved = false, durationMs = 200)
        )
        assertEquals(
            ExperimentalWindowControls.BubbleReleaseAction.Fullscreen,
            ExperimentalWindowControls.resolveBubbleReleaseAction(moved = false, durationMs = 500)
        )
        assertEquals(
            ExperimentalWindowControls.BubbleReleaseAction.Drag,
            ExperimentalWindowControls.resolveBubbleReleaseAction(moved = true, durationMs = 500)
        )
    }

    @Test
    fun parkedBubbleDroppedAtBottomRequestsFullscreen() {
        assertEquals(
            ExperimentalWindowControls.BubbleDropTarget.Fullscreen,
            ExperimentalWindowControls.resolveBubbleDropTarget(
                rawX = 250f,
                rawY = 980f,
                screenWidth = 500,
                screenHeight = 1_000,
                islandBottomPx = 110,
                islandHalfWidthPx = 150,
                bottomTargetInsetPx = 44
            )
        )
    }
}
