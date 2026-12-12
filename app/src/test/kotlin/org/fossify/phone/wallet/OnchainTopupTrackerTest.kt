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
    private val topup = PendingTopup(txId = "tx1", amountSats = 10_000, balanceBeforeSats = 500, startedAtMs = 1_000)

    @Test
    fun blocksASecondTopupUntilTheFirstOneArrives() {
        assertNull(pending(balance = 500))
        OnchainTopupTracker.save(context, "fed", topup)

        assertEquals(topup, pending(balance = 500))
        assertEquals("unknown balance", topup, pending(balance = null))
        assertEquals("spent some of it", topup, pending(balance = 0))
        assertEquals("an unrelated small payment", topup, pending(balance = 1_500))
        assertNull("other federations are not affected", OnchainTopupTracker.getPending(context, "other", 500, 2_000))

        assertNull("arrived, less a fee", pending(balance = 10_400))
        assertNull("stays forgotten after spending it", pending(balance = 500))
    }

    @Test
    fun aTopupThatWasBeingSentAlsoBlocks() {
        OnchainTopupTracker.save(context, "fed", topup.copy(txId = ""))
        assertEquals("", pending(balance = 500)!!.txId)
        OnchainTopupTracker.clear(context, "fed")
        assertNull(pending(balance = 500))
    }

    @Test
    fun givesUpAfterThreeDays() {
        OnchainTopupTracker.save(context, "fed", topup)
        val threeDays = 3 * 24 * 60 * 60 * 1_000L
        assertEquals(topup, pending(balance = 500, now = 1_000 + threeDays))
        assertNull(pending(balance = 500, now = 1_001 + threeDays))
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

    private fun pending(balance: Long?, now: Long = 2_000) = OnchainTopupTracker.getPending(context, "fed", balance, now)
}
