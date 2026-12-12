package org.fossify.phone.wallet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class FederationDirectoryManagerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val manager = FederationDirectoryManager

    @Test
    fun readsFedisMetaFile() {
        val directory = manager.decodeDirectory(
            """{
                "aa": ${fedi("Open One", "fed1open", public = "true", extra = """, "onchain_deposits_disabled": "true"""")},
                "bb": ${fedi("Private One", "fed1private", public = "false")},
                "cc": ${fedi("Closed One", "fed1closed", public = "true", extra = """, "popup_end_timestamp": "1717675200"""")},
                "dd": {"federation_name": "No invite", "public": "true"},
                "ee": "not a federation",
                "ff": ${fedi("Still Open", "fed1still", public = "true", extra = """, "popup_end_timestamp": "", "vetted_gateways": {}""")}
            }"""
        )!!
        assertEquals(listOf("aa", "ff"), directory.federations.map { it.id })
        assertEquals(true, directory.federations.first().onchainDepositsDisabled)
        assertNull(manager.decodeDirectory("""{"unrelated": {"a": 1}}"""))
    }

    @Test
    fun updatesPrivateAndClosedFederationsTheUserAlreadyHas() {
        val file = """{"bb": ${fedi("Private One", "fed1new", public = "false", extra = """, "popup_end_timestamp": "1717675200"""")}}"""
        assertEquals("fed1new", manager.decodeDirectory(file, knownIds = setOf("bb"))!!.federations.single().invite)
    }

    @Test
    fun refreshNeverDropsOrRenumbersAFederation() {
        val known = FederationDirectory(
            federations = listOf(
                FederationEntry(id = "btc-mainnet", name = "Bitcoin Mainnet", network = "bitcoin", esploraUrl = "https://a.example"),
                entry("restored", "My Family", "fed1family"),
                entry("old-id", "E-Cash Club", "fed1CLUB"),
                entry("cafe", "Corner Cafe", "fed1cafe1"),
            )
        )
        val remote = FederationDirectory(
            updatedAt = "2026-12-12T00:00:00Z",
            federations = listOf(
                entry("new-id", "E-Cash Club", "fed1club").copy(onchainDepositsDisabled = true),
                entry("other-cafe", "Corner Cafe", "fed1cafe2"),
                entry("btc-mainnet", "Bitcoin Mainnet", "fed1evil"),
                entry("brand-new", "Brand New", "fed1brandnew"),
            )
        )

        val result = manager.applyRemoteDirectory(known, remote).federations.associateBy { it.id }

        assertEquals(setOf("btc-mainnet", "restored", "old-id", "cafe", "other-cafe", "brand-new"), result.keys)
        assertEquals("same federation under another id gets the update", true, result["old-id"]!!.onchainDepositsDisabled)
        assertEquals("fed1cafe1", result["cafe"]!!.invite)
        assertEquals("ldk", result["btc-mainnet"]!!.kind)
        assertEquals("", result["btc-mainnet"]!!.invite)
    }

    /** The list is merged with the built-in one again each time it is loaded. */
    @Test
    fun loadingKeepsEverySavedFederation() {
        val builtIn = manager.getFederations(context)
        assertEquals("no duplicates", builtIn.size, builtIn.map { it.name }.toSet().size)
        val club = builtIn.single { it.name == "E-Cash Club" }

        // The same federation restored from a backup made under another id, and one that only shares its name.
        assertTrue(manager.upsertFederation(context, club.copy(id = "id-from-backup")))
        assertTrue(manager.upsertFederation(context, entry("namesake", "E-Cash Club", "fed1other")))

        repeat(2) {
            val ids = manager.getFederations(context).map { it.id }
            assertTrue(ids.containsAll(builtIn.map { it.id } + "id-from-backup" + "namesake"))
            assertEquals(builtIn.size + 2, ids.size)
        }
    }

    @Test
    fun existingInstallsLearnWhichFederationsRefuseDeposits() {
        val shipped = manager.decodeDirectory(File("src/main/assets/wallet/federations.json").readText())!!
        val saved = shipped.copy(federations = shipped.federations.map { it.copy(onchainDepositsDisabled = null) })

        val loaded = manager.mergeDirectories(primary = saved, fallback = shipped)!!.federations
        assertEquals(shipped.federations.map { it.id }, loaded.map { it.id })
        assertEquals(true, loaded.single { it.name == "E-Cash Club" }.onchainDepositsDisabled)
        assertEquals(false, loaded.single { it.name == "Fedi Testnet" }.onchainDepositsDisabled)
    }

    private fun entry(id: String, name: String, invite: String) =
        FederationEntry(id = id, name = name, kind = "fedimint", invite = invite, network = "bitcoin")

    private fun fedi(name: String, invite: String, public: String, extra: String = "") =
        """{"federation_name": "$name", "invite_code": "$invite", "public": "$public", "preview_message": "Hi"$extra}"""
}
