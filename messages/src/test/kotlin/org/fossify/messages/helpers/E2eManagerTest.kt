package org.fossify.messages.helpers

import android.content.Context
import android.util.Base64
import org.fossify.mesh.rns.RnsHkdf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
            E2eManager.importBackupData(context, backup)
            E2eManager.markKeySent(context, threadId)
            E2eManager.handleIncomingKeyExchange(
                context = context,
                threadId = threadId,
                address = "5551234",
                text = E2E_KEY_MESSAGE_PREFIX + peerKey,
                receivedAtMillis = 0,
                subscriptionId = -1,
            )
            return block()
        }
    }
}
