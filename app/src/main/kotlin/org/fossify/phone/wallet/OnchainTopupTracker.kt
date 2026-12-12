package org.fossify.phone.wallet

import android.content.Context
import org.fossify.phone.extensions.config
import org.json.JSONObject

/**
 * Remembers on-chain top-ups that a federation has not credited yet. That takes it about two hours, and without this
 * record every retry in the meantime would send the bitcoin again.
 */
object OnchainTopupTracker {
    private const val EXPIRY_MS = 3L * 24L * 60L * 60L * 1000L
    private val ENDED_STATES = setOf("Claimed", "Failed")
    private val lock = Any()

    /** @param txId blank until the transaction has been sent */
    data class PendingTopup(val txId: String, val operationId: String, val startedAtMs: Long)

    fun save(context: Context, federationId: String, topup: PendingTopup) = update(context) { all ->
        all.put(
            federationId,
            JSONObject()
                .put("tx", topup.txId)
                .put("operation", topup.operationId)
                .put("started", topup.startedAtMs)
        )
    }

    fun clear(context: Context, federationId: String) = update(context) { it.remove(federationId) }

    /**
     * Returns the top-up that is still on its way, and forgets it once [getDepositState] says that it has ended.
     * An unknown state (null) counts as on its way, because sending twice is worse than waiting.
     */
    fun getPending(
        context: Context,
        federationId: String,
        nowMs: Long = System.currentTimeMillis(),
        getDepositState: (operationId: String) -> String?,
    ): PendingTopup? {
        val saved = synchronized(lock) { read(context).optJSONObject(federationId) } ?: return null
        val topup = PendingTopup(
            txId = saved.optString("tx"),
            operationId = saved.optString("operation"),
            startedAtMs = saved.optLong("started"),
        )
        if (nowMs - topup.startedAtMs > EXPIRY_MS || getDepositState(topup.operationId) in ENDED_STATES) {
            clear(context, federationId)
            return null
        }
        return topup
    }

    private fun read(context: Context): JSONObject {
        return runCatching { JSONObject(context.config.walletPendingOnchainTopups) }.getOrDefault(JSONObject())
    }

    private fun update(context: Context, change: (JSONObject) -> Unit) = synchronized(lock) {
        context.config.walletPendingOnchainTopups = read(context).also(change).toString()
    }
}
