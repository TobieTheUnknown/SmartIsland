/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.util

import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import com.agupta07505.smartisland.service.SmartIslandNotificationListenerService
import com.agupta07505.smartisland.service.SmartIslandOverlayService
import com.agupta07505.smartisland.data.AppLaunchMode
import android.graphics.Rect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

object ShizukuManager {

    private val componentNamePattern = Regex("[A-Za-z0-9._$]+/[A-Za-z0-9._$]+")

    data class RunningTaskInfo(
        val taskId: Int,
        val bounds: Rect?,
        val isFreeform: Boolean,
        // Older shell parsing cannot always expose this flag.  Preserve the historical
        // optimistic behaviour for those compatibility results.
        val isVisible: Boolean = true,
        val packageName: String? = null
    )

    /**
     * Checks if the Shizuku app is installed on the device.
     * 100% crash proof against Throwable (including unit test stubs).
     */
    fun isInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Safely checks if the Shizuku service binder is currently alive and responsive.
     * Catches any Throwable (DeadObjectException, ExceptionInInitializerError, RemoteException).
     */
    fun isBinderAvailable(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Safely checks if Shizuku API permission has been granted to Smart Island.
     */
    fun hasPermission(): Boolean {
        if (!isBinderAvailable()) return false
        return try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Safely requests Shizuku permission. Does not crash if Shizuku service is dead.
     */
    fun requestPermission(requestCode: Int = 1001) {
        if (!isBinderAvailable()) return
        try {
            Shizuku.requestPermission(requestCode)
        } catch (t: Throwable) {
            android.util.Log.e("ShizukuManager", "Failed to request Shizuku permission", t)
        }
    }

    /**
     * Adds this app's component to a secure-settings list without disabling another enabled
     * accessibility service or notification listener. Values are validated before being passed
     * into Shizuku's shell command.
     */
    internal fun mergeColonSeparated(currentList: String, newEntry: String): String {
        require(componentNamePattern.matches(newEntry)) { "Invalid component name" }
        return (currentList.split(':') + newEntry)
            .filter(componentNamePattern::matches)
            .distinct()
            .joinToString(":")
    }

    internal fun getMergedAccessibilityServices(context: Context, serviceComponent: String): String {
        val current = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.getOrNull().orEmpty()
        return mergeColonSeparated(current, serviceComponent)
    }

    internal fun getMergedNotificationListeners(context: Context, listenerComponent: String): String {
        val current = runCatching {
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        }.getOrNull().orEmpty()
        return mergeColonSeparated(current, listenerComponent)
    }

    /**
     * Runs controlled shell commands one at a time.  A joined `sh -c "a; b; c"` reports only
     * the status of its last statement, which made the old permission screen claim success when
     * an earlier command had failed on a particular OEM.
     */
    private suspend fun runShizukuCommands(commands: List<String>): Result<String> = coroutineScope {
        if (!hasPermission()) {
            return@coroutineScope Result.failure(IllegalStateException("Shizuku permission not granted or service binder offline."))
        }
        val startedAt = android.os.SystemClock.elapsedRealtime()
        val result = runCatching {
            require(commands.isNotEmpty()) { "No Shizuku command requested" }
            buildString {
                commands.forEach { command ->
                    appendLine(runShizukuCommand(command).getOrElse { error -> throw error })
                }
            }.trim().ifBlank { "Shizuku command completed successfully." }
        }
        PerformanceDiagnostics.recordShizukuCommand(
            isResize = commands.any { it.startsWith("am task resize ") },
            elapsedMs = android.os.SystemClock.elapsedRealtime() - startedAt,
            succeeded = result.isSuccess
        )
        result
    }

    /** Executes one internal command while always draining both process pipes. */
    private suspend fun runShizukuCommand(command: String): Result<String> = coroutineScope {
        runCatching {
            val newProcessMethod = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply { isAccessible = true }
            val process = newProcessMethod.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            // stdout and stderr must be drained concurrently. Reading them serially can block a
            // Shizuku child process which writes enough diagnostics to fill the other pipe.
            val outputReader = async(Dispatchers.IO) {
                BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            }
            val errorReader = async(Dispatchers.IO) {
                BufferedReader(InputStreamReader(process.errorStream)).use { it.readText() }
            }
            val exitCode = withContext(Dispatchers.IO) { process.waitFor() }
            val output = outputReader.await()
            val error = errorReader.await()
            if (exitCode == 0) output.ifBlank { "Shizuku command completed successfully." }
            else throw RuntimeException("Shizuku command error (exit $exitCode): $error $output")
        }
    }

    /**
     * Some vendor app-ops do not exist on a stock Pixel.  Core settings must still succeed;
     * vendor-only tuning is deliberately best effort and reported rather than silently masking
     * a real failure in the core setup.
     */
    private suspend fun runShizukuSetup(
        required: List<String>,
        optional: List<String>
    ): Result<String> {
        if (required.isNotEmpty()) {
            val coreResult = runShizukuCommands(required)
            if (coreResult.isFailure) return coreResult
        } else if (!hasPermission()) {
            return Result.failure(IllegalStateException("Shizuku permission not granted or service binder offline."))
        }
        val skipped = optional.count { runShizukuCommands(listOf(it)).isFailure }
        return Result.success(
            buildString {
                append("Smart Island permissions configured.")
                if (skipped > 0) append(" $skipped vendor-specific adjustment(s) unavailable.")
            }
        )
    }

    suspend fun launchAppWindow(
        componentName: String,
        mode: AppLaunchMode,
        bounds: Rect? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!componentName.matches(Regex("[A-Za-z0-9._$]+/[A-Za-z0-9._$]+"))) {
            return@withContext Result.failure(IllegalArgumentException("Unsafe component name"))
        }
        val windowMode = when (mode) {
            AppLaunchMode.Fullscreen -> 1
            AppLaunchMode.SplitScreen -> 3
            AppLaunchMode.Freeform -> 5
        }
        runShizukuCommands(listOf(launchAppWindowCommand(componentName, windowMode, bounds)))
    }

    internal fun launchAppWindowCommand(componentName: String, windowMode: Int, bounds: Rect?): String {
        val boundsArg = bounds?.let { " --bounds ${it.left},${it.top},${it.right},${it.bottom}" }.orEmpty()
        // `am start` stops parsing ActivityManager options after the intent (`-n`). Android 17
        // therefore rejects a trailing --bounds as an Intent option. Keep every launch option
        // before the explicit component so freeform recalls and fullscreen restoration work.
        return "am start --user current --windowingMode $windowMode$boundsArg -n $componentName"
    }

    suspend fun findTaskInfo(packageName: String): Result<RunningTaskInfo> = withContext(Dispatchers.IO) {
        if (!packageName.matches(Regex("[A-Za-z0-9._]+"))) {
            return@withContext Result.failure(IllegalArgumentException("Unsafe package name"))
        }
        // Prefer ActivityTaskManager through Shizuku's shell Binder. `dumpsys` output is an
        // implementation detail that has already changed across Android releases. The legacy
        // parser remains a compatibility fallback when the hidden service is unavailable.
        val directTasks = ShizukuTaskBridge.listTasks()
        if (directTasks.isSuccess) {
            return@withContext directTasks.mapCatching { tasks ->
                tasks.asSequence()
                    .filter { it.packageName == packageName }
                    .sortedWith(
                        compareByDescending<ShizukuTaskBridge.Snapshot> { it.isFreeform }
                            .thenByDescending { it.isVisible }
                            .thenByDescending { it.taskId }
                    )
                    .firstOrNull()
                    ?.let { task -> RunningTaskInfo(task.taskId, task.bounds, task.isFreeform, task.isVisible, task.packageName) }
                    ?: throw IllegalStateException("No running task found for $packageName")
            }
        }
        runShizukuCommands(listOf("dumpsys activity activities $packageName")).mapCatching { output ->
            parseTaskInfo(output, packageName)
                ?: throw IllegalStateException("No running task found for $packageName")
        }
    }

    suspend fun findTaskId(packageName: String): Result<Int> =
        findTaskInfo(packageName).map { it.taskId }

    /**
     * Resolves a task by its stable WindowManager identity. Unlike a package lookup, this stays
     * unambiguous when the user has two windows from the same app. There is intentionally no
     * package/dumpsys fallback: that would be a different task, not a compatibility path.
     */
    suspend fun findTaskInfo(taskId: Int): Result<RunningTaskInfo> = withContext(Dispatchers.IO) {
        if (taskId < 0) return@withContext Result.failure(IllegalArgumentException("Invalid task id"))
        ShizukuTaskBridge.listTasks().mapCatching { tasks ->
            tasks.firstOrNull { it.taskId == taskId }
                ?.let { task -> RunningTaskInfo(task.taskId, task.bounds, task.isFreeform, task.isVisible, task.packageName) }
                ?: throw IllegalStateException("No running task found for id $taskId")
        }
    }

    /** Visible app tasks for an explicit user gesture such as bulk parking. */
    suspend fun listVisibleTasks(): Result<List<RunningTaskInfo>> = withContext(Dispatchers.IO) {
        ShizukuTaskBridge.listTasks().map { tasks ->
            tasks.asSequence()
                .filter { it.isVisible }
                .map { task ->
                    RunningTaskInfo(
                        taskId = task.taskId,
                        bounds = task.bounds,
                        isFreeform = task.isFreeform,
                        isVisible = task.isVisible,
                        packageName = task.packageName
                    )
                }
                .distinctBy { it.taskId }
                .toList()
        }
    }

    /**
     * Parses current and older `dumpsys activity activities` formats. Android 17 prefixes
     * the package stored in `A=` with its UID (for example `A=10493:com.example.app`).
     * Prefer a freeform task because the same package can simultaneously own fullscreen
     * and picture-in-picture tasks.
     */
    internal fun parseTaskId(output: String, packageName: String): Int? {
        return parseTaskInfo(output, packageName)?.taskId
    }

    internal fun parseTaskInfo(output: String, packageName: String): RunningTaskInfo? {
        if (!packageName.matches(Regex("[A-Za-z0-9._]+"))) return null
        val escapedPackage = Regex.escape(packageName)
        val packagePattern = Regex("(?:^|[=:I\\s])(?:\\d+:)?$escapedPackage(?:[\\s/}])")
        data class Candidate(val id: Int, val freeform: Boolean, val visible: Boolean, val lineIndex: Int)

        val lines = output.lines()
        val taskCandidates = lines.mapIndexedNotNull { lineIndex, line ->
            if ("Task{" !in line || !packagePattern.containsMatchIn(line)) return@mapIndexedNotNull null
            val id = Regex("#(\\d+)").find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: return@mapIndexedNotNull null
            Candidate(
                id = id,
                freeform = "mode=freeform" in line || "windowingMode=freeform" in line,
                visible = "visible=true" in line || "visibleRequested=true" in line,
                lineIndex = lineIndex
            )
        }

        taskCandidates
            .asSequence()
            .sortedWith(
                compareByDescending<Candidate> { it.freeform }
                    .thenByDescending { it.visible }
                    .thenByDescending { it.id }
            )
            .firstOrNull()
            ?.let { candidate ->
                val taskBlock = lines.drop(candidate.lineIndex).take(70).joinToString("\n")
                return RunningTaskInfo(
                    taskId = candidate.id,
                    bounds = parseTaskBounds(taskBlock),
                    isFreeform = candidate.freeform,
                    isVisible = candidate.visible
                )
            }

        val fallbackPatterns = listOf(
            Regex("mTaskId=(\\d+)[^\\n]*(?:\\d+:)?$escapedPackage(?:[\\s/}])"),
            Regex("taskId=(\\d+)[^\\n]*(?:\\d+:)?$escapedPackage(?:[\\s/}])")
        )
        val fallbackId = fallbackPatterns.firstNotNullOfOrNull { pattern ->
            pattern.find(output)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }
        return fallbackId?.let { RunningTaskInfo(it, null, isFreeform = false) }
    }

    private fun parseTaskBounds(block: String): Rect? {
        val rect = Regex(
            "(?:mBounds|bounds)=Rect\\((-?\\d+),\\s*(-?\\d+)\\s*-\\s*(-?\\d+),\\s*(-?\\d+)\\)"
        ).find(block)?.groupValues
        if (rect != null) {
            return Rect(rect[1].toInt(), rect[2].toInt(), rect[3].toInt(), rect[4].toInt())
                .takeIf { it.width() > 0 && it.height() > 0 }
        }
        val bracket = Regex("bounds=\\[(-?\\d+),(-?\\d+)]\\[(-?\\d+),(-?\\d+)]")
            .find(block)?.groupValues
        return bracket?.let {
            Rect(it[1].toInt(), it[2].toInt(), it[3].toInt(), it[4].toInt())
                .takeIf { bounds -> bounds.width() > 0 && bounds.height() > 0 }
        }
    }

    suspend fun resizeTask(taskId: Int, bounds: Rect): Result<String> = withContext(Dispatchers.IO) {
        if (taskId < 0 || bounds.width() <= 0 || bounds.height() <= 0) {
            return@withContext Result.failure(IllegalArgumentException("Invalid task or bounds"))
        }
        runShizukuCommands(
            listOf("am task resize $taskId ${bounds.left} ${bounds.top} ${bounds.right} ${bounds.bottom}")
        )
    }

    /**
     * Attempts Android's task-level minimize primitive through the ActivityTaskManager Binder.
     * No HOME fallback exists on purpose: a failed minimize must never hide unrelated windows.
     */
    suspend fun minimizeTask(taskId: Int): Result<String> = withContext(Dispatchers.IO) {
        val startedAt = android.os.SystemClock.elapsedRealtime()
        val result = ShizukuTaskBridge.minimizeAndVerify(taskId).map { "Task minimized." }
        PerformanceDiagnostics.recordShizukuCommand(
            isResize = false,
            elapsedMs = android.os.SystemClock.elapsedRealtime() - startedAt,
            succeeded = result.isSuccess
        )
        result
    }

    /** Brings an already-running task forward without recreating the app activity. */
    suspend fun bringTaskToFront(taskId: Int): Result<String> = withContext(Dispatchers.IO) {
        val startedAt = android.os.SystemClock.elapsedRealtime()
        val result = ShizukuTaskBridge.bringToFrontAndVerify(taskId).map { "Task foregrounded." }
        PerformanceDiagnostics.recordShizukuCommand(
            isResize = false,
            elapsedMs = android.os.SystemClock.elapsedRealtime() - startedAt,
            succeeded = result.isSuccess
        )
        result
    }

    /**
     * Executes ADB shell commands via Shizuku process on IO dispatcher to auto-grant:
     * - Allow restricted settings (Android 13+)
     * - Usage Access / Usage Stats (GET_USAGE_STATS)
     * - Accessibility Service & System Alert Window, preserving other enabled services
     * - Notification Listener Access, preserving other enabled listeners
     * - Battery Optimization whitelist
     */
    suspend fun autoGrantAllPermissions(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val pkg = context.packageName
        val accessibilityClass = "$pkg/${SmartIslandOverlayService::class.java.name}"
        val notificationClass = "$pkg/${SmartIslandNotificationListenerService::class.java.name}"
        val mergedAccessibilityServices = getMergedAccessibilityServices(context, accessibilityClass)
        val mergedNotificationListeners = getMergedNotificationListeners(context, notificationClass)

        val required = listOf(
            "appops set $pkg ACCESS_RESTRICTED_SETTINGS allow",
            "appops set $pkg GET_USAGE_STATS allow",
            "appops set $pkg SYSTEM_ALERT_WINDOW allow",
            "appops set $pkg POST_NOTIFICATION allow",
            "settings put secure enabled_accessibility_services $mergedAccessibilityServices",
            "settings put secure accessibility_enabled 1",
            "cmd notification allow_listener $notificationClass",
            "settings put secure enabled_notification_listeners $mergedNotificationListeners"
        )
        val optional = listOf(
            "appops set $pkg AUTO_START allow",
            "appops set $pkg RUN_IN_BACKGROUND allow",
            "appops set $pkg RUN_ANY_IN_BACKGROUND allow",
            "am set-standby-bucket $pkg active",
            "dumpsys deviceidle whitelist +$pkg"
        )
        runShizukuSetup(required, optional)
    }

    /**
     * Grants OEM Autostart and disables background kill / app standby restrictions via Shizuku.
     */
    suspend fun grantOemAutostartAndKillProtection(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val pkg = context.packageName
        val optional = listOf(
            "appops set $pkg AUTO_START allow",
            "appops set $pkg RUN_IN_BACKGROUND allow",
            "appops set $pkg RUN_ANY_IN_BACKGROUND allow",
            "am set-standby-bucket $pkg active",
            "dumpsys deviceidle whitelist +$pkg"
        )
        runShizukuSetup(required = emptyList(), optional = optional)
    }

    /**
     * Grants Notification Listener permission without overwriting another active listener.
     */
    suspend fun grantNotificationListener(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val pkg = context.packageName
        val notificationClass = "$pkg/${SmartIslandNotificationListenerService::class.java.name}"
        val mergedNotificationListeners = getMergedNotificationListeners(context, notificationClass)
        val commands = listOf(
            "appops set $pkg ACCESS_RESTRICTED_SETTINGS allow",
            "cmd notification allow_listener $notificationClass",
            "settings put secure enabled_notification_listeners $mergedNotificationListeners"
        )
        runShizukuCommands(commands)
    }

    /**
     * Grants Accessibility service permission without overwriting another active service.
     */
    suspend fun grantAccessibility(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val pkg = context.packageName
        val accessibilityClass = "$pkg/${SmartIslandOverlayService::class.java.name}"
        val mergedAccessibilityServices = getMergedAccessibilityServices(context, accessibilityClass)
        val commands = listOf(
            "appops set $pkg ACCESS_RESTRICTED_SETTINGS allow",
            "settings put secure enabled_accessibility_services $mergedAccessibilityServices",
            "settings put secure accessibility_enabled 1"
        )
        runShizukuCommands(commands)
    }
}
