package org.fossify.phone.wallet

import org.fossify.phone.wallet.OnchainTopupTracker.PendingTopup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class OnchainTopupTrackerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val topup = PendingTopup(txId = "tx1", operationId = "op1", startedAtMs = 1_000)

    @Test
    fun blocksASecondTopupUntilTheFirstOneIsCredited() {
        assertNull(pending(state = "WaitingForTransaction"))
        OnchainTopupTracker.save(context, "fed", topup)

        for (state in listOf("WaitingForTransaction", "WaitingForConfirmation", "Confirmed", null)) {
            assertEquals("$state", topup, pending(state))
        }
        assertNull("other federations are not affected", OnchainTopupTracker.getPending(context, "other", 2_000) { error("asked") })

        assertNull(pending(state = "Claimed"))
        assertNull("stays forgotten", pending(state = "WaitingForTransaction"))
    }

    @Test
    fun aFailedDepositDoesNotBlock() {
        OnchainTopupTracker.save(context, "fed", topup)
        assertNull(pending(state = "Failed"))
    }

    @Test
    fun aTopupThatWasBeingSentAlsoBlocks() {
        OnchainTopupTracker.save(context, "fed", topup.copy(txId = ""))
        assertEquals("", pending(state = null)!!.txId)
        OnchainTopupTracker.clear(context, "fed")
        assertNull(pending(state = null))
    }

    @Test
    fun givesUpAfterThreeDays() {
        OnchainTopupTracker.save(context, "fed", topup)
        val threeDays = 3 * 24 * 60 * 60 * 1_000L
        assertEquals(topup, pending(state = null, now = 1_000 + threeDays))
        assertNull(pending(state = null, now = 1_001 + threeDays))
    }

    @Test
    fun onlyRealBitcoinGoesToFederationsThatAcceptIt() {
        fun accepts(network: String?, disabled: Boolean?) = WalletFederationTopupManager.acceptsOnchainTopup(
            FederationEntry(id = "fed", name = "Fed", kind = "fedimint", network = network, onchainDepositsDisabled = disabled)
        )
        assertTrue(accepts("bitcoin", null))
        assertTrue(accepts("mainnet", false))
        assertFalse(accepts("bitcoin", true))
        assertFalse(accepts("testnet", false))
        assertFalse(accepts(null, false))
    }

    private fun pending(state: String?, now: Long = 2_000) = OnchainTopupTracker.getPending(context, "fed", now) { operationId ->
        assertEquals("op1", operationId)
        state
    }
}
