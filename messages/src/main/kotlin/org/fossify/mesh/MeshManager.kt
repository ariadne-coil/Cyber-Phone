package org.fossify.mesh

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import org.fossify.mesh.rns.RnsNode

object MeshManager {
    private const val TAG = "MeshManager"

    fun sync(context: Context) {
        val appContext = context.applicationContext
        if (shouldRun(appContext)) {
            start(appContext)
        } else {
            stop(appContext)
        }
    }

    /**
     * Like [sync], but will never stop the service. This avoids start/stop churn when the app
     * simply resumes, which on some OEM builds can trigger disruptive system dialogs related to
     * Wi‑Fi Direct / sharing teardown.
     */
    fun ensureRunning(context: Context) {
        val appContext = context.applicationContext
        if (shouldRun(appContext) && !RnsNode.isRunning()) {
            start(appContext)
        }
    }

    fun ensureRunningForUserAction(context: Context) {
        val appContext = context.applicationContext
        if (isMeshModeEnabled(appContext) && !RnsNode.isRunning()) {
            start(appContext)
        }
    }

    fun restart(context: Context) {
        val appContext = context.applicationContext
        stop(appContext)
        if (shouldRun(appContext)) {
            start(appContext)
        }
    }

    fun shouldRun(context: Context): Boolean {
        val config = MeshConfig.newInstance(context)
        val meshEnabled = isMeshModeEnabled(context)
        if (!meshEnabled && config.meshRoutingEnabled) {
            config.meshRoutingEnabled = false
        }
        if (!meshEnabled && config.meshAlwaysOnEnabled) {
            config.meshAlwaysOnEnabled = false
        }
        return meshEnabled && config.meshAlwaysOnEnabled
    }

    private fun isMeshModeEnabled(context: Context): Boolean {
        return MeshConfig.newInstance(context).getMeshMode() != MeshMode.STANDARD_ONLY
    }

    private fun start(context: Context) {
        val intent = Intent(context, MeshService::class.java).setAction(MeshService.ACTION_START)
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {
            if (isForegroundStartNotAllowed(e)) {
                Log.w(TAG, "Foreground service start not allowed", e)
            } else {
                throw e
            }
        }
    }

    private fun isForegroundStartNotAllowed(e: Exception): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return e.javaClass.name == "android.app.ForegroundServiceStartNotAllowedException"
    }

    private fun stop(context: Context) {
        val intent = Intent(context, MeshService::class.java).setAction(MeshService.ACTION_STOP)
        context.stopService(intent)
    }
}
