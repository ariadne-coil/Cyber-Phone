package org.fossify.mesh

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import org.fossify.mesh.rns.RnsNode
import org.fossify.messages.R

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

    /** Tells in plain words what the running mesh is doing, for the notification and the settings. */
    fun getStatusText(context: Context): String {
        val phones = RnsNode.getNearbyPhoneCount()
        val status = if (phones == 0) {
            context.getString(R.string.mesh_status_searching)
        } else {
            context.resources.getQuantityString(R.plurals.mesh_status_phones_nearby, phones, phones)
        }
        // Passing on takes two others. With one, only our own packets came back over a second connection.
        val passesOnMessages =
            phones > 1 && MeshConfig.newInstance(context).meshRoutingEnabled && RnsNode.hasRecentRoutingActivity()
        return if (passesOnMessages) "$status ${context.getString(R.string.mesh_status_routing)}" else status
    }

    fun restart(context: Context) {
        val appContext = context.applicationContext
        stop(appContext)
        if (shouldRun(appContext)) {
            start(appContext)
        }
    }

    /** The mesh is on as long as a mesh mode is selected. */
    fun shouldRun(context: Context): Boolean {
        val config = MeshConfig.newInstance(context)
        val meshEnabled = config.getMeshMode() != MeshMode.STANDARD_ONLY
        if (!meshEnabled && config.meshRoutingEnabled) {
            config.meshRoutingEnabled = false
        }
        return meshEnabled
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
