package org.fossify.messages.helpers

import android.util.Base64
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Protects the backup file of the encryption keys with a passphrase. */
object E2eKeyBackup {
    const val MIN_PASSPHRASE_LENGTH = 8

    private const val HEADER = "cyber_phone_e2e_key_backup_v2"
    private const val KDF_NAME = "PBKDF2WithHmacSHA256"
    private const val CIPHER_TRANSFORM = "AES/GCM/NoPadding"
    private const val ITERATIONS = 600_000
    private const val MAX_ITERATIONS = 5_000_000
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12

    /** Files from versions up to 0.7.0 are not encrypted. */
    fun isEncrypted(data: String): Boolean = data.trimStart().startsWith(HEADER)

    fun encrypt(backupData: String, passphrase: CharArray): String {
        val salt = randomBytes(SALT_BYTES)
        val nonce = randomBytes(NONCE_BYTES)
        val cipher = cipher(Cipher.ENCRYPT_MODE, passphrase, salt, nonce, ITERATIONS)
        return buildString {
            appendLine(HEADER)
            appendLine("iterations=$ITERATIONS")
            appendLine("salt=${encode(salt)}")
            appendLine("nonce=${encode(nonce)}")
            appendLine("data=${encode(cipher.doFinal(backupData.toByteArray(Charsets.UTF_8)))}")
        }
    }

    /** @return null when the passphrase is wrong or the file is damaged */
    fun decrypt(data: String, passphrase: CharArray): String? {
        if (!isEncrypted(data)) return null
        val values = data.lineSequence().mapNotNull { line ->
            val parts = line.trim().split("=", limit = 2)
            if (parts.size == 2) parts[0] to parts[1] else null
        }.toMap()
        val iterations = values["iterations"]?.toIntOrNull()?.takeIf { it in 1..MAX_ITERATIONS } ?: return null
        return try {
            val salt = decode(values["salt"])
            val nonce = decode(values["nonce"])
            val cipher = cipher(Cipher.DECRYPT_MODE, passphrase, salt, nonce, iterations)
            String(cipher.doFinal(decode(values["data"])), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun cipher(mode: Int, passphrase: CharArray, salt: ByteArray, nonce: ByteArray, iterations: Int): Cipher {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
        val key = try {
            SecretKeyFactory.getInstance(KDF_NAME).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return Cipher.getInstance(CIPHER_TRANSFORM).apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        }
    }

    private fun randomBytes(size: Int) = ByteArray(size).also { SecureRandom().nextBytes(it) }

    private fun encode(data: ByteArray): String = Base64.encodeToString(data, Base64.NO_WRAP)

    private fun decode(data: String?): ByteArray = Base64.decode(data.orEmpty(), Base64.NO_WRAP)
}
