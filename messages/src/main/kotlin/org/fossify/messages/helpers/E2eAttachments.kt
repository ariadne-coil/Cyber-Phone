package org.fossify.messages.helpers

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import org.fossify.commons.extensions.getMyFileUri
import org.fossify.mesh.rns.RnsHkdf
import org.fossify.messages.R
import org.fossify.messages.models.Attachment
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts the MMS attachments of encrypted conversations, including their name and type.
 *
 * The phone stores MMS the way they were sent, so the readable version is kept in the private storage of the app. That
 * also keeps it readable after the key of the conversation has changed.
 */
object E2eAttachments {
    const val MIME_TYPE = "application/octet-stream"
    const val FILE_NAME = "encrypted.bin"

    private const val DIRECTORY = "e2e_attachments"
    private const val INFO_FILE = "info"
    private const val CONTENT_FILE = "attachment"
    private const val CIPHER_TRANSFORM = "AES/GCM/NoPadding"
    private const val KEY_BYTES = 32
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private const val MAX_NAME_LENGTH = 200
    private val MAGIC = "CPE2EA1:".toByteArray(Charsets.US_ASCII)
    private val KEY_CONTEXT = "cyberphone-e2e-attachment".toByteArray(Charsets.UTF_8)

    class Content(val name: String, val mimeType: String, val data: ByteArray)

    fun encrypt(secret: ByteArray, content: Content): ByteArray {
        val plain = ByteArrayOutputStream(content.data.size + 256)
        DataOutputStream(plain).use {
            it.writeUTF(content.name.take(MAX_NAME_LENGTH))
            it.writeUTF(content.mimeType.take(MAX_NAME_LENGTH))
            it.write(content.data)
        }
        val nonce = ByteArray(NONCE_BYTES).also { SecureRandom().nextBytes(it) }
        return MAGIC + nonce + cipher(Cipher.ENCRYPT_MODE, secret, nonce).doFinal(plain.toByteArray())
    }

    /** @return null when [payload] is not an encrypted attachment or was encrypted with another key */
    fun decrypt(secret: ByteArray, payload: ByteArray): Content? {
        if (!isEncrypted(payload)) return null
        return try {
            val nonce = payload.copyOfRange(MAGIC.size, MAGIC.size + NONCE_BYTES)
            val start = MAGIC.size + NONCE_BYTES
            val plain = cipher(Cipher.DECRYPT_MODE, secret, nonce).doFinal(payload, start, payload.size - start)
            DataInputStream(ByteArrayInputStream(plain)).use {
                Content(name = it.readUTF(), mimeType = it.readUTF(), data = it.readBytes())
            }
        } catch (_: Exception) {
            null
        }
    }

    fun isEncrypted(payload: ByteArray): Boolean {
        return payload.size > MAGIC.size + NONCE_BYTES && payload.copyOf(MAGIC.size).contentEquals(MAGIC)
    }

    /**
     * @param uri the MMS part, as stored by the phone
     * @return null when the part is an ordinary file
     */
    @Synchronized
    fun load(context: Context, threadId: Long, messageId: Long, partId: Long, uri: Uri): Attachment? {
        val start = readStart(context, uri)
        if (start == null || !isEncrypted(start)) return null

        // The nonce is part of the name, because the phone can give the id of a deleted message to a new one.
        val nonce = start.copyOfRange(MAGIC.size, MAGIC.size + NONCE_BYTES)
        val directory = File(
            File(context.filesDir, DIRECTORY),
            "${messageId}_${partId}_${nonce.joinToString("") { "%02x".format(it) }}"
        )
        if (!File(directory, INFO_FILE).exists()) {
            val content = try {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?.let { E2eManager.decryptAttachment(context, threadId, it) }
            } catch (_: IOException) {
                null
            }
            if (content == null || !store(directory, content)) {
                return Attachment(
                    id = partId,
                    messageId = messageId,
                    uriString = uri.toString(),
                    mimetype = MIME_TYPE,
                    width = 0,
                    height = 0,
                    filename = context.getString(R.string.e2e_attachment_decrypt_failed)
                )
            }
        }

        return try {
            DataInputStream(File(directory, INFO_FILE).inputStream()).use {
                val name = it.readUTF()
                val mimeType = it.readUTF()
                val file = File(directory, it.readUTF())
                Attachment(
                    id = partId,
                    messageId = messageId,
                    uriString = context.getMyFileUri(file).toString(),
                    mimetype = mimeType,
                    width = 0,
                    height = 0,
                    filename = name
                )
            }
        } catch (_: IOException) {
            directory.deleteRecursively()
            null
        }
    }

    /** Deletes the readable versions of the attachments of deleted messages. */
    @Synchronized
    fun delete(context: Context, messageIds: Collection<Long>) {
        val ids = messageIds.map { it.toString() }.toSet()
        File(context.filesDir, DIRECTORY).listFiles()
            ?.filter { it.name.substringBefore('_') in ids }
            ?.forEach { it.deleteRecursively() }
    }

    private fun store(directory: File, content: Content): Boolean {
        return try {
            directory.deleteRecursively()
            directory.mkdirs()
            // The name comes from the sender, so it does not become the name of a file here.
            val extension = content.name.substringAfterLast('.', "").lowercase()
                .takeIf { it.matches(Regex("[a-z0-9]{1,8}")) }
                ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(content.mimeType)
                ?: "bin"
            val fileName = "$CONTENT_FILE.$extension"
            File(directory, fileName).writeBytes(content.data)
            // Written last, so an interrupted attempt is repeated.
            val info = ByteArrayOutputStream()
            DataOutputStream(info).use {
                it.writeUTF(content.name.replace(Regex("[\\\\/\\p{Cntrl}]"), "_"))
                it.writeUTF(content.mimeType)
                it.writeUTF(fileName)
            }
            File(directory, INFO_FILE).writeBytes(info.toByteArray())
            true
        } catch (_: IOException) {
            directory.deleteRecursively()
            false
        }
    }

    private fun readStart(context: Context, uri: Uri): ByteArray? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val start = ByteArray(MAGIC.size + NONCE_BYTES + 1)
                DataInputStream(input).readFully(start)
                start
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun cipher(mode: Int, secret: ByteArray, nonce: ByteArray): Cipher {
        val key = RnsHkdf.derive(KEY_BYTES, secret, context = KEY_CONTEXT)
        return Cipher.getInstance(CIPHER_TRANSFORM).apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        }
    }
}
