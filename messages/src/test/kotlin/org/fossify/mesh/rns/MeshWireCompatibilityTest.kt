package org.fossify.mesh.rns

import org.fossify.mesh.lxmf.LxmfMessage
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Checks the mesh formats against fixed values made with other implementations (OpenSSL through
 * Python's cryptography, msgpack-python and bz2). Other phones and Reticulum nodes rely on these
 * exact bytes, so a library update must never change them.
 */
class MeshWireCompatibilityTest {
    private val alice = RnsIdentity.fromPrivate(ByteArray(64) { (it + 0x01).toByte() })
    private val bob = RnsIdentity.fromPrivate(ByteArray(64) { (it + 0x81).toByte() })

    @Test
    fun identitiesMatchOpenSsl() {
        assertHex("07a37cbc142093c8b755dc1b10e86cb426374ad16aa853ed0bdfc0b2b86d1c7ce7f162a10bec559afea195e4dce84b69568d" +
            "5d2cb0963eb446c0685e2b17f2f0", alice.publicKey)
        assertHex("883186b800b41d5cf0429695da9b3cc4f328ebcd184a6e482fa578c103f06c770b47823e71095dd59be78ac271c576ef389f" +
            "87b64561ab07cf9a4ebcd02d2041", bob.publicKey)
        assertHex("0a20f6120d3b7d2a66326f7528199599", alice.hash)
        assertHex("4ca1677223757e1036d8f87cf18d9ad9", delivery(alice).hash)
    }

    @Test
    fun signaturesMatchOpenSsl() {
        val data = "Cyber Phone mesh".toByteArray()
        val signature = RnsHex.decode(
            "44e526e1c2f83caa6daa47684e7e317b84113092b2537f45aa964d66db403da9f539dd2e169c097cc0fe9a958e4a3aefce9a" +
            "9ce15c187ac1440027fc7bb8fc0d"
        )
        assertArrayEquals(signature, alice.sign(data))
        assertTrue(RnsIdentity.fromPublic(alice.publicKey).verify(data, signature))

        assertFalse(bob.verify(data, signature))
        assertFalse(alice.verify(data + 0, signature))
        for (index in listOf(0, 31, 32, 63)) {
            val damaged = signature.copyOf().also { it[index] = (it[index].toInt() xor 1).toByte() }
            assertFalse("byte $index", alice.verify(data, damaged))
        }
    }

    @Test
    fun sharedSecretMatchesOpenSslInBothDirections() {
        val expected = "c639664aff13ee2696db677b30b74d56103f38953ef4b5c50b87e2ac31b37367"
        assertHex(expected, alice.deriveSharedSecret(bob.x25519Public))
        assertHex(expected, bob.deriveSharedSecret(alice.x25519Public))
    }

    @Test
    fun decryptsMessagesFromOtherImplementations() {
        val token = RnsHex.decode(
            "244fe3b963e899dd295baffce248d3530f3a9a7479ba063002680ebfe7adad49a0a1a2a3a4a5a6a7a8a9aaabacadaeafe3d2" +
            "937849ba902fe1dafe56a5a422a24ec2b4be62e5b5b7a3996816d3182ef0931f690ad2083a6672757f2f922cef25"
        )
        assertEquals("Grüße 📡", alice.decrypt(token)?.toString(Charsets.UTF_8))
        assertNull(bob.decrypt(token))
        for (index in listOf(0, 32, 48, token.size - 1)) {
            val damaged = token.copyOf().also { it[index] = (it[index].toInt() xor 1).toByte() }
            assertNull("byte $index", alice.decrypt(damaged))
        }
    }

    @Test
    fun decryptsWithRatchets() {
        val ratchet = ByteArray(32) { (it + 0x41).toByte() }
        val token = RnsHex.decode(
            "244fe3b963e899dd295baffce248d3530f3a9a7479ba063002680ebfe7adad49a0a1a2a3a4a5a6a7a8a9aaabacadaeafadeb" +
            "26504ad200175cbacb485e90ef7aa9e99c6a44fb5e7e9a978dc4bd33c7aa9936ed3038a9c1cac97a85456f9f2442"
        )
        assertEquals("ratchet", alice.decrypt(token, listOf(ratchet), enforceRatchets = true)?.toString(Charsets.UTF_8))
        assertNull(alice.decrypt(token))

        val ratchetPublic = RnsIdentity.ratchetPublicFromPrivate(ratchet)
        val own = alice.encrypt("own".toByteArray(), ratchetPublic)
        assertEquals("own", alice.decrypt(own, listOf(ratchet), enforceRatchets = true)?.toString(Charsets.UTF_8))
        assertNull(alice.decrypt(own))
    }

    @Test
    fun generatedIdentitiesEncryptForEachOther() {
        repeat(20) { round ->
            val identity = RnsIdentity.generate()
            val plain = ByteArray(round * 37) { it.toByte() }
            assertArrayEquals(plain, identity.decrypt(RnsIdentity.fromPublic(identity.publicKey).encrypt(plain)))
        }
    }

    @Test
    fun readsAndWritesTheSameMessageBytesAsMsgpackPython() {
        val expected = RnsHex.decode(LXMF)
        val received = LxmfMessage.unpackFromBytes(expected) { hash ->
            listOf(alice, bob).firstOrNull { delivery(it).hash.contentEquals(hash) }
        }
        assertTrue(received.signatureValidated)
        assertEquals("Title ü", received.title)
        assertEquals("Content 📡", received.content)
        assertEquals(1760000000.25, received.timestamp!!, 0.0)
        assertHex("7c8b12e32dd81196027e20da4f7cf9aa8ed04e8d8cee8495e732585d75ad356c", received.hash!!)
        assertEquals(describe(fields), describe(received.fields))

        val sent = LxmfMessage.createOutgoing(delivery(bob), delivery(alice), "Title ü", "Content 📡", fields)
        sent.timestamp = 1760000000.25
        assertArrayEquals(expected, sent.pack())
    }

    @Test
    fun rejectsTamperedMessages() {
        val damaged = RnsHex.decode(LXMF).also { it[it.size - 1] = 'y'.code.toByte() }
        val received = LxmfMessage.unpackFromBytes(damaged) { hash ->
            listOf(alice, bob).firstOrNull { delivery(it).hash.contentEquals(hash) }
        }
        assertFalse(received.signatureValidated)
    }

    @Test
    fun linkTimingPayloadMatchesMsgpackPython() {
        assertHex("cb3fc0000000000000", RnsLink.packRttPayload(0.125))
        assertEquals(0.125, RnsLink.unpackRttPayload(RnsHex.decode("cb3fc0000000000000"))!!, 0.0)
        assertNull(RnsLink.unpackRttPayload(byteArrayOf(0x01, 0x02)))
    }

    private val fields: Map<Int, Any?> = linkedMapOf(
        1 to null, 2 to true, 3 to 127, 4 to 128, 5 to -32, 6 to -33, 7 to 65536,
        8 to (1L shl 40), 9 to -(1L shl 40), 10 to 1.5, 11 to "text ü",
        12 to ByteArray(40) { it.toByte() },
        13 to listOf(1, "a", byteArrayOf(0, -1)), 14 to mapOf(1 to "x"), 200 to "z".repeat(300),
    )

    // Received integers are always Long, and arrays have no useful equals().
    private fun describe(value: Any?): String = when (value) {
        is ByteArray -> "bytes:" + RnsHex.encode(value)
        is Map<*, *> -> value.entries.joinToString(prefix = "{", postfix = "}") { describe(it.key) + "=" + describe(it.value) }
        is List<*> -> value.joinToString(prefix = "[", postfix = "]") { describe(it) }
        is String -> "text:$value"
        else -> value.toString()
    }

    private fun delivery(identity: RnsIdentity) =
        RnsDestination.create(identity, RnsDestination.OUT, RnsDestination.SINGLE, "lxmf", listOf("delivery"))

    private fun assertHex(expected: String, actual: ByteArray) = assertEquals(expected, RnsHex.encode(actual))

    private companion object {
        const val LXMF =
            "d7ee55bac4365c5b2033c4e2d65af7ac4ca1677223757e1036d8f87cf18d9ad98a5c8171a6619a8dd34b56ee146a06f0f5a6" +
            "acdec2914845a6e59aacceef649238b45c95c3198de37f3772b62179f174a489ba89de2e5e36b2631ffdb92cc40094cb41da" +
            "39de00100000c4085469746c6520c3bcc40c436f6e74656e7420f09f93a18f01c002c3037f04cc8005e006d0df07ce000100" +
            "0008cf000001000000000009d3ffffff00000000000acb3ff80000000000000ba77465787420c3bc0cc42800010203040506" +
            "0708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f20212223242526270d9301a161c40200ff0e8101a178ccc8da" +
            "012c7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a" +
            "7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a" +
            "7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a" +
            "7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a" +
            "7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a" +
            "7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a7a" +
            "7a7a"
    }
}
