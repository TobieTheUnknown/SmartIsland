/*
 * Smart Island (2026)
 * Copyright Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.service

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.SystemClock
import android.widget.Toast
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import com.agupta07505.smartisland.util.ShizukuManager
import com.agupta07505.smartisland.util.PerformanceDiagnostics
import com.agupta07505.smartisland.data.AppLaunchMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Opt-in controls for a Shizuku-launched freeform task. There is deliberately no polling:
 * shell work only happens during a gesture or after a debounced window-state event.
 */
class ExperimentalWindowControls(
    private val context: Context,
    private val windowManager: WindowManager,
    private val scope: CoroutineScope
) {
    private data class ResizeRequest(val taskId: Int, val bounds: Rect)
    private data class ParkedTask(
        var taskId: Int,
        val packageName: String,
        val restoreBounds: Rect,
        val handle: View,
        var onLeft: Boolean,
        var centerY: Int,
        var restoring: Boolean = false
    )
    private data class ParkingSlot(
        val onLeft: Boolean,
        val centerY: Int
    )
    private data class TrackedWindow(
        var taskId: Int,
        val packageName: String,
        var bounds: Rect,
        var parkingSlot: ParkingSlot? = null
    )

    private enum class Corner { TopLeft, TopRight, BottomLeft, BottomRight }
    internal enum class MoveTarget { None, Island, Left, Right, Fullscreen }
    internal enum class BubbleReleaseAction { Windowed, Fullscreen, Drag }
    internal enum class BubbleDropTarget { None, Island, Fullscreen }

    private val density = context.resources.displayMetrics.density
    private val resizeRequests = Channel<ResizeRequest>(Channel.CONFLATED)
    private val cornerHandles = mutableMapOf<Corner, View>()
    private val parkedTasks = mutableMapOf<Int, ParkedTask>()
    private val trackedWindows = mutableMapOf<Int, TrackedWindow>()
    private var bottomHandle: View? = null
    private var restoreHandle: View? = null
    private var activeTaskId: Int? = null
    private var activePackageName: String? = null
    private var activeBounds: Rect? = null
    private var activeParkingSlot: ParkingSlot? = null
    /** Last regular app seen below the active freeform task. */
    private var lastBackgroundPackage: String? = null
    private var controlsMinimized = false
    private var lastOverlayUpdate = 0L
    private var lastResizeSubmit = 0L
    private var lastForegroundReconcileAt = 0L
    private var lastControlBounds: Rect? = null
    private var resyncJob: Job? = null

    init {
        scope.launch {
            for (request in resizeRequests) {
                ShizukuManager.resizeTask(request.taskId, request.bounds)
                    .onFailure { android.util.Log.w(TAG, "Unable to resize task", it) }
            }
        }
    }

    fun show(taskId: Int, initialBounds: Rect, packageName: String) {
        activate(taskId, initialBounds, packageName, restoredParkingSlot = null)
    }

    private fun activate(
        taskId: Int,
        initialBounds: Rect,
        packageName: String,
        restoredParkingSlot: ParkingSlot? = null
    ) {
        rememberActiveWindow()
        removeActiveViews()
        parkedTasks.remove(taskId)?.let { removeView(it.handle) }
        activeTaskId = taskId
        activePackageName = packageName
        activeBounds = Rect(initialBounds)
        activeParkingSlot = restoredParkingSlot
        trackedWindows[taskId] = TrackedWindow(taskId, packageName, Rect(initialBounds), restoredParkingSlot)
        controlsMinimized = false
        PerformanceDiagnostics.setWindowControlsVisible(true)
        showExpandedControls(initialBounds)
    }

    /**
     * Accessibility sends window-state events for transient system surfaces as well as apps.
     * Do not hide controls on those events: doing so made a freeform window lose its only way
     * back to resize/move. We only resynchronize when its own package becomes active.
     */
    fun onForegroundWindowChanged(foregroundPackage: String?) {
        if (foregroundPackage.isNullOrBlank() ||
            foregroundPackage == context.packageName ||
            foregroundPackage == "com.android.systemui"
        ) return
        val packageName = activePackageName
        if (packageName == null) return
        if (foregroundPackage != packageName) {
            val target = trackedWindows.values.firstOrNull { it.packageName == foregroundPackage }
            if (target == null) {
                // Keep the app that was visible before a freeform task came to the front. It
                // may be full-screen, so it is intentionally not part of trackedWindows.
                lastBackgroundPackage = foregroundPackage
                // The tracked freeform app is now behind a real full-screen app. Keeping its
                // chrome visible creates detached handles over unrelated content.
                hideActiveControls()
                return
            }
            if (target.taskId != activeTaskId) {
                activate(target.taskId, target.bounds, target.packageName, target.parkingSlot)
            }
            return
        }
        // Window-state events are chatty (dialogs, IME, media controls).  A shell dumpsys for
        // every event was enough to make control recovery feel sluggish on Android 17.  Keep the
        // first pending reconciliation and coalesce follow-up events for a short interval.
        val now = SystemClock.uptimeMillis()
        if (now - lastForegroundReconcileAt < FOREGROUND_RECONCILE_THROTTLE_MS) return
        lastForegroundReconcileAt = now
        resyncJob?.cancel()
        resyncJob = scope.launch {
            delay(FOREGROUND_RECONCILE_DELAY_MS)
            ShizukuManager.findTaskInfo(packageName).getOrNull()?.let { info ->
                if (!info.isFreeform) {
                    hideActiveControls()
                    return@let
                }
                val bounds = info.bounds ?: activeBounds ?: return@let
                reconcileTaskIdentity(packageName, info.taskId, bounds)
                activeBounds = Rect(bounds)
                if (bottomHandle == null && restoreHandle == null && cornerHandles.isEmpty()) {
                    if (controlsMinimized) showRestoreHandle(bounds) else showExpandedControls(bounds)
                    PerformanceDiagnostics.setWindowControlsVisible(true)
                } else {
                    updateControls(bounds)
                }
            }
        }
    }

    /** HOME should clear transient window chrome, while keeping enough task state to restore it. */
    fun hideForHome() {
        parkBubbleWindowsAfterRealHome()
        if (activeTaskId == null) return
        hideActiveControls()
    }

    /** Hide only transient chrome. Known freeform tasks and parked bubbles survive. */
    fun hideActiveControls() {
        rememberActiveWindow()
        resyncJob?.cancel()
        removeActiveViews()
        PerformanceDiagnostics.setWindowControlsVisible(false)
    }

    fun hide() {
        resyncJob?.cancel()
        removeActiveViews()
        parkedTasks.values.forEach { removeView(it.handle) }
        parkedTasks.clear()
        trackedWindows.clear()
        activeTaskId = null
        activePackageName = null
        activeBounds = null
        activeParkingSlot = null
        controlsMinimized = false
        PerformanceDiagnostics.setWindowControlsVisible(false)
    }

    private fun showExpandedControls(bounds: Rect) {
        removeActiveViews()
        controlsMinimized = false
        bottomHandle = handleView("—", HANDLE_WIDTH_DP, HANDLE_HEIGHT_DP).also { view ->
            installMoveGesture(view)
            addView(view, bottomHandleParams(bounds))
        }
        Corner.entries.forEach { corner ->
            cornerHandles[corner] = cornerView().also { view ->
                installResizeGesture(view, corner)
                addView(view, cornerParams(bounds, corner))
            }
        }
    }

    private fun minimizeControls() {
        val bounds = activeBounds ?: return
        removeActiveViews()
        controlsMinimized = true
        showRestoreHandle(bounds)
    }

    private fun showRestoreHandle(bounds: Rect) {
        restoreHandle = handleView("—", RESTORE_WIDTH_DP, RESTORE_HEIGHT_DP).also { view ->
            view.contentDescription = "Show window controls"
            view.setOnClickListener {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                showExpandedControls(activeBounds ?: bounds)
            }
            addView(view, restoreHandleParams(bounds))
        }
    }

    private fun installMoveGesture(view: View) {
        var downX = 0f
        var downY = 0f
        var startBounds = Rect()
        var moved = false
        var lastTapUp = 0L
        var moveTarget = MoveTarget.None
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startBounds = Rect(activeBounds ?: return@setOnTouchListener false)
                    moved = false
                    moveTarget = MoveTarget.None
                    updateMoveCue(view, moveTarget)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).roundToInt()
                    val dy = (event.rawY - downY).roundToInt()
                    moved = moved || abs(dx) > 4.dp || abs(dy) > 4.dp
                    val screen = screenBounds()
                    val rawLeft = startBounds.left + dx
                    val rawTop = startBounds.top + dy
                    val maxLeft = (screen.width() - startBounds.width()).coerceAtLeast(0)
                    val previousTarget = moveTarget
                    moveTarget = resolveMoveTarget(
                        rawLeft = rawLeft,
                        rawTop = rawTop,
                        windowWidth = startBounds.width(),
                        screenWidth = screen.width(),
                        windowHeight = startBounds.height(),
                        screenHeight = screen.height(),
                        edgePushPx = EDGE_PUSH_DP.dp,
                        islandHalfWidthPx = ISLAND_TARGET_HALF_WIDTH_DP.dp
                    )
                    if (moveTarget != previousTarget) {
                        updateMoveCue(view, moveTarget)
                        if (moveTarget != MoveTarget.None) {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                        }
                    }
                    val left = rawLeft.coerceIn(0, maxLeft)
                    val top = rawTop
                        .coerceIn(0, (screen.height() - startBounds.height()).coerceAtLeast(0))
                    applyBounds(Rect(left, top, left + startBounds.width(), top + startBounds.height()))
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val now = SystemClock.uptimeMillis()
                    if (!moved) view.performClick()
                    when {
                        moved && moveTarget == MoveTarget.Island -> backgroundActiveTask()
                        moved && moveTarget == MoveTarget.Left -> parkActiveTask(
                            onLeft = true,
                            // The bubble is placed where the thumb releases the handle, not at
                            // the former centre of the window.
                            centerY = event.rawY.roundToInt()
                        )
                        moved && moveTarget == MoveTarget.Right -> parkActiveTask(
                            onLeft = false,
                            centerY = event.rawY.roundToInt()
                        )
                        moved && moveTarget == MoveTarget.Fullscreen -> openActiveFullscreenAndParkSiblings()
                        !moved && now - lastTapUp <= DOUBLE_TAP_TIMEOUT_MS -> {
                            lastTapUp = 0L
                            minimizeControls()
                        }
                        else -> {
                            if (!moved) lastTapUp = now
                            submitCurrentBounds(force = true)
                            resyncAfterGesture()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    moveTarget = MoveTarget.None
                    updateMoveCue(view, moveTarget)
                    submitCurrentBounds(force = true)
                    resyncAfterGesture()
                    true
                }
                else -> false
            }
        }
    }

    private fun installResizeGesture(view: View, corner: Corner) {
        var downX = 0f
        var downY = 0f
        var startBounds = Rect()
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startBounds = Rect(activeBounds ?: return@setOnTouchListener false)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).roundToInt()
                    val dy = (event.rawY - downY).roundToInt()
                    val screen = screenBounds()
                    val left = if (corner == Corner.TopLeft || corner == Corner.BottomLeft) {
                        (startBounds.left + dx).coerceIn(0, startBounds.right - MIN_WIDTH_DP.dp)
                    } else startBounds.left
                    val right = if (corner == Corner.TopRight || corner == Corner.BottomRight) {
                        (startBounds.right + dx).coerceIn(startBounds.left + MIN_WIDTH_DP.dp, screen.right)
                    } else startBounds.right
                    val top = if (corner == Corner.TopLeft || corner == Corner.TopRight) {
                        (startBounds.top + dy).coerceIn(0, startBounds.bottom - MIN_HEIGHT_DP.dp)
                    } else startBounds.top
                    val bottom = if (corner == Corner.BottomLeft || corner == Corner.BottomRight) {
                        (startBounds.bottom + dy).coerceIn(startBounds.top + MIN_HEIGHT_DP.dp, screen.bottom)
                    } else startBounds.bottom
                    applyBounds(Rect(left, top, right, bottom))
                    true
                }
                MotionEvent.ACTION_UP -> {
                    view.performClick()
                    submitCurrentBounds(force = true)
                    resyncAfterGesture()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    submitCurrentBounds(force = true)
                    resyncAfterGesture()
                    true
                }
                else -> false
            }
        }
    }

    private fun backgroundActiveTask() {
        val taskId = activeTaskId ?: return
        val sibling = trackedWindows.values.firstOrNull { it.taskId != taskId }
        scope.launch {
            ShizukuManager.minimizeTask(taskId)
                .onFailure {
                    android.util.Log.w(TAG, "Unable to minimize task $taskId", it)
                    Toast.makeText(context, "Réduction native indisponible", Toast.LENGTH_SHORT).show()
                }
                .onSuccess {
                    trackedWindows.remove(taskId)
                    removeActiveViews()
                    activeTaskId = null
                    activePackageName = null
                    activeBounds = null
                    activeParkingSlot = null
                    controlsMinimized = false
                    PerformanceDiagnostics.setWindowControlsVisible(false)
                    sibling?.let { activate(it.taskId, it.bounds, it.packageName, it.parkingSlot) }
                }
        }
    }

    private fun parkActiveTask(onLeft: Boolean, centerY: Int = activeBounds?.centerY() ?: 0) {
        val taskId = activeTaskId ?: return
        val packageName = activePackageName ?: return
        val restoreBounds = Rect(activeBounds ?: return)
        val nextWindow = trackedWindows.values.firstOrNull { it.taskId != taskId }
        scope.launch {
            // This is deliberately a task-level operation, not HOME. The latter backgrounds the
            // whole display and was closing the user's visible fullscreen scene with it.
            ShizukuManager.minimizeTask(taskId)
                .onFailure {
                    android.util.Log.w(TAG, "Unable to park task $taskId", it)
                    Toast.makeText(context, "Impossible de réduire cette fenêtre", Toast.LENGTH_SHORT).show()
                }
                .onSuccess {
                    removeActiveViews()
                    createParkedBubble(taskId, packageName, restoreBounds, onLeft, centerY)
                    trackedWindows.remove(taskId)
                    activeTaskId = null
                    activePackageName = null
                    activeBounds = null
                    activeParkingSlot = null
                    controlsMinimized = false
                    PerformanceDiagnostics.setWindowControlsVisible(false)
                    // The remaining window is still on screen: immediately put its controls on
                    // top rather than waiting for a Home/focus accessibility event.
                    nextWindow?.let { sibling ->
                        activate(sibling.taskId, sibling.bounds, sibling.packageName, sibling.parkingSlot)
                    }
                }
        }
    }

    /** Dragging the move handle below the screen promotes the active app to fullscreen and
     * turns every other tracked freeform task into a side bubble without killing it. */
    private fun openActiveFullscreenAndParkSiblings() {
        val activeId = activeTaskId ?: return
        val activePackage = activePackageName ?: return
        val siblings = trackedWindows.values.filter { it.taskId != activeId }.toList()
        scope.launch {
            promoteTaskFullscreen(activeId, activePackage)
                .onFailure {
                    android.util.Log.w(TAG, "Unable to promote task $activeId fullscreen", it)
                    Toast.makeText(context, "Impossible d’ouvrir la fenêtre en plein écran", Toast.LENGTH_SHORT).show()
                }
                .onSuccess {
                    removeActiveViews()
                    val screenCenter = screenBounds().centerX()
                    siblings.forEach { sibling ->
                        val slot = sibling.parkingSlot ?: ParkingSlot(
                            onLeft = sibling.bounds.centerX() < screenCenter,
                            centerY = sibling.bounds.centerY()
                        )
                        createParkedBubble(
                            sibling.taskId,
                            sibling.packageName,
                            sibling.bounds,
                            slot.onLeft,
                            slot.centerY
                        )
                    }
                    trackedWindows.clear()
                    activeTaskId = null
                    activePackageName = null
                    activeBounds = null
                    activeParkingSlot = null
                    controlsMinimized = false
                    PerformanceDiagnostics.setWindowControlsVisible(false)
                }
        }
    }

    private fun createParkedBubble(
        taskId: Int,
        packageName: String,
        restoreBounds: Rect,
        onLeft: Boolean,
        centerY: Int
    ) {
        parkedTasks.remove(taskId)?.let { removeView(it.handle) }
        lateinit var parkedTask: ParkedTask
        val sideHandle = appIconView(packageName).also { view ->
            installParkedHandleGesture(
                view = view,
                initialOnLeft = onLeft,
                initialCenterY = centerY,
                onTap = {
                    parkedTasks.values.firstOrNull { it.handle === view }?.let(::restoreParkedWindow)
                },
                onLongPress = {
                    parkedTasks.values.firstOrNull { it.handle === view }?.let(::openParkedWindowFullscreen)
                },
                onPositionSettled = { side, y ->
                    parkedTask.onLeft = side
                    parkedTask.centerY = y
                },
                onDismissed = {
                    parkedTasks.entries.removeAll { it.value.handle === view }
                    trackedWindows.remove(parkedTask.taskId)
                    removeView(view)
                }
            )
            addView(view, sideHandleParams(onLeft, centerY))
        }
        parkedTask = ParkedTask(taskId, packageName, restoreBounds, sideHandle, onLeft, centerY)
        parkedTasks[taskId] = parkedTask
    }

    private fun restoreParkedWindow(parked: ParkedTask) {
        if (parked.restoring) return
        parked.restoring = true
        Toast.makeText(context, "Ouverture…", Toast.LENGTH_SHORT).show()
        scope.launch {
            // Restore the exact task that was parked.  Looking it up by package created a
            // duplicate task when the same app had been launched more than once.
            val resize = ShizukuManager.resizeTask(parked.taskId, parked.restoreBounds)
            if (resize.isFailure) {
                parked.restoring = false
                android.util.Log.w(TAG, "Unable to restore parked task", resize.exceptionOrNull())
                Toast.makeText(context, "Impossible d’ouvrir la fenêtre", Toast.LENGTH_SHORT).show()
                return@launch
            }
            // Prefer reordering the exact task. Launching an activity by package may create a
            // second root task on Android 17; the existing ActivityOptions path is retained only
            // as a compatibility fallback for devices where shell Binder access is restricted.
            val foreground = ShizukuManager.bringTaskToFront(parked.taskId)
            if (foreground.isFailure) {
                android.util.Log.w(TAG, "Direct task restore unavailable; using activity fallback", foreground.exceptionOrNull())
                val launch = launchPackage(parked.packageName, AppLaunchMode.Freeform, parked.restoreBounds)
                if (launch.isFailure) {
                    parked.restoring = false
                    android.util.Log.w(TAG, "Unable to foreground restored task", launch.exceptionOrNull())
                    Toast.makeText(context, "Impossible d’ouvrir la fenêtre", Toast.LENGTH_SHORT).show()
                    return@launch
                }
            }
            parkedTasks.entries.removeAll { it.value === parked }
            removeView(parked.handle)
            activate(
                parked.taskId,
                parked.restoreBounds,
                parked.packageName,
                ParkingSlot(parked.onLeft, parked.centerY)
            )
        }
    }

    private fun openParkedWindowFullscreen(parked: ParkedTask) {
        Toast.makeText(context, "Ouverture en plein écran…", Toast.LENGTH_SHORT).show()
        scope.launch {
            launchPackage(parked.packageName, AppLaunchMode.Fullscreen, bounds = null)
                .onFailure {
                    Toast.makeText(context, "Impossible d’ouvrir l’app", Toast.LENGTH_SHORT).show()
                }
            // The bubble deliberately remains available to recall the app in freeform later.
            hideActiveControls()
        }
    }

    /**
     * A start request returning successfully does not mean that WindowManager accepted its
     * fullscreen mode. Do not park sibling windows until the promoted task has actually left
     * freeform; otherwise a failed promotion looked like every window had disappeared.
     */
    private suspend fun promoteTaskFullscreen(taskId: Int, packageName: String): Result<Unit> {
        return launchPackage(packageName, AppLaunchMode.Fullscreen, bounds = null)
            .mapCatching {
                delay(FULLSCREEN_PROMOTION_SETTLE_MS)
                val task = ShizukuManager.findTaskInfo(packageName).getOrElse { error ->
                    throw IllegalStateException("Fullscreen state could not be verified", error)
                }
                check(!task.isFreeform) { "Task $taskId stayed in freeform mode" }
            }
    }

    private suspend fun launchPackage(
        packageName: String,
        mode: AppLaunchMode,
        bounds: Rect?
    ): Result<String> {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return Result.failure(IllegalStateException("No launcher activity for $packageName"))
        val componentName = launchIntent.component?.flattenToShortString()
        // Fullscreen is the one path where the shell launch has an explicit windowing-mode
        // contract. Keep direct ActivityOptions for freeform/split fallback paths, because they
        // preserve the in-app task more reliably on devices that restrict shell launches.
        if (mode == AppLaunchMode.Fullscreen &&
            componentName != null &&
            ShizukuManager.hasPermission()
        ) {
            return ShizukuManager.launchAppWindow(componentName, mode, bounds = null)
        }
        // Android 17 can leave a shell-launched freeform task behind the foreground task.
        // The AccessibilityService context is allowed to launch the activity directly, and this
        // is the same safe ActivityOptions path used by the Island app dock.
        return runCatching {
            // Reorder the existing task. MULTIPLE_TASK was creating a new hidden freeform root
            // for each bubble tap on Android 17.
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            if (mode == AppLaunchMode.Fullscreen) {
                context.startActivity(launchIntent)
            } else {
                val options = ActivityOptions.makeBasic()
                if (mode == AppLaunchMode.Freeform && bounds != null) options.setLaunchBounds(bounds)
                val bundle = options.toBundle() ?: android.os.Bundle()
                bundle.putInt(
                    "android.activity.windowingMode",
                    if (mode == AppLaunchMode.SplitScreen) WINDOWING_MODE_SPLIT_SCREEN_PRIMARY else WINDOWING_MODE_FREEFORM
                )
                context.startActivity(launchIntent, bundle)
            }
            "Native activity launch requested"
        }
    }

    private fun reconcileTaskIdentity(packageName: String, newTaskId: Int, bounds: Rect) {
        val oldTaskId = activeTaskId
        if (oldTaskId == newTaskId) {
            trackedWindows[newTaskId]?.bounds = Rect(bounds)
            return
        }
        val previous = oldTaskId?.let(trackedWindows::remove)
        activeTaskId = newTaskId
        trackedWindows[newTaskId] = TrackedWindow(
            taskId = newTaskId,
            packageName = packageName,
            bounds = Rect(bounds),
            parkingSlot = previous?.parkingSlot ?: activeParkingSlot
        )
    }

    private fun parkBubbleWindowsAfterRealHome() {
        rememberActiveWindow()
        val activeId = activeTaskId
        val screenCenter = screenBounds().centerX()
        val windowsToPark = trackedWindows.values
            .toList()
        val activeWillBeParked = windowsToPark.any { it.taskId == activeId }
        if (activeWillBeParked) removeActiveViews()
        windowsToPark.forEach { window ->
            // A real Home hides every freeform task. Preserve every known task as a bubble,
            // including a second window that has not previously been side-parked.
            val slot = window.parkingSlot ?: ParkingSlot(
                onLeft = window.bounds.centerX() < screenCenter,
                centerY = window.bounds.centerY()
            )
            createParkedBubble(window.taskId, window.packageName, window.bounds, slot.onLeft, slot.centerY)
            trackedWindows.remove(window.taskId)
        }
        if (activeWillBeParked) {
            activeTaskId = null
            activePackageName = null
            activeBounds = null
            activeParkingSlot = null
            controlsMinimized = false
            PerformanceDiagnostics.setWindowControlsVisible(false)
        }
    }

    private fun resyncAfterGesture() {
        val packageName = activePackageName ?: return
        activeTaskId ?: return
        resyncJob?.cancel()
        resyncJob = scope.launch {
            delay(220)
            ShizukuManager.findTaskInfo(packageName).getOrNull()?.let { info ->
                if (info.bounds != null) {
                    reconcileTaskIdentity(packageName, info.taskId, info.bounds)
                    activeBounds = Rect(info.bounds)
                    updateControls(info.bounds)
                }
            }
        }
    }

    private fun installParkedHandleGesture(
        view: View,
        initialOnLeft: Boolean,
        initialCenterY: Int,
        onTap: () -> Unit,
        onLongPress: () -> Unit,
        onPositionSettled: (Boolean, Int) -> Unit,
        onDismissed: () -> Unit
    ) {
        var downX = 0f
        var downY = 0f
        var moved = false
        var onLeft = initialOnLeft
        var centerY = initialCenterY
        var wasOverIsland = false
        var wasOverFullscreen = false
        var downAtMs = 0L
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    moved = false
                    downAtMs = SystemClock.uptimeMillis()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!moved && abs(dx) < PARKED_HANDLE_TOUCH_SLOP_DP.dp && abs(dy) < PARKED_HANDLE_TOUCH_SLOP_DP.dp) {
                        return@setOnTouchListener true
                    }
                    moved = true
                    centerY = event.rawY.roundToInt()
                    updateView(view, floatingBubbleParams(event.rawX.roundToInt(), centerY))
                    val target = resolveBubbleDropTarget(
                        rawX = event.rawX,
                        rawY = event.rawY,
                        screenWidth = screenBounds().width(),
                        screenHeight = screenBounds().height(),
                        islandBottomPx = ISLAND_BUBBLE_DROP_BOTTOM_DP.dp,
                        islandHalfWidthPx = ISLAND_TARGET_HALF_WIDTH_DP.dp,
                        bottomTargetInsetPx = BUBBLE_FULLSCREEN_DROP_INSET_DP.dp
                    )
                    val overIsland = target == BubbleDropTarget.Island
                    val overFullscreen = target == BubbleDropTarget.Fullscreen
                    if ((overIsland && !wasOverIsland) || (overFullscreen && !wasOverFullscreen)) {
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                    wasOverIsland = overIsland
                    wasOverFullscreen = overFullscreen
                    view.alpha = if (target == BubbleDropTarget.None) 1f else 0.62f
                    view.scaleX = if (target == BubbleDropTarget.None) 1f else 0.82f
                    view.scaleY = if (target == BubbleDropTarget.None) 1f else 0.82f
                    true
                }
                MotionEvent.ACTION_UP -> {
                    view.alpha = 1f
                    view.scaleX = 1f
                    view.scaleY = 1f
                    wasOverIsland = false
                    wasOverFullscreen = false
                    when (resolveBubbleReleaseAction(moved, SystemClock.uptimeMillis() - downAtMs)) {
                        BubbleReleaseAction.Fullscreen -> {
                            view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                            onLongPress()
                        }
                        BubbleReleaseAction.Windowed -> {
                            view.performClick()
                            onTap()
                        }
                        BubbleReleaseAction.Drag -> when (resolveBubbleDropTarget(
                            rawX = event.rawX,
                            rawY = event.rawY,
                            screenWidth = screenBounds().width(),
                            screenHeight = screenBounds().height(),
                            islandBottomPx = ISLAND_BUBBLE_DROP_BOTTOM_DP.dp,
                            islandHalfWidthPx = ISLAND_TARGET_HALF_WIDTH_DP.dp,
                            bottomTargetInsetPx = BUBBLE_FULLSCREEN_DROP_INSET_DP.dp
                        )) {
                            BubbleDropTarget.Island -> onDismissed()
                            BubbleDropTarget.Fullscreen -> {
                                view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                                onLongPress()
                            }
                            BubbleDropTarget.None -> {
                                onLeft = event.rawX < screenBounds().width() / 2f
                                centerY = event.rawY.roundToInt()
                                updateView(view, sideHandleParams(onLeft, centerY))
                                onPositionSettled(onLeft, centerY)
                            }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    view.alpha = 1f
                    view.scaleX = 1f
                    view.scaleY = 1f
                    wasOverIsland = false
                    wasOverFullscreen = false
                    updateView(view, sideHandleParams(onLeft, centerY))
                    onPositionSettled(onLeft, centerY)
                    true
                }
                else -> false
            }
        }
    }

    private fun applyBounds(bounds: Rect) {
        activeBounds = Rect(bounds)
        activeTaskId?.let { taskId -> trackedWindows[taskId]?.bounds = Rect(bounds) }
        updateControls(bounds)
        submitCurrentBounds()
    }

    private fun updateControls(bounds: Rect, force: Boolean = false) {
        val now = SystemClock.uptimeMillis()
        if (!force && now - lastOverlayUpdate < OVERLAY_FRAME_MS) return
        if (!force && lastControlBounds == bounds) return
        lastOverlayUpdate = now
        lastControlBounds = Rect(bounds)
        updateView(bottomHandle, bottomHandleParams(bounds))
        updateView(restoreHandle, restoreHandleParams(bounds))
        cornerHandles.forEach { (corner, view) -> updateView(view, cornerParams(bounds, corner)) }
    }

    private fun submitCurrentBounds(force: Boolean = false) {
        val taskId = activeTaskId ?: return
        val bounds = activeBounds ?: return
        val now = SystemClock.uptimeMillis()
        if (!force && now - lastResizeSubmit < RESIZE_COMMAND_INTERVAL_MS) return
        lastResizeSubmit = now
        resizeRequests.trySend(ResizeRequest(taskId, Rect(bounds)))
    }

    private fun updateMoveCue(view: View, target: MoveTarget) {
        val textView = view as? TextView ?: return
        textView.text = when (target) {
            MoveTarget.None -> "—"
            MoveTarget.Island -> "PiP"
            MoveTarget.Left -> "◀"
            MoveTarget.Right -> "▶"
            MoveTarget.Fullscreen -> "⛶"
        }
        val color = when (target) {
            MoveTarget.None -> Color.argb(104, 18, 18, 22)
            MoveTarget.Island -> Color.argb(190, 16, 185, 129)
            MoveTarget.Left, MoveTarget.Right -> Color.argb(190, 59, 130, 246)
            MoveTarget.Fullscreen -> Color.argb(190, 168, 85, 247)
        }
        textView.background = controlBackground(
            HANDLE_HEIGHT_DP / 2f,
            color,
            insetHorizontalDp = HANDLE_VISUAL_INSET_X_DP,
            insetVerticalDp = HANDLE_VISUAL_INSET_Y_DP
        )
    }

    private fun removeActiveViews() {
        removeView(bottomHandle)
        removeView(restoreHandle)
        cornerHandles.values.forEach(::removeView)
        bottomHandle = null
        restoreHandle = null
        cornerHandles.clear()
        lastControlBounds = null
    }

    private fun addView(view: View, params: WindowManager.LayoutParams) {
        runCatching { windowManager.addView(view, params) }
            .onFailure { android.util.Log.w(TAG, "Unable to add experimental handle", it) }
    }

    private fun removeView(view: View?) {
        if (view != null) runCatching { windowManager.removeViewImmediate(view) }
    }

    private fun updateView(view: View?, params: WindowManager.LayoutParams) {
        if (view?.isAttachedToWindow == true) runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun handleView(label: String, widthDp: Int, heightDp: Int): TextView = TextView(context).apply {
        text = label
        setTextColor(Color.argb(190, 255, 255, 255))
        textSize = 10f
        gravity = Gravity.CENTER
        isClickable = true
        elevation = 1.dp.toFloat()
        background = controlBackground(
            heightDp / 2f,
            insetHorizontalDp = HANDLE_VISUAL_INSET_X_DP,
            insetVerticalDp = HANDLE_VISUAL_INSET_Y_DP
        )
    }

    private fun cornerView(): View = View(context).apply {
        isClickable = true
        elevation = 1.dp.toFloat()
        background = controlBackground(
            CORNER_SIZE_DP / 2f,
            insetHorizontalDp = CORNER_VISUAL_INSET_DP,
            insetVerticalDp = CORNER_VISUAL_INSET_DP
        )
    }

    private fun appIconView(packageName: String): ImageView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(5.dp, 5.dp, 5.dp, 5.dp)
        setImageDrawable(runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull())
        elevation = 5.dp.toFloat()
        background = controlBackground(SIDE_HANDLE_DP / 2f)
    }

    private fun controlBackground(
        cornerRadiusDp: Float,
        fillColor: Int = Color.argb(104, 18, 18, 22),
        insetHorizontalDp: Int = 0,
        insetVerticalDp: Int = 0
    ): Drawable {
        val shape = GradientDrawable().apply {
        setColor(fillColor)
        cornerRadius = cornerRadiusDp * density
            setStroke(1.dp, Color.argb(52, 255, 255, 255))
        }
        return if (insetHorizontalDp > 0 || insetVerticalDp > 0) {
            InsetDrawable(
                shape,
                insetHorizontalDp.dp,
                insetVerticalDp.dp,
                insetHorizontalDp.dp,
                insetVerticalDp.dp
            )
        } else {
            shape
        }
    }

    private fun bottomHandleParams(bounds: Rect) = params(HANDLE_WIDTH_DP.dp, HANDLE_HEIGHT_DP.dp).apply {
        x = bounds.left + (bounds.width() - width) / 2
        y = (bounds.bottom - height - HANDLE_BOTTOM_INSET_DP.dp).coerceAtLeast(bounds.top)
    }

    private fun restoreHandleParams(bounds: Rect) = params(RESTORE_WIDTH_DP.dp, RESTORE_HEIGHT_DP.dp).apply {
        x = bounds.left + (bounds.width() - width) / 2
        y = (bounds.bottom - height - 3.dp).coerceAtLeast(bounds.top)
    }

    private fun cornerParams(bounds: Rect, corner: Corner) = params(CORNER_SIZE_DP.dp, CORNER_SIZE_DP.dp).apply {
        val overlap = CORNER_EDGE_OVERLAP_DP.dp
        x = when (corner) {
            Corner.TopLeft, Corner.BottomLeft -> bounds.left - width + overlap
            Corner.TopRight, Corner.BottomRight -> bounds.right - overlap
        }.coerceIn(0, screenBounds().right - width)
        y = when (corner) {
            Corner.TopLeft, Corner.TopRight -> bounds.top - height + overlap
            Corner.BottomLeft, Corner.BottomRight -> bounds.bottom - overlap
        }.coerceIn(0, screenBounds().bottom - height)
    }

    private fun sideHandleParams(bounds: Rect, onLeft: Boolean) = params(SIDE_HANDLE_DP.dp, SIDE_HANDLE_DP.dp).apply {
        x = if (onLeft) -SIDE_HANDLE_DP.dp / 4 else screenBounds().right - (SIDE_HANDLE_DP.dp * 3 / 4)
        y = (bounds.centerY() - height / 2).coerceIn(0, screenBounds().bottom - height)
    }

    private fun sideHandleParams(onLeft: Boolean, centerY: Int) = params(SIDE_HANDLE_DP.dp, SIDE_HANDLE_DP.dp).apply {
        x = if (onLeft) -SIDE_HANDLE_DP.dp / 4 else screenBounds().right - (SIDE_HANDLE_DP.dp * 3 / 4)
        y = (centerY - height / 2).coerceIn(0, screenBounds().bottom - height)
    }

    private fun floatingBubbleParams(centerX: Int, centerY: Int) = params(SIDE_HANDLE_DP.dp, SIDE_HANDLE_DP.dp).apply {
        x = (centerX - width / 2).coerceIn(0, screenBounds().right - width)
        y = (centerY - height / 2).coerceIn(0, screenBounds().bottom - height)
    }

    private fun rememberActiveWindow() {
        val taskId = activeTaskId ?: return
        val packageName = activePackageName ?: return
        val bounds = activeBounds ?: return
        trackedWindows[taskId] = TrackedWindow(taskId, packageName, Rect(bounds), activeParkingSlot)
    }

    private fun params(width: Int, height: Int) = WindowManager.LayoutParams(
        width,
        height,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }

    private fun screenBounds(): Rect {
        val metrics = context.resources.displayMetrics
        return Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
    }

    private val Int.dp: Int get() = (this * density).roundToInt()

    internal companion object {
        internal fun resolveBubbleReleaseAction(
            moved: Boolean,
            durationMs: Long
        ): BubbleReleaseAction = when {
            moved -> BubbleReleaseAction.Drag
            durationMs >= BUBBLE_LONG_PRESS_MS -> BubbleReleaseAction.Fullscreen
            else -> BubbleReleaseAction.Windowed
        }

        fun resolveMoveTarget(
            rawLeft: Int,
            rawTop: Int,
            windowWidth: Int,
            screenWidth: Int,
            windowHeight: Int,
            screenHeight: Int,
            edgePushPx: Int,
            islandHalfWidthPx: Int
        ): MoveTarget {
            val maxLeft = (screenWidth - windowWidth).coerceAtLeast(0)
            val maxTop = (screenHeight - windowHeight).coerceAtLeast(0)
            return when {
                rawTop <= -edgePushPx &&
                    abs(rawLeft + windowWidth / 2 - screenWidth / 2) <= islandHalfWidthPx -> MoveTarget.Island
                rawTop >= maxTop + edgePushPx -> MoveTarget.Fullscreen
                rawLeft <= -edgePushPx -> MoveTarget.Left
                rawLeft >= maxLeft + edgePushPx -> MoveTarget.Right
                else -> MoveTarget.None
            }
        }

        fun isBubbleOverIsland(
            rawX: Float,
            rawY: Float,
            screenWidth: Int,
            islandBottomPx: Int,
            islandHalfWidthPx: Int
        ): Boolean = rawY in 0f..islandBottomPx.toFloat() &&
            abs(rawX - screenWidth / 2f) <= islandHalfWidthPx

        fun resolveBubbleDropTarget(
            rawX: Float,
            rawY: Float,
            screenWidth: Int,
            screenHeight: Int,
            islandBottomPx: Int,
            islandHalfWidthPx: Int,
            bottomTargetInsetPx: Int
        ): BubbleDropTarget = when {
            rawY >= screenHeight - bottomTargetInsetPx -> BubbleDropTarget.Fullscreen
            isBubbleOverIsland(rawX, rawY, screenWidth, islandBottomPx, islandHalfWidthPx) ->
                BubbleDropTarget.Island
            else -> BubbleDropTarget.None
        }

        const val TAG = "WindowControls"
        const val WINDOWING_MODE_FREEFORM = 5
        const val WINDOWING_MODE_SPLIT_SCREEN_PRIMARY = 3
        const val HANDLE_WIDTH_DP = 70
        const val HANDLE_HEIGHT_DP = 18
        const val HANDLE_VISUAL_INSET_X_DP = 6
        const val HANDLE_VISUAL_INSET_Y_DP = 2
        const val HANDLE_BOTTOM_INSET_DP = 5
        const val RESTORE_WIDTH_DP = 48
        const val RESTORE_HEIGHT_DP = 18
        const val CORNER_SIZE_DP = 38
        const val CORNER_VISUAL_INSET_DP = 10
        const val CORNER_EDGE_OVERLAP_DP = 6
        const val SIDE_HANDLE_DP = 38
        const val PARKED_HANDLE_TOUCH_SLOP_DP = 8
        const val EDGE_PUSH_DP = 28
        const val ISLAND_TARGET_HALF_WIDTH_DP = 150
        const val ISLAND_BUBBLE_DROP_BOTTOM_DP = 110
        const val BUBBLE_FULLSCREEN_DROP_INSET_DP = 44
        const val MIN_WIDTH_DP = 240
        const val MIN_HEIGHT_DP = 260
        const val DOUBLE_TAP_TIMEOUT_MS = 350L
        const val BUBBLE_LONG_PRESS_MS = 420L
        const val FOREGROUND_RECONCILE_DELAY_MS = 90L
        const val FOREGROUND_RECONCILE_THROTTLE_MS = 450L
        const val FULLSCREEN_PROMOTION_SETTLE_MS = 180L
        const val OVERLAY_FRAME_MS = 32L
        const val RESIZE_COMMAND_INTERVAL_MS = 33L
    }
}
