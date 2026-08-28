/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.util

import android.content.Context
import android.content.pm.PackageManager
import com.agupta07505.smartisland.service.SmartIslandNotificationListenerService
import com.agupta07505.smartisland.service.SmartIslandOverlayService
import com.agupta07505.smartisland.data.AppLaunchMode
import android.graphics.Rect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

object ShizukuManager {

    data class RunningTaskInfo(val taskId: Int, val bounds: Rect?, val isFreeform: Boolean)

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

    private fun runShizukuCommands(commands: List<String>): Result<String> {
        if (!hasPermission()) {
            return Result.failure(IllegalStateException("Shizuku permission not granted or service binder offline."))
        }
        val startedAt = android.os.SystemClock.elapsedRealtime()
        val result = runCatching {
            val fullScript = commands.joinToString("; ")
            val newProcessMethod = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply { isAccessible = true }

            val process = newProcessMethod.invoke(null, arrayOf("sh", "-c", fullScript), null, null) as Process

            val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val error = BufferedReader(InputStreamReader(process.errorStream)).use { it.readText() }
            val exitCode = process.waitFor()

            if (exitCode == 0) {
                output.ifBlank { "Shizuku command completed successfully." }
            } else {
                throw RuntimeException("Shizuku command error (exit $exitCode): $error $output")
            }
        }
        PerformanceDiagnostics.recordShizukuCommand(
            isResize = commands.any { it.startsWith("am task resize ") },
            elapsedMs = android.os.SystemClock.elapsedRealtime() - startedAt,
            succeeded = result.isSuccess
        )
        return result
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
        val boundsArg = bounds?.let { " --bounds ${it.left},${it.top},${it.right},${it.bottom}" }.orEmpty()
        runShizukuCommands(listOf("am start --user current -n $componentName --windowingMode $windowMode$boundsArg"))
    }

    suspend fun findTaskInfo(packageName: String): Result<RunningTaskInfo> = withContext(Dispatchers.IO) {
        if (!packageName.matches(Regex("[A-Za-z0-9._]+"))) {
            return@withContext Result.failure(IllegalArgumentException("Unsafe package name"))
        }
        runShizukuCommands(listOf("dumpsys activity activities $packageName")).mapCatching { output ->
            parseTaskInfo(output, packageName)
                ?: throw IllegalStateException("No running task found for $packageName")
        }
    }

    suspend fun findTaskId(packageName: String): Result<Int> =
        findTaskInfo(packageName).map { it.taskId }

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
            .sortedWith(
                compareByDescending<Candidate> { it.freeform }
                    .thenByDescending { it.visible }
                    .thenByDescending { it.id }
            )
            .firstOrNull()
            ?.let { candidate ->
                val taskBlock = lines.drop(candidate.lineIndex).take(70).joinToString("\n")
                return RunningTaskInfo(candidate.id, parseTaskBounds(taskBlock), candidate.freeform)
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

    suspend fun focusTask(taskId: Int): Result<String> = withContext(Dispatchers.IO) {
        if (taskId < 0) return@withContext Result.failure(IllegalArgumentException("Invalid task"))
        runShizukuCommands(listOf("am task focus $taskId"))
    }

    /**
     * Leaves a freeform task without removing it. Focusing it first makes the Home event target
     * the intended activity; Android can then invoke auto-PiP for apps that support it.
     */
    suspend fun backgroundTask(taskId: Int, focusAfterTaskId: Int? = null): Result<String> = withContext(Dispatchers.IO) {
        if (taskId < 0) return@withContext Result.failure(IllegalArgumentException("Invalid task"))
        if (focusAfterTaskId != null && focusAfterTaskId < 0) {
            return@withContext Result.failure(IllegalArgumentException("Invalid follow-up task"))
        }
        runShizukuCommands(backgroundTaskCommands(taskId, focusAfterTaskId))
    }

    internal fun backgroundTaskCommands(taskId: Int, focusAfterTaskId: Int?): List<String> =
        buildList {
            add("am task focus $taskId")
            add("input keyevent KEYCODE_HOME")
            focusAfterTaskId?.let { add("am task focus $it") }
        }

    /**
     * Executes ADB shell commands via Shizuku process on IO dispatcher to auto-grant:
     * - Allow restricted settings (Android 13+)
     * - Usage Access / Usage Stats (GET_USAGE_STATS)
     * - Accessibility Service & System Alert Window
     * - Notification Listener Access
     * - Battery Optimization whitelist
     */
    suspend fun autoGrantAllPermissions(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val pkg = context.packageName
        val accessibilityClass = "$pkg/${SmartIslandOverlayService::class.java.name}"
        val notificationClass = "$pkg/${SmartIslandNotificationListenerService::class.java.name}"

        val commands = listOf(
            "appops set $pkg ACCESS_RESTRICTED_SETTINGS allow",
            "appops set $pkg GET_USAGE_STATS allow",
            "appops set $pkg SYSTEM_ALERT_WINDOW allow",
            "appops set $pkg BIND_ACCESSIBILITY_SERVICE allow",
            "appops set $pkg POST_NOTIFICATION allow",
            "appops set $pkg AUTO_START allow",
            "appops set $pkg RUN_IN_BACKGROUND allow",
            "appops set $pkg RUN_ANY_IN_BACKGROUND allow",
            "settings put secure enabled_accessibility_services $accessibilityClass",
            "settings put secure accessibility_enabled 1",
            "cmd notification allow_listener $notificationClass",
            "settings put secure enabled_notification_listeners $notificationClass",
            "am set-standby-bucket $pkg active",
            "dumpsys deviceidle whitelist +$pkg"
        )
        runShizukuCommands(commands)
    }

    /**
     * Grants OEM Autostart and disables background kill / app standby restrictions via Shizuku.
     */
    suspend fun grantOemAutostartAndKillProtection(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val pkg = context.packageName
        val commands = listOf(
            "appops set $pkg AUTO_START allow",
            "appops set $pkg RUN_IN_BACKGROUND allow",
            "appops set $pkg RUN_ANY_IN_BACKGROUND allow",
            "am set-standby-bucket $pkg active",
            "dumpsys deviceidle whitelist +$pkg"
        )
        runShizukuCommands(commands)
    }

    /**
     * Grants Notification Listener permission via Shizuku.
     */
    suspend fun grantNotificationListener(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val pkg = context.packageName
        val notificationClass = "$pkg/${SmartIslandNotificationListenerService::class.java.name}"
        val commands = listOf(
            "appops set $pkg ACCESS_RESTRICTED_SETTINGS allow",
            "cmd notification allow_listener $notificationClass",
            "settings put secure enabled_notification_listeners $notificationClass"
        )
        runShizukuCommands(commands)
    }

    /**
     * Grants Accessibility service permission via Shizuku.
     */
    suspend fun grantAccessibility(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val pkg = context.packageName
        val accessibilityClass = "$pkg/${SmartIslandOverlayService::class.java.name}"
        val commands = listOf(
            "appops set $pkg ACCESS_RESTRICTED_SETTINGS allow",
            "appops set $pkg BIND_ACCESSIBILITY_SERVICE allow",
            "settings put secure enabled_accessibility_services $accessibilityClass",
            "settings put secure accessibility_enabled 1"
        )
        runShizukuCommands(commands)
    }
}
