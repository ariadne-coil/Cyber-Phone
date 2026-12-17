package org.fossify.mesh

import android.content.Context
import org.fossify.commons.helpers.BaseConfig
import org.fossify.mesh.call.MeshCallQuality

class MeshConfig(context: Context) : BaseConfig(context) {
    companion object {
        fun newInstance(context: Context) = MeshConfig(context)
    }

    init {
        // Until v0.7.1 a second switch could keep the mesh off although a mesh mode was selected.
        if (prefs.contains(MESH_ALWAYS_ON_ENABLED)) {
            val wasOn = prefs.getBoolean(MESH_ALWAYS_ON_ENABLED, true)
            prefs.edit().apply {
                if (!wasOn) putInt(MESH_MODE, MeshMode.STANDARD_ONLY.id)
                remove(MESH_ALWAYS_ON_ENABLED)
            }.apply()
        }
    }

    var meshMode: Int
        get() = prefs.getInt(MESH_MODE, MeshMode.STANDARD_ONLY.id)
        set(value) = prefs.edit().putInt(MESH_MODE, value).apply()

    var meshRoutingEnabled: Boolean
        get() = prefs.getBoolean(MESH_ROUTING_ENABLED, getMeshMode() != MeshMode.STANDARD_ONLY)
        set(value) = prefs.edit().putBoolean(MESH_ROUTING_ENABLED, value).apply()

    fun getMeshMode(): MeshMode = MeshMode.fromId(meshMode)

    var meshIdentityPublic: String?
        get() = prefs.getString(MESH_IDENTITY_PUBLIC, null)
        set(value) = prefs.edit().putString(MESH_IDENTITY_PUBLIC, value).apply()

    var meshIdentityPrivate: String?
        get() = prefs.getString(MESH_IDENTITY_PRIVATE, null)
        set(value) = prefs.edit().putString(MESH_IDENTITY_PRIVATE, value).apply()

    var meshRatchets: String?
        get() = prefs.getString(MESH_RATCHETS, null)
        set(value) = prefs.edit().putString(MESH_RATCHETS, value).apply()

    var meshRatchetsUpdated: Long
        get() = prefs.getLong(MESH_RATCHETS_UPDATED, 0L)
        set(value) = prefs.edit().putLong(MESH_RATCHETS_UPDATED, value).apply()

    var meshCallQuality: Int
        get() = prefs.getInt(MESH_CALL_QUALITY, MeshCallQuality.HIGH.id)
        set(value) = prefs.edit().putInt(MESH_CALL_QUALITY, value).apply()

    var meshOutboundStampCosts: String?
        get() = prefs.getString(MESH_OUTBOUND_STAMP_COSTS, null)
        set(value) = prefs.edit().putString(MESH_OUTBOUND_STAMP_COSTS, value).apply()

    var meshWifiDirectEnabled: Boolean
        get() = prefs.getBoolean(MESH_WIFI_DIRECT_ENABLED, getMeshMode() != MeshMode.STANDARD_ONLY)
        set(value) = prefs.edit().putBoolean(MESH_WIFI_DIRECT_ENABLED, value).apply()

    var meshBleEnabled: Boolean
        get() = prefs.getBoolean(MESH_BLE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(MESH_BLE_ENABLED, value).apply()

    var meshWifiAwareEnabled: Boolean
        get() = prefs.getBoolean(MESH_WIFI_AWARE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(MESH_WIFI_AWARE_ENABLED, value).apply()
}
