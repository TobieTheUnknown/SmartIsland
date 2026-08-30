/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.util

import android.content.Context
import android.content.pm.PackageManager
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Test

class ShizukuManagerTest {

    @Test
    fun testIsInstalledWhenNotPresent() {
        val context = mockk<Context>()
        val pm = mockk<PackageManager>()
        every { context.packageManager } returns pm
        every { pm.getPackageInfo("moe.shizuku.privileged.api", 0) } throws RuntimeException("Not installed")

        val installed = ShizukuManager.isInstalled(context)
        assertFalse(installed)
    }

    @Test
    fun testIsBinderAvailableWithoutCrash() {
        // Without Shizuku service running, isBinderAvailable should return false safely
        val available = ShizukuManager.isBinderAvailable()
        assertFalse(available)
    }

    @Test
    fun testHasPermissionWithoutCrash() {
        // Without Shizuku service running, hasPermission should return false safely
        val hasPerm = ShizukuManager.hasPermission()
        assertFalse(hasPerm)
    }

    @Test
    fun mergeColonSeparatedPreservesExistingServicesAndAvoidsDuplicates() {
        assertEquals(
            "com.example.reader/.ReaderService:com.example.island/.OverlayService",
            ShizukuManager.mergeColonSeparated(
                "com.example.reader/.ReaderService:com.example.island/.OverlayService",
                "com.example.island/.OverlayService"
            )
        )
    }

    @Test
    fun mergeColonSeparatedDropsUnsafeEntriesBeforeShellUse() {
        assertEquals(
            "com.example.reader/.ReaderService:com.example.island/.OverlayService",
            ShizukuManager.mergeColonSeparated(
                "com.example.reader/.ReaderService:unsafe;rm -rf /",
                "com.example.island/.OverlayService"
            )
        )
    }

    @Test
    fun parseTaskIdSupportsAndroid17UidPrefixAndPrefersFreeform() {
        val output = """
            * Task{177b98c #6684 type=standard A=10493:app.revanced.android.youtube U=0 visible=true mode=pinned}
            * Task{1053640 #6683 type=standard A=10493:app.revanced.android.youtube U=0 visible=false mode=freeform}
            * Task{464de09 #6682 type=standard A=10493:app.revanced.android.youtube U=0 visible=false mode=freeform}
        """.trimIndent()

        assertEquals(6683, ShizukuManager.parseTaskId(output, "app.revanced.android.youtube"))
    }

    @Test
    fun parseTaskIdSupportsLegacyPackageFormat() {
        val output = "* Task{abc #42 type=standard A=com.example.notes U=0 visible=true mode=freeform}"
        assertEquals(42, ShizukuManager.parseTaskId(output, "com.example.notes"))
    }

    @Test
    fun parseTaskInfoReportsWhetherSelectedTaskIsFreeform() {
        val output = "* Task{abc #42 type=standard A=com.example.notes U=0 visible=true mode=freeform}"
        assertEquals(true, ShizukuManager.parseTaskInfo(output, "com.example.notes")?.isFreeform)
    }

    @Test
    fun parseTaskInfoPrefersVisibleFreeformWhenSeveralTasksMatch() {
        val output = """
            * Task{old #42 type=standard A=com.example.notes U=0 visible=false mode=freeform}
            * Task{new #43 type=standard A=com.example.notes U=0 visible=true mode=freeform}
        """.trimIndent()

        assertEquals(
            43,
            ShizukuManager.parseTaskInfo(output, "com.example.notes")?.taskId
        )
    }

    @Test
    fun launchCommandPlacesAllActivityOptionsBeforeComponent() {
        assertEquals(
            "am start --user current --windowingMode 5 --bounds 0,0,0,0 -n com.example.notes/.MainActivity",
            ShizukuManager.launchAppWindowCommand(
                componentName = "com.example.notes/.MainActivity",
                windowMode = 5,
                bounds = android.graphics.Rect(10, 20, 300, 400)
            )
        )
    }
}
