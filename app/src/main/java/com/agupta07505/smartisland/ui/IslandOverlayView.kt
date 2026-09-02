/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.ui

import com.agupta07505.smartisland.ui.expanded.IslandExpandedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.positionChange
import kotlin.math.abs
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.agupta07505.smartisland.data.SmartIslandSettings
import com.agupta07505.smartisland.data.AppLaunchMode
import com.agupta07505.smartisland.data.IslandHomeTab
import com.agupta07505.smartisland.di.SmartIslandRepositories
import com.agupta07505.smartisland.model.IslandMode
import com.agupta07505.smartisland.model.IslandNotification
import com.agupta07505.smartisland.data.LaunchableApp
import com.agupta07505.smartisland.data.NotificationSwipeAction
import com.agupta07505.smartisland.data.swipeUpActionFor
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Composable
fun IslandOverlayView(
    settings: SmartIslandSettings,
    expanded: Boolean,
    notifications: List<IslandNotification>,
    selectedIndex: Int,
    launcherApps: List<LaunchableApp>?,
    onPageSelected: (Int) -> Unit,
    onOpenNotification: (IslandNotification, AppLaunchMode) -> Unit,
    onNotificationActionCompleted: (String, String?) -> Unit,
    onNotificationBanned: (String) -> Unit,
    onUndoNotificationBan: () -> Unit,
    onNotificationPinned: (String) -> Unit,
    onNotificationSnoozed: (String, Long) -> Unit,
    onLaunchApp: (String, AppLaunchMode) -> Unit,
    onToggleExpanded: () -> Unit,
    onSwipeUpNotification: (String) -> NotificationSwipeAction,
    onOpenFloatingWindow: (String) -> Unit,
    onOpenControlCenter: () -> Unit,
    onParkVisibleTasks: () -> Unit,
    statusBarHeight: Float,
    modifier: Modifier = Modifier,
    isInputActive: Boolean = false,
    onReplyStateChanged: (Boolean) -> Unit = {},
    actionFeedback: String? = null,
    pendingBanUndoPackage: String? = null
) {
    // Fix #1: rememberUpdatedState ensures the lambda is always fresh
    // even though pointerInput(Unit) never restarts its coroutine
    val currentOnToggle by rememberUpdatedState(onToggleExpanded)
    val currentOnSwipeUp by rememberUpdatedState(onSwipeUpNotification)
    val currentOnOpenFloatingWindow by rememberUpdatedState(onOpenFloatingWindow)
    val currentOnOpenControlCenter by rememberUpdatedState(onOpenControlCenter)
    val currentOnParkVisibleTasks by rememberUpdatedState(onParkVisibleTasks)
    val currentExpanded by rememberUpdatedState(expanded)
    val scope = rememberCoroutineScope()
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var gestureThresholdArmed by remember { mutableStateOf(false) }

    val context = LocalContext.current
    var expandedHomeTab by remember { mutableStateOf(IslandHomeTab.Home.id) }
    val displayMetrics = context.resources.displayMetrics
    val density = LocalDensity.current
    val screenWidth = with(density) { displayMetrics.widthPixels.toDp() }
    val screenHeight = with(density) { displayMetrics.heightPixels.toDp() }
    val screenCenter = screenWidth / 2f
    val expandedWidthRatio = if (expandedHomeTab == IslandHomeTab.Widgets.id) {
        WIDGET_EXPANDED_WIDTH_RATIO
    } else {
        EXPANDED_WIDTH_RATIO
    }
    val expandedWidth = ((displayMetrics.widthPixels / displayMetrics.density) * expandedWidthRatio).dp
    val transition = updateTransition(targetState = expanded, label = "islandTransition")
    val verticalGestureProgress = (abs(dragOffset) / (SWIPE_THRESHOLD_DP * displayMetrics.density))
        .coerceIn(0f, 1f)

    // The old bouncy springs kept five layout properties animating for too long during an
    // expansion.  A short, non-overshooting transition is perceptually smoother and releases
    // the UI thread sooner, especially when the first expanded card is being composed.
    val sizeSpec = tween<androidx.compose.ui.unit.Dp>(
        durationMillis = 190,
        easing = FastOutSlowInEasing
    )
    val sizeSpecFloat = tween<Float>(
        durationMillis = 160,
        easing = FastOutSlowInEasing
    )
    val alphaSpec = tween<Float>(
        durationMillis = 150,
        easing = FastOutSlowInEasing
    )

    val initialExpandedHeight = initialExpandedHeight(
        notifications.getOrNull(selectedIndex.coerceIn(0, (notifications.size - 1).coerceAtLeast(0)))?.mode,
        notifications.isEmpty()
    )
    // Starting at the collapsed height meant every first expansion performed a second, larger
    // layout animation as soon as the rich card reported its measured height.  Use a modest
    // mode-aware estimate; the measured value still wins a frame later.
    var expandedHeight by remember(expanded) {
        mutableStateOf(initialExpandedHeight)
    }

    val compactGap = COMPACT_INDICATOR_GAP_DP.dp
    val miniPillWidth = settings.width.dp
    val circleSize = settings.height.dp
    val compactShapes = compactNotificationShapes(notifications.size, expanded)
    val hasCompanion = notifications.size >= 2
    val collapsedGroupWidth = settings.width.dp + if (hasCompanion) compactGap + circleSize else 0.dp
    val collapsedMainLeft = (screenCenter + settings.xOffset.dp - settings.width.dp / 2f)
        .coerceIn(
            compactGap,
            (screenWidth - collapsedGroupWidth - compactGap).coerceAtLeast(compactGap)
        )
    val collapsedMainOffset = collapsedMainLeft + settings.width.dp / 2f - screenCenter
    val expandedTopOffset = if (hasCompanion) {
        statusBarHeight.dp.coerceAtLeast(circleSize + compactGap)
    } else {
        statusBarHeight.dp
    } + settings.expandedPanelGap.dp
    val maxExpandedHeight = (screenHeight - expandedTopOffset - EXPANDED_BOTTOM_MARGIN_DP.dp)
        .coerceAtLeast(MIN_EXPANDED_HEIGHT_DP.dp)
    val isIdleHiding = settings.hideWhenIdle && notifications.isEmpty()

    // Animating width/height invalidates measurement of the entire expanded tree every frame.
    // Keep one target-sized surface and animate its GPU transform instead; the large content is
    // measured once when expansion starts, not continuously while the pill grows.
    // Retain the expanded bounds for the collapse animation too; only shrink the layout once
    // the GPU scale has reached the collapsed pill, avoiding a visible jump on the way back.
    val surfaceUsesExpandedBounds = transition.currentState || transition.targetState
    val surfaceWidth = if (surfaceUsesExpandedBounds) expandedWidth else settings.width.dp
    val surfaceHeight = if (surfaceUsesExpandedBounds) expandedHeight else settings.height.dp
    val collapsedScaleX = (settings.width.dp / expandedWidth).coerceIn(0.05f, 1f)
    val collapsedScaleY = (settings.height.dp / expandedHeight).coerceIn(0.05f, 1f)
    val surfaceScaleX by transition.animateFloat(transitionSpec = { sizeSpecFloat }, label = "islandScaleX") {
        if (it) 1f else if (isIdleHiding) 0f else if (surfaceUsesExpandedBounds) collapsedScaleX else 1f
    }
    val surfaceScaleY by transition.animateFloat(transitionSpec = { sizeSpecFloat }, label = "islandScaleY") {
        if (it) 1f else if (isIdleHiding) 0f else if (surfaceUsesExpandedBounds) collapsedScaleY else 1f
    }
    val yOffset by transition.animateDp(transitionSpec = { sizeSpec }, label = "islandYOffset") {
        if (it) expandedTopOffset else 0.dp
    }
    val radius by transition.animateDp(transitionSpec = { sizeSpec }, label = "islandRadius") {
        if (it) 34.dp else if (isIdleHiding) 0.dp else settings.cornerRadius.dp
    }
    val animatedXOffset by transition.animateDp(transitionSpec = { sizeSpec }, label = "islandXOffset") {
        if (it) 0.dp else collapsedMainOffset
    }

    val collapsedAlpha by transition.animateFloat(
        transitionSpec = { alphaSpec },
        label = "collapsedAlpha"
    ) {
        if (it || isIdleHiding) 0f else 1f
    }

    val expandedAlpha by transition.animateFloat(
        transitionSpec = { alphaSpec },
        label = "expandedAlpha"
    ) {
        if (it) 1f else 0f
    }

    val contentScale by transition.animateFloat(
        transitionSpec = { sizeSpecFloat },
        label = "contentScale"
    ) {
        if (it) 1f else 0.92f
    }

    val contentSlideY by transition.animateDp(
        transitionSpec = { sizeSpec },
        label = "contentSlideY"
    ) {
        if (it) 0.dp else (-12).dp
    }

    val safeWidth = surfaceWidth.coerceAtLeast(0.dp)
    val safeHeight = surfaceHeight.coerceAtLeast(0.dp)
    val safeRadius = radius.coerceAtLeast(0.dp)

    val safeIndex = selectedIndex.coerceIn(0, (notifications.size - 1).coerceAtLeast(0))
    val activeNotification = notifications.getOrNull(safeIndex)
    val activeSwipeUpAction = activeNotification?.let(settings::swipeUpActionFor)
    val currentActiveNotificationKey by rememberUpdatedState(activeNotification?.key)
    val activeMode = activeNotification?.mode ?: IslandMode.Empty
    var expandedAppsPageVisible by remember { mutableStateOf(false) }
    LaunchedEffect(expanded, settings.mediaNotificationsEnabled) {
        if (expanded) {
            expandedHomeTab = if (activeMode == IslandMode.Music && settings.mediaNotificationsEnabled) {
                IslandHomeTab.Media.id
            } else {
                IslandHomeTab.Home.id
            }
        }
    }
    LaunchedEffect(expanded, selectedIndex, settings.mediaNotificationsEnabled) {
        if (expanded && activeMode == IslandMode.Music && settings.mediaNotificationsEnabled) {
            expandedHomeTab = IslandHomeTab.Media.id
        } else if (!settings.mediaNotificationsEnabled && expandedHomeTab == IslandHomeTab.Media.id) {
            expandedHomeTab = IslandHomeTab.Home.id
        }
    }

    // Short, bounded transition: it also runs when the item key changes at the same index.
    val switchScaleAnim = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(activeNotification?.key, selectedIndex) {
        switchScaleAnim.animateTo(
            targetValue = 0.94f,
            animationSpec = tween(45, easing = FastOutSlowInEasing)
        )
        switchScaleAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(85, easing = FastOutSlowInEasing)
        )
    }

    // Dual Pill (Multi-Tasking Split Island) Detection:
    // When 2 or more notifications exist (e.g. Music + Notification/Timer/Call), split into Main Pill + Secondary Bubble
    val secondaryNotification = if (notifications.size >= 2) {
        notifications.firstOrNull { it.key != activeNotification?.key }
    } else null
    val secondaryIndex = if (secondaryNotification != null) {
        notifications.indexOfFirst { it.key == secondaryNotification.key }
    } else -1
    val tertiaryNotification = if (notifications.size >= 3) {
        notifications.firstOrNull {
            it.key != activeNotification?.key && it.key != secondaryNotification?.key
        }
    } else null
    val tertiaryIndex = if (tertiaryNotification != null) {
        notifications.indexOfFirst { it.key == tertiaryNotification.key }
    } else -1
    val isSplitMode = secondaryNotification != null
    val secondaryIsPill = compactShapes.singleOrNull() == CompactNotificationShape.MiniPill
    val showTertiaryPill = compactShapes.size == 2 && tertiaryNotification != null

    val secondaryAlpha by animateFloatAsState(
        targetValue = if (isSplitMode) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "secondaryAlpha"
    )
    val secondaryScale by animateFloatAsState(
        targetValue = if (isSplitMode) 1f else 0.4f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "secondaryScale"
    )
    val secondaryBubbleWidth by animateDpAsState(
        targetValue = if (secondaryIsPill) miniPillWidth else circleSize,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "secondaryBubbleWidth"
    )
    val secondaryPillProgress = (miniPillWidth - circleSize).value.let { widthDelta ->
        if (widthDelta == 0f) {
            if (secondaryIsPill) 1f else 0f
        } else {
            ((secondaryBubbleWidth - circleSize).value / widthDelta).coerceIn(0f, 1f)
        }
    }
    val secondaryBubbleCorner by animateDpAsState(
        targetValue = if (secondaryIsPill) settings.cornerRadius.dp else circleSize / 2f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "secondaryBubbleCorner"
    )
    val tertiaryAlpha by animateFloatAsState(
        targetValue = if (showTertiaryPill) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "tertiaryAlpha"
    )
    val tertiaryScale by animateFloatAsState(
        targetValue = if (showTertiaryPill) 1f else 0.4f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "tertiaryScale"
    )

    val expandedCompactX = collapsedMainLeft
    val collapsedSecondaryX = collapsedMainLeft + settings.width.dp + compactGap
    val secondaryX by animateDpAsState(
        targetValue = when {
            !expanded -> collapsedSecondaryX
            secondaryIsPill -> expandedCompactX
            else -> expandedCompactX + miniPillWidth + compactGap
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "secondaryX"
    )

    // Outer Box: Fills the entire WindowManager window bounds (which are padded for easy touch)
    val outerModifier = if (currentExpanded) {
        modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures {
                    if (isInputActive) {
                        onReplyStateChanged(false)
                    }
                    currentOnToggle()
                }
            }
    } else {
        modifier.fillMaxSize()
    }

    Box(
        modifier = outerModifier,
        contentAlignment = Alignment.TopCenter
    ) {

        if (currentExpanded && verticalGestureProgress > 0f) {
            val actionColor = when {
                dragOffset > 0f -> Color(0xFF10B981)
                activeSwipeUpAction == NotificationSwipeAction.MarkRead -> Color(0xFF38BDF8)
                else -> Color(0xFFEF4444)
            }
            Box(
                modifier = Modifier
                    .width(safeWidth)
                    .height(safeHeight)
                    .graphicsLayer {
                        translationX = animatedXOffset.toPx()
                        translationY = yOffset.toPx()
                        alpha = verticalGestureProgress
                        scaleX = 0.88f + verticalGestureProgress * 0.12f
                        scaleY = scaleX
                    }
                    .clip(RoundedCornerShape(safeRadius))
                    .background(actionColor.copy(alpha = 0.30f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (dragOffset < 0f) {
                        if (activeSwipeUpAction == NotificationSwipeAction.MarkRead) {
                            Icons.Rounded.DoneAll
                        } else {
                            Icons.Rounded.ArrowUpward
                        }
                    } else {
                        Icons.AutoMirrored.Rounded.OpenInNew
                    },
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.62f + verticalGestureProgress * 0.38f),
                    modifier = Modifier
                        .size((24 + verticalGestureProgress * 10).dp)
                        .background(actionColor.copy(alpha = 0.82f), CircleShape)
                        .padding(5.dp)
                )
            }
        }

        // Invisible touch target over the pill location when idle-hiding, so tapping the camera cutout opens shortcuts
        if (isIdleHiding && !currentExpanded) {
            Box(
                modifier = Modifier
                    .width(settings.width.dp)
                    .height(settings.height.dp)
                    .graphicsLayer {
                        translationX = collapsedMainOffset.toPx()
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { currentOnToggle() },
                            onLongPress = { currentOnOpenControlCenter() }
                        )
                    }
            )
        }

        // Inner Box: The actual visible pill container, managing the black background shape and size animations
        Box(
            modifier = Modifier
                .width(safeWidth)
                .height(safeHeight)
                .graphicsLayer {
                    translationX = animatedXOffset.toPx()
                    translationY = yOffset.toPx() + dragOffset
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                    scaleX = surfaceScaleX * switchScaleAnim.value * (1f - verticalGestureProgress * 0.035f)
                    scaleY = surfaceScaleY * switchScaleAnim.value * (1f - verticalGestureProgress * 0.035f)
                    alpha = 1f - verticalGestureProgress * 0.14f
                }
                .clip(RoundedCornerShape(safeRadius))
                .background(Color.Black)
                .pointerInput(displayMetrics.density, isInputActive, expanded, notifications.isEmpty(), expandedHomeTab, expandedAppsPageVisible) {
                    if (isInputActive) return@pointerInput
                    // With an empty notification stack the expanded content is the app dock.
                    // Its icons own tap/hold/swipe gestures; the island-level detector must
                    // stay passive or it consumes swipe-down before the icon can launch.
                    if (expanded && (
                            notifications.isEmpty() ||
                                expandedHomeTab != IslandHomeTab.Home.id ||
                                expandedAppsPageVisible
                        )
                    ) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pressTimeMs = System.currentTimeMillis()
                        var isHoldRegistered = false
                        var dragAccumulator = 0f
                        var isDragging = false
                        var gestureCommitted = false
                        var gestureAxis: GestureAxis? = null
                        var totalDragX = 0f
                        var totalDragY = 0f
                        var preThresholdHapticSent = false
                        var thresholdHapticSent = false

                        val holdJob = scope.launch {
                            kotlinx.coroutines.delay(HOLD_GESTURE_THRESHOLD_MS)
                            isHoldRegistered = true
                            triggerHapticVibration(context)
                        }

                        val pointerId = down.id

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break

                            if (change.changedToUp()) {
                                change.consume()
                                holdJob.cancel()
                                val totalElapsedMs = System.currentTimeMillis() - pressTimeMs
                                val swipeUpThreshold = -SWIPE_THRESHOLD_DP * displayMetrics.density
                                val swipeDownThreshold = SWIPE_THRESHOLD_DP * displayMetrics.density
                                val fastSwipeDistance = FAST_SWIPE_MIN_DISTANCE_DP * displayMetrics.density
                                val isFastSwipe = totalElapsedMs <= FAST_SWIPE_MAX_DURATION_MS

                                if (gestureAxis != GestureAxis.Horizontal && currentExpanded) {
                                    if (isDragging && (
                                            dragOffset < swipeUpThreshold ||
                                                (isFastSwipe && dragOffset < -fastSwipeDistance)
                                            )
                                    ) {
                                        gestureCommitted = true
                                        val start = dragOffset
                                        val keyToDismiss = currentActiveNotificationKey
                                        scope.launch {
                                            androidx.compose.animation.core.Animatable(start).animateTo(
                                                -DRAG_EXIT_OFFSET_DP * displayMetrics.density,
                                                tween(120, easing = FastOutSlowInEasing)
                                            ) { dragOffset = value }
                                            val performedAction = keyToDismiss?.let(currentOnSwipeUp)
                                                ?: NotificationSwipeAction.Dismiss
                                            performSwipeResultHaptic(context, performedAction)
                                            dragOffset = 0f
                                        }
                                    } else if (isDragging && (
                                            dragOffset > swipeDownThreshold ||
                                                (isFastSwipe && dragOffset > fastSwipeDistance)
                                            )
                                    ) {
                                        gestureCommitted = true
                                        val start = dragOffset
                                        scope.launch {
                                            androidx.compose.animation.core.Animatable(start).animateTo(
                                                DRAG_EXIT_OFFSET_DP * displayMetrics.density,
                                                tween(120, easing = FastOutSlowInEasing)
                                            ) { dragOffset = value }
                                            currentActiveNotificationKey?.let(currentOnOpenFloatingWindow)
                                            dragOffset = 0f
                                        }
                                    } else if (!isDragging || abs(dragOffset) < 10f) {
                                        SmartIslandRepositories.notificationRepository(context).resetTimer()
                                    }
                                } else if (gestureAxis != GestureAxis.Horizontal) {
                                    if (isDragging && totalDragY > swipeDownThreshold) {
                                        gestureCommitted = true
                                        currentOnParkVisibleTasks()
                                    } else if (!isDragging || abs(totalDragY) < 10f) {
                                        if (isHoldRegistered || totalElapsedMs >= HOLD_GESTURE_THRESHOLD_MS) {
                                            currentOnOpenControlCenter()
                                        } else {
                                            currentOnToggle()
                                        }
                                    }
                                }
                                gestureThresholdArmed = false
                                break
                            } else if (change.isConsumed) {
                                holdJob.cancel()
                                break
                            } else {
                                val positionChange = change.positionChange()
                                totalDragX += positionChange.x
                                totalDragY += positionChange.y
                                if (gestureAxis == null &&
                                    maxOf(abs(totalDragX), abs(totalDragY)) >= AXIS_LOCK_SLOP_DP * displayMetrics.density
                                ) {
                                    gestureAxis = if (abs(totalDragY) >= abs(totalDragX) * AXIS_DOMINANCE_RATIO) {
                                        GestureAxis.Vertical
                                    } else {
                                        GestureAxis.Horizontal
                                    }
                                    // A directional gesture can never turn into a long press.
                                    holdJob.cancel()
                                    isHoldRegistered = false
                                }
                                val dragAmount = positionChange.y
                                if (gestureAxis == GestureAxis.Vertical && abs(dragAmount) > 0.5f) {
                                    // Once the finger moves, this is a swipe—not a long press.
                                    // Never let a naturally slow upward swipe become "clear all".
                                    holdJob.cancel()
                                    isHoldRegistered = false
                                    isDragging = true
                                    if (currentExpanded) {
                                        change.consume()
                                        dragAccumulator += dragAmount
                                        dragOffset = dragAccumulator.coerceIn(
                                            -DRAG_MAX_OFFSET_DP * displayMetrics.density,
                                            DRAG_MAX_OFFSET_DP * displayMetrics.density
                                        )
                                        val crossedThreshold = abs(dragOffset) >= SWIPE_THRESHOLD_DP * displayMetrics.density
                                        val crossedPreThreshold = abs(dragOffset) >=
                                            SWIPE_THRESHOLD_DP * PRE_THRESHOLD_RATIO * displayMetrics.density
                                        if (crossedPreThreshold && !preThresholdHapticSent) {
                                            preThresholdHapticSent = true
                                            performGestureProgressHaptic(context, threshold = false)
                                        }
                                        if (crossedThreshold && !thresholdHapticSent) {
                                            thresholdHapticSent = true
                                            performGestureProgressHaptic(context, threshold = true)
                                        }
                                        gestureThresholdArmed = crossedThreshold
                                    }
                                }
                            }
                        }

                        holdJob.cancel()
                        gestureThresholdArmed = false
                        if (dragOffset != 0f && !gestureCommitted) {
                            scope.launch {
                                androidx.compose.animation.core.Animatable(dragOffset).animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                ) {
                                    dragOffset = value
                                }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.TopCenter
        ) {
            // Collapsed content layer (pinned to fixed pill bounds at top-center, cancelling yOffset)
            if (collapsedAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .width(settings.width.dp)
                        .height(settings.height.dp)
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                            alpha = collapsedAlpha
                        }
                ) {
                    IslandCollapsedContent(
                        mode = activeMode,
                        notification = activeNotification,
                        collapsedAlpha = collapsedAlpha,
                        settings = settings
                    )
                }
            }

            // Expanded content layer — only compose when truly expanded (not during collapse)
            // Fix #3: This prevents expanded IconButtons/clickables from stealing taps
            // during the collapse animation
            if (expanded) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                        .graphicsLayer {
                            alpha = expandedAlpha
                            scaleX = contentScale
                            scaleY = contentScale
                            translationY = contentSlideY.toPx()
                        }
                ) {
                    IslandExpandedContent(
                        notifications = notifications,
                        launcherApps = launcherApps,
                        selectedIndex = selectedIndex,
                        onPageSelected = onPageSelected,
                        onOpenNotification = onOpenNotification,
                        onNotificationActionCompleted = onNotificationActionCompleted,
                        onNotificationBanned = onNotificationBanned,
                        onNotificationPinned = onNotificationPinned,
                        onNotificationSnoozed = onNotificationSnoozed,
                        onLaunchApp = onLaunchApp,
                        onCollapse = onToggleExpanded,
                        statusBarHeight = statusBarHeight.dp,
                        maxWidgetPageHeight = maxExpandedHeight,
                        // Each mode owns its natural height. The launcher already
                        // supplies its own loading height and must not impose that
                        // minimum on compact call or battery content.
                        onHeightMeasured = { expandedHeight = it },
                        settings = settings,
                        homeTab = expandedHomeTab,
                        onHomeTabChanged = { expandedHomeTab = it },
                        onAppsPageVisibilityChanged = { expandedAppsPageVisible = it },
                        onReplyStateChanged = onReplyStateChanged
                    )
                }
            }
        }

        // Collapsed: secondary circle. Expanded with 2: the same item morphs
        // into a full-size pill. Expanded with 3+: it stays the circle on the right.
        if (secondaryAlpha > 0f && secondaryNotification != null) {
            Box(
                modifier = Modifier
                    .absoluteOffset {
                        IntOffset(
                            (secondaryX - screenCenter + secondaryBubbleWidth / 2f).roundToPx(),
                            0
                        )
                    }
                    .width(secondaryBubbleWidth)
                    .height(circleSize)
                    .graphicsLayer {
                        alpha = secondaryAlpha
                        scaleX = secondaryScale * switchScaleAnim.value
                        scaleY = secondaryScale * switchScaleAnim.value
                    }
                    .clip(RoundedCornerShape(secondaryBubbleCorner))
                    .background(Color.Black)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (secondaryIndex >= 0) {
                            onPageSelected(secondaryIndex)
                        }
                        if (!currentExpanded) {
                            currentOnToggle()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 1f - secondaryPillProgress },
                    contentAlignment = Alignment.Center
                ) {
                    SecondaryBubbleContent(
                        notification = secondaryNotification,
                        settings = settings
                    )
                }
                Box(
                    modifier = Modifier
                        .requiredWidth(miniPillWidth)
                        .height(circleSize)
                        .graphicsLayer { alpha = secondaryPillProgress },
                    contentAlignment = Alignment.Center
                ) {
                    IslandCollapsedContent(
                        mode = secondaryNotification.mode,
                        notification = secondaryNotification,
                        collapsedAlpha = 1f,
                        settings = settings
                    )
                }
            }
        }

        if (tertiaryAlpha > 0f && tertiaryNotification != null) {
            Box(
                modifier = Modifier
                    .absoluteOffset {
                        IntOffset(
                            (expandedCompactX - screenCenter + miniPillWidth / 2f).roundToPx(),
                            0
                        )
                    }
                    .width(miniPillWidth)
                    .height(circleSize)
                    .graphicsLayer {
                        alpha = tertiaryAlpha
                        scaleX = tertiaryScale * switchScaleAnim.value
                        scaleY = tertiaryScale * switchScaleAnim.value
                    }
                    .clip(RoundedCornerShape(settings.cornerRadius.dp))
                    .background(Color.Black)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (tertiaryIndex >= 0) {
                            onPageSelected(tertiaryIndex)
                        }
                        if (!currentExpanded) {
                            currentOnToggle()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                IslandCollapsedContent(
                    mode = tertiaryNotification.mode,
                    notification = tertiaryNotification,
                    collapsedAlpha = 1f,
                    settings = settings
                )
            }
        }

        if (currentExpanded && actionFeedback != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        translationY = yOffset.toPx() + safeHeight.toPx() + 8.dp.toPx()
                    }
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.90f))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = actionFeedback,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Kept outside the notification card: banning the last card collapses the Island, but
        // the reversal must remain reachable for its short lifetime.
        if (pendingBanUndoPackage != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        translationY = yOffset.toPx() + safeHeight.toPx() + 8.dp.toPx()
                    }
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.90f))
                    .clickable(onClick = onUndoNotificationBan)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "App exclue · Annuler",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun SecondaryBubbleContent(
    notification: IslandNotification,
    settings: SmartIslandSettings
) {
    when (notification.mode) {
        IslandMode.Bluetooth -> {
            Image(
                painter = painterResource(id = com.agupta07505.smartisland.R.drawable.ic_bluetooth_device),
                contentDescription = "Bluetooth Device",
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
            )
        }
        IslandMode.Flashlight -> {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF59E0B).copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.FlashlightOn,
                    contentDescription = "Flashlight",
                    tint = Color(0xFFFACC15),
                    modifier = Modifier.size(12.dp)
                )
            }
        }
        IslandMode.Hotspot -> {
            HotspotCollapsedGlyph(notification = notification, settings = settings)
        }
        IslandMode.Battery -> {
            BatteryCollapsedGlyph(notification = notification, settings = settings)
        }
        IslandMode.LiveActivity -> {
            LiveActivityCollapsedGlyph(notification = notification, settings = settings)
        }
        IslandMode.Navigation -> {
            NavigationCollapsedGlyph(notification = notification, settings = settings)
        }
        IslandMode.IncomingCall -> {
            val icon = notification.largeIcon ?: notification.icon
            if (icon != null) {
                Image(
                    bitmap = icon.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                )
            } else {
                Icon(
                    Icons.Rounded.Call,
                    contentDescription = null,
                    tint = Color(settings.callColor),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        IslandMode.Music -> {
            val artwork = notification.largeIcon ?: notification.icon
            if (artwork != null) {
                Image(
                    bitmap = artwork.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color(settings.musicVisualizerColor)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        IslandMode.ScreenRecording -> {
            ScreenRecordingCollapsedGlyph(settings = settings)
        }
        IslandMode.Timer -> {
            TimerCollapsedGlyph(notification = notification, settings = settings)
        }
        IslandMode.Stopwatch -> {
            StopwatchCollapsedGlyph(notification = notification, settings = settings)
        }
        IslandMode.Notification, IslandMode.DownloadUpload, IslandMode.Empty -> {
            NotificationGlyph(notification = notification, settings = settings)
        }
    }
}

// Animation specs
private const val EXPANDED_WIDTH_RATIO = 0.95f
private const val WIDGET_EXPANDED_WIDTH_RATIO = 0.90f
private const val SWIPE_THRESHOLD_DP = 35f
private const val PRE_THRESHOLD_RATIO = 0.55f
private const val FAST_SWIPE_MIN_DISTANCE_DP = 22f
private const val FAST_SWIPE_MAX_DURATION_MS = 220L
private const val EXPANDED_BOTTOM_MARGIN_DP = 12
private const val MIN_EXPANDED_HEIGHT_DP = 250
private const val AXIS_LOCK_SLOP_DP = 12f
private const val AXIS_DOMINANCE_RATIO = 1.35f
private enum class GestureAxis { Vertical, Horizontal }
private const val DRAG_MAX_OFFSET_DP = 100f
private const val DRAG_EXIT_OFFSET_DP = 132f
private const val COMPACT_INDICATOR_GAP_DP = 8f
private const val HOLD_GESTURE_THRESHOLD_MS = 300L

private fun initialExpandedHeight(mode: IslandMode?, noNotifications: Boolean): Dp = when {
    noNotifications -> 135.dp
    mode == IslandMode.Music -> 165.dp
    mode == IslandMode.LiveActivity || mode == IslandMode.Navigation -> 180.dp
    mode == IslandMode.DownloadUpload || mode == IslandMode.Hotspot -> 165.dp
    mode == IslandMode.Notification -> 140.dp
    else -> 125.dp
}

private fun triggerHapticVibration(context: android.content.Context) {
    runCatching {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val vm = context.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager
            val vibrator = vm?.defaultVibrator
            if (vibrator?.hasVibrator() == true) {
                vibrator.vibrate(android.os.VibrationEffect.createOneShot(60L, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
                return
            }
        }
        @Suppress("DEPRECATION")
        val vibrator = context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator
        if (vibrator?.hasVibrator() == true) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                vibrator.vibrate(android.os.VibrationEffect.createOneShot(60L, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(60L)
            }
        }
    }
}

private fun performGestureProgressHaptic(context: android.content.Context, threshold: Boolean) {
    vibrateOneShot(
        context = context,
        durationMs = if (threshold) 8L else 5L,
        amplitude = if (threshold) 52 else 28
    )
}

private fun performSwipeResultHaptic(
    context: android.content.Context,
    action: NotificationSwipeAction
) {
    if (action == NotificationSwipeAction.MarkRead &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O
    ) {
        resolveVibrator(context)?.takeIf { it.hasVibrator() }?.vibrate(
            android.os.VibrationEffect.createWaveform(
                longArrayOf(0L, 14L, 38L, 14L),
                intArrayOf(0, 105, 0, 105),
                -1
            )
        )
    } else {
        vibrateOneShot(context, durationMs = 16L, amplitude = 90)
    }
}

private fun vibrateOneShot(context: android.content.Context, durationMs: Long, amplitude: Int) {
    runCatching {
        val vibrator = resolveVibrator(context)?.takeIf { it.hasVibrator() } ?: return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            vibrator.vibrate(android.os.VibrationEffect.createOneShot(durationMs, amplitude))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(durationMs)
        }
    }
}

private fun resolveVibrator(context: android.content.Context): android.os.Vibrator? =
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        (context.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)
            ?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        (context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator)
    }

internal enum class CompactNotificationShape { MiniPill, Circle }

internal fun compactNotificationShapes(
    notificationCount: Int,
    expanded: Boolean
): List<CompactNotificationShape> = when {
    notificationCount < 2 -> emptyList()
    !expanded -> listOf(CompactNotificationShape.Circle)
    notificationCount == 2 -> listOf(CompactNotificationShape.MiniPill)
    else -> listOf(CompactNotificationShape.MiniPill, CompactNotificationShape.Circle)
}
