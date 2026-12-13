package org.fossify.messages.helpers

import android.content.Context
import android.content.res.Resources
import android.util.Base64
import org.fossify.mesh.rns.RnsHkdf
import org.fossify.messages.extensions.config
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
class E2eManagerTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun theOtherPhoneCanReadTheMessage() {
        // Each phone numbers its conversations itself.
        val anna = Phone(threadId = 5)
        val ben = Phone(threadId = 12)
        anna.receiveKey(ben.publicKey)
        ben.receiveKey(anna.publicKey)

        val sent = anna.use { E2eManager.encryptOutgoing(context, 5, "Hello Ben") }
        assertNotNull(sent)
        assertEquals("Hello Ben", ben.use { E2eManager.getDisplayResult(context, 12, sent!!, null).body })
    }

    @Test
    fun oldMessagesStayReadableOnThePhoneThatSentThem() {
        val anna = Phone(threadId = 5)
        val ben = Phone(threadId = 12)
        anna.receiveKey(ben.publicKey)
        val old = anna.use { encryptLikeVersion070(threadId = 5, text = "Old message") }
        assertEquals("Old message", anna.use { E2eManager.getDisplayResult(context, 5, old, null).body })
    }

    @Test
    fun aDifferentKeyIsOnlyUsedAfterTheUserHasConfirmedIt() {
        val ben = Phone(threadId = 12)
        val stranger = Phone(threadId = 1)
        val anna = Phone(threadId = 5)
        anna.receiveKey(ben.publicKey)
        ben.receiveKey(anna.publicKey)
        stranger.receiveKey(anna.publicKey)

        val fromBen = ben.use { E2eManager.encryptOutgoing(context, 12, "From Ben")!! }
        val fromStranger = stranger.use { E2eManager.encryptOutgoing(context, 1, "With the new key")!! }
        lateinit var beforeConfirmation: String
        lateinit var afterConfirmation: String
        anna.use {
            // Anyone can send a text that seems to come from Ben's number.
            assertEquals(E2eManager.KeyExchangeResult.NEEDS_CONFIRMATION, receive(5, stranger.publicKey))
            assertEquals(stranger.publicKey, E2eManager.getUnconfirmedKey(context, 5)?.publicKey)
            beforeConfirmation = E2eManager.encryptOutgoing(context, 5, "For Ben only")!!
            assertNull(read(5, fromStranger))

            assertTrue(E2eManager.useKey(context, 5, stranger.publicKey))
            assertNull(E2eManager.getUnconfirmedKey(context, 5))
            afterConfirmation = E2eManager.encryptOutgoing(context, 5, "For the new key")!!
            assertEquals("With the new key", E2eManager.getDisplayResult(context, 5, fromStranger, null).body)
            assertEquals("From Ben", E2eManager.getDisplayResult(context, 5, fromBen, 0).body)
        }

        assertEquals("For Ben only", ben.use { E2eManager.getDisplayResult(context, 12, beforeConfirmation, null).body })
        assertNull(stranger.use { read(1, beforeConfirmation) })
        assertEquals("For the new key", stranger.use { read(1, afterConfirmation) })
    }

    @Test
    fun theSameKeyNeedsNoConfirmationAndADeclinedKeyIsForgotten() {
        val ben = Phone(threadId = 12)
        val stranger = Phone(threadId = 1)
        val anna = Phone(threadId = 5)
        anna.receiveKey(ben.publicKey)
        anna.use {
            assertEquals(E2eManager.KeyExchangeResult.ACCEPTED, receive(5, ben.publicKey))
            assertNull(E2eManager.getUnconfirmedKey(context, 5))
            receive(5, stranger.publicKey)
            E2eManager.discardUnconfirmedKey(context, 5)
            assertNull(E2eManager.getUnconfirmedKey(context, 5))
            assertFalse(E2eManager.useKey(context, 5, "not a key"))
            assertTrue(E2eManager.hasSharedSecret(context, 5))
        }
    }

    @Test
    fun bothPhonesShowTheSameSecurityCode() {
        val ben = Phone(threadId = 12).publicKey
        val stranger = Phone(threadId = 1).publicKey
        val code = E2eManager.getSecurityCode(ben)!!
        assertTrue(code, code.matches(Regex("\\d{5}( \\d{5}){5}")))
        assertEquals(code, E2eManager.getSecurityCode(" $ben\n".trim()))
        assertNotEquals(code, E2eManager.getSecurityCode(stranger))
        assertNull(E2eManager.getSecurityCode("not a key"))
    }

    @Test
    fun attachmentsAreEncryptedWithTheKeyOfTheConversation() {
        val anna = Phone(threadId = 5)
        val ben = Phone(threadId = 12)
        val stranger = Phone(threadId = 1)
        anna.receiveKey(ben.publicKey)
        ben.receiveKey(anna.publicKey)
        stranger.receiveKey(anna.publicKey)
        val data = ByteArray(300_000) { (it % 251).toByte() }
        val content = E2eAttachments.Content("Holiday \uD83C\uDFD6.jpg", "image/jpeg", data)

        val sent = anna.use { E2eManager.encryptAttachment(context, 5, content) }
        val sentText = String(sent, Charsets.ISO_8859_1)
        assertFalse(sentText.contains("Holiday"))
        assertFalse(sentText.contains("image/jpeg"))
        assertFalse(sentText.contains(String(data, 0, 16, Charsets.ISO_8859_1)))
        assertTrue(E2eAttachments.isEncrypted(sent))
        assertFalse(E2eAttachments.isEncrypted(data))

        val received = ben.use { E2eManager.decryptAttachment(context, 12, sent) }!!
        assertEquals(content.name, received.name)
        assertEquals(content.mimeType, received.mimeType)
        assertArrayEquals(data, received.data)
        assertNull(stranger.use { E2eManager.decryptAttachment(context, 1, sent) })
        sent[sent.size - 1] = (sent.last() + 1).toByte()
        assertNull(ben.use { E2eManager.decryptAttachment(context, 12, sent) })
    }

    @Test
    fun attachmentsAreNotSentWithoutAKey() {
        val content = E2eAttachments.Content("a.jpg", "image/jpeg", ByteArray(3))
        assertThrows(Exception::class.java) { E2eManager.encryptAttachment(context, 987, content) }
    }

    @Test
    fun theKeyBackupNeedsThePassphrase() {
        val anna = Phone(threadId = 5)
        val backupData = anna.use { E2eManager.buildBackupData(context) }
        val privateKey = anna.use { E2eManager.getPrivateKeyBase64(context) }
        val file = E2eKeyBackup.encrypt(backupData, "correct horse \u00fc".toCharArray())
        assertTrue(E2eKeyBackup.isEncrypted(file))
        assertFalse(file.contains(privateKey))
        assertFalse(E2eManager.importBackupData(context, file))
        assertNull(E2eKeyBackup.decrypt(file, "wrong horse".toCharArray()))
        assertNull(E2eKeyBackup.decrypt(file.replace("data=", "data=AAAA"), "correct horse \u00fc".toCharArray()))

        Phone(threadId = 1) // another key is in use now
        val restored = E2eKeyBackup.decrypt(file.replace("\n", "\r\n"), "correct horse \u00fc".toCharArray())!!
        assertTrue(E2eManager.importBackupData(context, restored))
        assertEquals(anna.publicKey, E2eManager.getPublicKeyBase64(context))

        // Files from versions up to 0.7.0
        assertFalse(E2eKeyBackup.isEncrypted(backupData))
        assertTrue(E2eManager.importBackupData(context, backupData))
    }

    @Test
    fun importingAKeyBackupKeepsConversationsEncrypted() {
        val anna = Phone(threadId = 5)
        val ben = Phone(threadId = 12)
        val stranger = Phone(threadId = 1)
        anna.receiveKey(ben.publicKey)
        ben.receiveKey(anna.publicKey)
        val fromBen = ben.use { E2eManager.encryptOutgoing(context, 12, "From Ben")!! }
        val backupOfAnna = anna.use { E2eManager.buildBackupData(context) }
        val otherBackup = stranger.use { E2eManager.buildBackupData(context) }

        val sentAfterImport = anna.use {
            // The same key changes nothing.
            assertTrue(E2eManager.importBackupData(context, backupOfAnna))
            assertTrue(E2eManager.isThreadEncrypted(context, 5))
            assertTrue(E2eManager.isKeySent(context, 5))

            assertTrue(E2eManager.importBackupData(context, otherBackup))
            assertEquals(stranger.publicKey, E2eManager.getPublicKeyBase64(context))
            assertTrue(E2eManager.isThreadEncrypted(context, 5))
            assertFalse(E2eManager.isKeySent(context, 5))
            assertFalse(E2eManager.isMissingKeyFor(context, 5, "Hello"))
            assertEquals("From Ben", read(5, fromBen))
            E2eManager.encryptOutgoing(context, 5, "After the import")!!
        }
        // Ben only knows the key that Anna used before.
        assertEquals("After the import", ben.use { read(12, sentAfterImport) })
    }

    @Test
    fun afterAnImportTheKnownKeyOfTheOtherPersonNeedsNoConfirmation() {
        val anna = Phone(threadId = 5)
        val ben = Phone(threadId = 12)
        val stranger = Phone(threadId = 1)
        anna.receiveKey(ben.publicKey)
        val otherBackup = stranger.use { E2eManager.buildBackupData(context) }
        val sent = anna.use {
            E2eManager.importBackupData(context, otherBackup)
            E2eManager.markKeySent(context, 5)
            assertEquals(E2eManager.KeyExchangeResult.ACCEPTED, receive(5, ben.publicKey))
            assertEquals(E2eManager.KeyExchangeResult.NEEDS_CONFIRMATION, receive(5, anna.publicKey))
            E2eManager.encryptOutgoing(context, 5, "With the imported key")!!
        }
        ben.receiveKey(stranger.publicKey)
        assertEquals("With the imported key", ben.use { read(12, sent) })
    }

    @Test
    fun anImportedKeyReplacesASecretThatTheOtherPersonDoesNotKnow() {
        val anna = Phone(threadId = 5)
        val ben = Phone(threadId = 12)
        val stranger = Phone(threadId = 1)
        anna.receiveKey(ben.publicKey)
        val otherBackup = stranger.use { E2eManager.buildBackupData(context) }
        anna.use {
            val old = E2eManager.encryptOutgoing(context, 5, "Old message")!!
            E2eManager.setThreadEncrypted(context, 5, false)
            context.config.e2eKeySentThreads = emptySet()
            E2eManager.importBackupData(context, otherBackup)
            assertFalse(E2eManager.hasSharedSecret(context, 5))
            assertEquals("Old message", read(5, old))
        }
    }

    @Test
    fun theKeyInUseIsRecognizedInConversationsFromVersion070() {
        val anna = Phone(threadId = 5)
        val ben = Phone(threadId = 12)
        val stranger = Phone(threadId = 1)
        anna.receiveKey(ben.publicKey)
        anna.use {
            context.config.e2eKeysInUse = ""
            assertEquals(E2eManager.KeyExchangeResult.ACCEPTED, receive(5, ben.publicKey))
            context.config.e2eKeysInUse = ""
            assertEquals(E2eManager.KeyExchangeResult.NEEDS_CONFIRMATION, receive(5, stranger.publicKey))
        }
    }

    /** @return null when the message cannot be decrypted, the text for that is not available in unit tests */
    private fun read(threadId: Long, message: String): String? = try {
        E2eManager.getDisplayResult(context, threadId, message, null).body
    } catch (_: Resources.NotFoundException) {
        null
    }

    private fun receive(threadId: Long, publicKey: String) = E2eManager.handleIncomingKeyExchange(
        context = context,
        threadId = threadId,
        address = "5551234",
        text = E2E_KEY_MESSAGE_PREFIX + publicKey,
        receivedAtMillis = 0,
        subscriptionId = -1,
    )

    private fun encryptLikeVersion070(threadId: Long, text: String): String {
        fun call(name: String, vararg args: Any): Any {
            val types = args.map { if (it is Long) Long::class.javaPrimitiveType!! else if (it is Context) Context::class.java else it.javaClass }
            return E2eManager::class.java.getDeclaredMethod(name, *types.toTypedArray()).apply { isAccessible = true }.invoke(E2eManager, *args)!!
        }
        val secret = call("getSharedSecret", context, threadId) as ByteArray
        val key = RnsHkdf.derive(32, secret, context = threadId.toString().toByteArray())
        val nonce = ByteArray(12) { 7 }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        return E2E_ENCRYPTED_MESSAGE_PREFIX + Base64.encodeToString(nonce + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    /** Swaps the stored keys, because both phones share one app context here. */
    private inner class Phone(val threadId: Long) {
        private var backup = run {
            E2eManager.regenerateKeyPair(context)
            E2eManager.buildBackupData(context)
        }
        val publicKey = E2eManager.getPublicKeyBase64(context)
        private var peerKey = ""

        fun receiveKey(key: String) {
            peerKey = key
        }

        fun <T> use(block: () -> T): T {
            E2eManager.regenerateKeyPair(context) // forgets the conversations of the other phone
            E2eManager.importBackupData(context, backup)
            E2eManager.markKeySent(context, threadId)
            E2eManager.discardUnconfirmedKey(context, threadId)
            receive(threadId, peerKey)
            return block()
        }
    }
}
