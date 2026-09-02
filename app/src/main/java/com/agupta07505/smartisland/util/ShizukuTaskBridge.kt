/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.util

import android.app.ActivityManager
import android.content.ComponentName
import android.graphics.Rect
import android.view.Display
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper

/**
 * Optional direct Binder access to ActivityTaskManager through Shizuku's shell identity.
 *
 * Android intentionally does not expose task inspection as a public SDK API.  Falling back to
 * the established shell implementation is deliberate: no task mutation is attempted merely
 * because a hidden API happens to be present on one build.
 */
internal object ShizukuTaskBridge {

    data class Snapshot(
        val taskId: Int,
        val packageName: String?,
        val bounds: Rect?,
        val isFreeform: Boolean,
        val isVisible: Boolean,
        val token: Any?
    )

    suspend fun listTasks(): Result<List<Snapshot>> = withContext(Dispatchers.IO) {
        if (!ShizukuManager.hasPermission()) {
            return@withContext Result.failure(IllegalStateException("Shizuku is unavailable"))
        }
        runCatching {
            val manager = activityTaskManager()
            val getTasks = hiddenMethods(manager.javaClass)
                .firstOrNull { method ->
                    method.name == "getTasks" &&
                        method.parameterTypes.count { it == Int::class.javaPrimitiveType } >= 1
                }
                ?: error("ActivityTaskManager#getTasks is unavailable")
            val result = getTasks.invoke(manager, *getTasksArguments(getTasks.parameterTypes))
            unwrapList(result).mapNotNull(::snapshotOf)
        }
    }

    /**
     * Sends exactly one task behind the visible task stack. This is the task-level primitive
     * used by Android's desktop shell to minimize a freeform window. It is intentionally not
     * emulated with HOME: HOME changes the whole display scene.
     */
    suspend fun minimizeTask(taskId: Int): Result<Unit> = withContext(Dispatchers.IO) {
        if (taskId < 0) return@withContext Result.failure(IllegalArgumentException("Invalid task id"))
        if (!ShizukuManager.hasPermission()) {
            return@withContext Result.failure(IllegalStateException("Shizuku is unavailable"))
        }
        runCatching {
            reorderTask(taskId, onTop = false)
            Unit
        }
    }

    /** Waits for WindowManager to commit the reordering before the caller creates a bubble. */
    suspend fun minimizeAndVerify(taskId: Int): Result<Unit> {
        return minimizeTask(taskId).mapCatching {
            delay(MINIMIZE_SETTLE_MS)
            val target = listTasks().getOrElse { error ->
                throw IllegalStateException("Task minimized but state could not be verified", error)
            }.firstOrNull { it.taskId == taskId }
            check(target == null || !target.isVisible) { "Task $taskId is still visible after minimize" }
        }
    }

    /** Brings an existing task forward without relaunching its root activity. */
    suspend fun bringToFrontAndVerify(taskId: Int): Result<Unit> = withContext(Dispatchers.IO) {
        if (taskId < 0) return@withContext Result.failure(IllegalArgumentException("Invalid task id"))
        if (!ShizukuManager.hasPermission()) {
            return@withContext Result.failure(IllegalStateException("Shizuku is unavailable"))
        }
        runCatching {
            reorderTask(taskId, onTop = true)
            delay(MINIMIZE_SETTLE_MS)
            val target = listTasks().getOrElse { error ->
                throw IllegalStateException("Task foreground state could not be verified", error)
            }.firstOrNull { it.taskId == taskId }
            check(target?.isVisible == true) { "Task $taskId is not visible after foreground request" }
        }
    }

    private fun activityTaskManager(): Any {
        val service = SystemServiceHelper.getSystemService("activity_task")
            ?: error("activity_task service unavailable")
        val stub = Class.forName("android.app.IActivityTaskManager\$Stub")
        val asInterface = hiddenMethods(stub)
            .firstOrNull { it.name == "asInterface" && it.parameterTypes.size == 1 }
            ?: error("IActivityTaskManager.Stub#asInterface unavailable")
        return asInterface.invoke(null, ShizukuBinderWrapper(service))
            ?: error("ActivityTaskManager binder unavailable")
    }

    /**
     * Android's desktop shell minimizes/restores tasks through WindowContainerTransaction
     * reordering. `moveTaskToBack` disappeared from modern IActivityTaskManager, which made the
     * old reflective call fail on Android 17 before it could hide a freeform window.
     */
    private suspend fun reorderTask(taskId: Int, onTop: Boolean) {
        val task = listTasks().getOrElse { error ->
            throw IllegalStateException("Task state could not be resolved", error)
        }.firstOrNull { it.taskId == taskId }
            ?: error("Task $taskId is no longer running")
        val token = task.token ?: error("Task $taskId has no WindowManager token")
        val manager = activityTaskManager()
        val rawOrganizer = hiddenMethods(manager.javaClass)
            .firstOrNull { it.name == "getWindowOrganizerController" && it.parameterTypes.isEmpty() }
            ?.invoke(manager)
            ?: error("WindowOrganizerController is unavailable")
        val organizer = wrapRemoteInterface(
            rawOrganizer,
            "android.window.IWindowOrganizerController\$Stub"
        )
        val transaction = Class.forName("android.window.WindowContainerTransaction")
            .getDeclaredConstructor()
            .apply { isAccessible = true }
            .newInstance()
        val reorder = hiddenMethods(transaction.javaClass)
            .firstOrNull { method ->
                method.name == "reorder" && method.parameterTypes.size in 2..3 &&
                    method.parameterTypes.drop(1).all { it == Boolean::class.javaPrimitiveType }
            } ?: error("WindowContainerTransaction#reorder is unavailable")
        val reorderArgs = if (reorder.parameterTypes.size == 3) {
            arrayOf(token, onTop, true)
        } else {
            arrayOf(token, onTop)
        }
        reorder.invoke(transaction, *reorderArgs)
        val apply = hiddenMethods(organizer.javaClass)
            .firstOrNull { method ->
                method.name == "applyTransaction" && method.parameterTypes.size == 1
            } ?: error("WindowOrganizerController#applyTransaction is unavailable")
        apply.invoke(organizer, transaction)
    }

