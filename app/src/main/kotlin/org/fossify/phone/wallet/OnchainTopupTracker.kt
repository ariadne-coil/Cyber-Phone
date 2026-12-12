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
    private val lock = Any()

    /** @param txId blank until the transaction has been sent */
    data class PendingTopup(val txId: String, val amountSats: Long, val balanceBeforeSats: Long, val startedAtMs: Long)

    fun save(context: Context, federationId: String, topup: PendingTopup) = update(context) { all ->
        all.put(
            federationId,
            JSONObject()
                .put("tx", topup.txId)
                .put("amount", topup.amountSats)
                .put("balance", topup.balanceBeforeSats)
                .put("started", topup.startedAtMs)
        )
    }

    fun clear(context: Context, federationId: String) = update(context) { it.remove(federationId) }

    /** Returns the top-up that is still on its way. Forgets it once [balanceSats] shows that it has arrived. */
    fun getPending(
        context: Context,
        federationId: String,
        balanceSats: Long?,
        nowMs: Long = System.currentTimeMillis(),
    ): PendingTopup? {
        val saved = synchronized(lock) { read(context).optJSONObject(federationId) } ?: return null
        val topup = PendingTopup(
            txId = saved.optString("tx"),
            amountSats = saved.optLong("amount"),
            balanceBeforeSats = saved.optLong("balance"),
            startedAtMs = saved.optLong("started"),
        )
        // The federation may keep a fee, so the full amount does not have to arrive.
        val hasArrived = balanceSats != null && balanceSats - topup.balanceBeforeSats >= (topup.amountSats + 1L) / 2L
        if (hasArrived || nowMs - topup.startedAtMs > EXPIRY_MS) {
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
