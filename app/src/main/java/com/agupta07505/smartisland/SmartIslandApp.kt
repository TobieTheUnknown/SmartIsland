/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import org.lsposed.hiddenapibypass.HiddenApiBypass

@HiltAndroidApp
class SmartIslandApp : Application() {
    override fun onCreate() {
        super.onCreate()
        bypassHiddenApis()
    }

    private fun bypassHiddenApis() {
        runCatching { HiddenApiBypass.addHiddenApiExemptions("L") }
            .onSuccess {
                android.util.Log.d("SmartIslandApp", "Hidden API bridge initialized")
            }
            .onFailure { error ->
                // Shizuku shell commands and all public Android features stay available when
                // the optional bridge is blocked by a particular OS build.
                android.util.Log.w("SmartIslandApp", "Hidden API bridge unavailable", error)
            }
    }
}