    private fun wrapRemoteInterface(rawInterface: Any, stubClassName: String): Any {
        val binder = hiddenMethods(rawInterface.javaClass)
            .firstOrNull { it.name == "asBinder" && it.parameterTypes.isEmpty() }
            ?.invoke(rawInterface)
            ?: error("System interface binder unavailable")
        val stub = Class.forName(stubClassName)
        val asInterface = hiddenMethods(stub)
            .firstOrNull { it.name == "asInterface" && it.parameterTypes.size == 1 }
            ?: error("$stubClassName#asInterface unavailable")
        return asInterface.invoke(null, ShizukuBinderWrapper(binder as android.os.IBinder))
            ?: error("Wrapped system interface unavailable")
    }

    private fun getTasksArguments(parameterTypes: Array<Class<*>>): Array<Any?> {
        var integerIndex = 0
        return parameterTypes.map { type ->
            when {
                type == Int::class.javaPrimitiveType -> {
                    integerIndex += 1
                    // getTasks(maxNum, ..., displayId): requesting a bounded list is sufficient
                    // for window controls, while -1 asks for every display when present.
                    if (integerIndex == 1) 64 else Display.INVALID_DISPLAY
                }
                type == Boolean::class.javaPrimitiveType -> false
                else -> null
            }
        }.toTypedArray()
    }

    private fun unwrapList(value: Any?): List<Any> = when (value) {
        is List<*> -> value.filterNotNull()
        null -> emptyList()
        else -> {
            val getter = hiddenMethods(value.javaClass).firstOrNull {
                it.name == "getList" && it.parameterTypes.isEmpty()
            } ?: error("Task result cannot be read")
            (getter.invoke(value) as? List<*>)?.filterNotNull().orEmpty()
        }
    }

    private fun snapshotOf(value: Any): Snapshot? {
        val task = value as? ActivityManager.RunningTaskInfo ?: return null
        val component = task.topActivity ?: task.baseActivity ?: task.baseIntent.component
        return Snapshot(
            taskId = task.taskId,
            packageName = component?.packageName,
            bounds = readBounds(value),
            isFreeform = readWindowingMode(value) == WINDOWING_MODE_FREEFORM,
            isVisible = runCatching { task.isVisible }.getOrDefault(false),
            token = readTaskToken(value)
        )
    }

    /**
     * TaskInfo exposes its WindowContainerToken via a hidden/TestApi getter on recent Android
     * releases.  On Android 17 the backing field can be omitted from HiddenApiBypass's field
     * enumeration even though the getter is present, which previously made every side-park
     * request fail with "Task has no WindowManager token".
     */
    private fun readTaskToken(task: Any): Any? {
        val getter = (task.javaClass.methods.asList() + hiddenMethods(task.javaClass))
            .distinctBy { it.toGenericString() }
            .firstOrNull { it.name == "getToken" && it.parameterTypes.isEmpty() }
        val fromGetter = getter?.let { method ->
            runCatching {
                method.isAccessible = true
                method.invoke(task)
            }.getOrNull()
        }
        if (fromGetter != null) return fromGetter

        var type: Class<*>? = task.javaClass
        while (type != null) {
            val fromPublicField = runCatching { type.getField("token").get(task) }.getOrNull()
            if (fromPublicField != null) return fromPublicField
            type = type.superclass
        }
        return readField(task, "token")
    }

    private fun readBounds(task: Any): Rect? {
        val configuration = readField(task, "configuration") ?: return null
        val windowConfiguration = readField(configuration, "windowConfiguration") ?: return null
        val bounds = runCatching {
            hiddenMethods(windowConfiguration.javaClass)
                .firstOrNull { it.name == "getBounds" && it.parameterTypes.isEmpty() }
                ?.invoke(windowConfiguration) as? Rect
        }.getOrNull()
        return bounds?.takeIf { it.width() > 0 && it.height() > 0 }?.let(::Rect)
    }

    private fun readWindowingMode(task: Any): Int? {
        val configuration = readField(task, "configuration") ?: return null
        val windowConfiguration = readField(configuration, "windowConfiguration") ?: return null
        return runCatching {
            hiddenMethods(windowConfiguration.javaClass)
                .firstOrNull { it.name == "getWindowingMode" && it.parameterTypes.isEmpty() }
                ?.invoke(windowConfiguration) as? Int
        }.getOrNull()
    }

    private fun readField(target: Any, name: String): Any? {
        var type: Class<*>? = target.javaClass
        while (type != null) {
            val field = runCatching {
                HiddenApiBypass.getInstanceFields(type).firstOrNull { it.name == name }
            }.getOrNull()
            if (field != null) return runCatching { field.get(target) }.getOrNull()
            type = type.superclass
        }
        return null
    }

    private fun hiddenMethods(type: Class<*>): List<java.lang.reflect.Method> =
        HiddenApiBypass.getDeclaredMethods(type).filterIsInstance<java.lang.reflect.Method>()

    private const val WINDOWING_MODE_FREEFORM = 5
    private const val MINIMIZE_SETTLE_MS = 120L
}
