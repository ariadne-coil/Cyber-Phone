package org.fossify.messages.helpers

import android.content.Context
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.util.Base64
import org.fossify.commons.extensions.hasPermission
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.helpers.PERMISSION_WRITE_CONTACTS
import org.fossify.messages.R
import org.fossify.messages.extensions.config
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.extensions.getContactFromAddress
import org.fossify.messages.extensions.getThreadParticipants
import org.fossify.mesh.lxmf.LxmfAddress
import org.fossify.mesh.rns.RnsHkdf
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object E2eManager {
    private const val KEY_ALGORITHM = "EC"
    private const val CURVE_NAME = "secp256r1"
    private const val AGREEMENT_ALGORITHM = "ECDH"
    private const val CIPHER_TRANSFORM = "AES/GCM/NoPadding"
    private const val AES_KEY_BYTES = 32
    private const val GCM_TAG_BITS = 128
    private const val NONCE_BYTES = 12
    private val AES_KEY_CONTEXT = "cyberphone-e2e-message".toByteArray(Charsets.UTF_8)
    private const val MAX_PREVIOUS_SECRETS = 5
    private const val SECURITY_CODE_GROUPS = 6
    private const val SECURITY_CODE_GROUP_BYTES = 5
    private const val CONTACT_KEY_MIME = "vnd.android.cursor.item/vnd.cyberphone.e2e_key"
    private const val UNCONFIRMED_KEY_SEPARATOR = ":"
    private const val SECRET_SEPARATOR = ","
    private const val CONTACT_KEY_LABEL = "Cyber Phone E2E Key"
    private const val CONTACT_KEY_SELECTION = "${ContactsContract.Data.MIMETYPE}=? AND ${ContactsContract.Data.CONTACT_ID}=?"

    fun ensureKeyPair(context: Context) {
        val cfg = context.config
        if (cfg.e2ePublicKey.isNotBlank() && cfg.e2ePrivateKey.isNotBlank()) {
            return
        }

        val keyPair = generateKeyPair()
        cfg.e2ePublicKey = encodeBase64(keyPair.public.encoded)
        cfg.e2ePrivateKey = encodeBase64(keyPair.private.encoded)
    }

    fun regenerateKeyPair(context: Context) {
        val cfg = context.config
        val keyPair = generateKeyPair()
        cfg.e2ePublicKey = encodeBase64(keyPair.public.encoded)
        cfg.e2ePrivateKey = encodeBase64(keyPair.private.encoded)
        forgetConversationKeys(cfg)
    }

    private fun forgetConversationKeys(cfg: Config) {
        cfg.e2eSharedSecrets = ""
        cfg.e2ePreviousSecrets = ""
        cfg.e2eEncryptedThreads = emptySet()
        cfg.e2eKeySentThreads = emptySet()
        cfg.e2eKeySetTimes = ""
        cfg.e2eKeysInUse = ""
        cfg.e2eRejectedContactKeys = ""
    }

    fun getPublicKeyBase64(context: Context): String {
        ensureKeyPair(context)
        return context.config.e2ePublicKey
    }

    fun getPrivateKeyBase64(context: Context): String {
        ensureKeyPair(context)
        return context.config.e2ePrivateKey
    }

    fun buildBackupData(context: Context): String {
        ensureKeyPair(context)
        return buildString {
            appendLine("cyber_phone_e2e_key_backup_v1")
            appendLine("public=${context.config.e2ePublicKey}")
            appendLine("private=${context.config.e2ePrivateKey}")
        }
    }

    /**
     * Encrypted conversations go on with the secret that both phones already share, because the other phone may only
     * know the key that was used so far. The imported key takes effect with the next key exchange.
     */
    fun importBackupData(context: Context, data: String): Boolean {
        val lines = data.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty() || lines.first() != "cyber_phone_e2e_key_backup_v1") {
            return false
        }
        val map = lines.drop(1).mapNotNull {
            val split = it.split("=", limit = 2)
            if (split.size != 2) null else split[0] to split[1]
        }.toMap()
        val publicKey = map["public"].orEmpty()
        val privateKey = map["private"].orEmpty()
        if (publicKey.isBlank() || privateKey.isBlank()) {
            return false
        }
        if (!isValidKeyPair(publicKey, privateKey)) {
            return false
        }

        val cfg = context.config
        if (isSameKey(publicKey, cfg.e2ePublicKey)) {
            return true
        }
        cfg.e2ePublicKey = publicKey
        cfg.e2ePrivateKey = privateKey

        val (shared, unused) = decodeMap(cfg.e2eSharedSecrets).entries.partition { (threadId, _) ->
            threadId in cfg.e2eEncryptedThreads || threadId in cfg.e2eKeySentThreads
        }
        // These only came from the key in the contact. Opening the conversation derives them again with the new key.
        unused.forEach { (threadId, secret) -> keepForOldMessages(cfg, threadId, secret) }
        cfg.e2eSharedSecrets = encodeMap(shared.associate { it.toPair() })
        val keysInUse = decodeMap(cfg.e2eKeysInUse)
        cfg.e2eKeysInUse = encodeMap(shared.associate { it.key to keysInUse[it.key].orEmpty() })
        cfg.e2eKeySentThreads = emptySet()
        return true
    }

    fun isKeyExchangeMessage(text: String): Boolean {
        return text.startsWith(E2E_KEY_MESSAGE_PREFIX)
    }

    fun buildKeyExchangeMessage(context: Context): String {
        return E2E_KEY_MESSAGE_PREFIX + getPublicKeyBase64(context)
    }

    fun isEncryptedMessage(text: String): Boolean {
        return text.startsWith(E2E_ENCRYPTED_MESSAGE_PREFIX)
    }

    enum class KeyExchangeResult { NONE, ACCEPTED, NEEDS_CONFIRMATION }

    /**
     * The first key of a contact is used right away. The sender of a text can be faked, so a different key is only kept
     * until the user confirms it, see [getUnconfirmedKey]. Until then the conversation keeps using the old key.
     */
    fun handleIncomingKeyExchange(
        context: Context,
        threadId: Long,
        address: String,
        text: String,
        receivedAtMillis: Long,
        subscriptionId: Int,
    ): KeyExchangeResult {
        val publicKeyBase64 = extractKeyFromMessage(text) ?: return KeyExchangeResult.NONE
        val secret = deriveSharedSecret(context, publicKeyBase64) ?: return KeyExchangeResult.NONE
        val contactKey = getContactPublicKeyForAddress(context, address)?.takeIf { decodePublicKey(it) != null }
        val differsFromContact = contactKey != null && !isSameKey(contactKey, publicKeyBase64)
        if (!isKeyInUse(context, threadId, publicKeyBase64) && (differsFromContact || hasSharedSecret(context, threadId))) {
            setUnconfirmedKey(context, threadId, UnconfirmedKey(publicKeyBase64, receivedAtMillis / 1000L))
            return KeyExchangeResult.NEEDS_CONFIRMATION
        }

        storeSharedSecret(context, threadId, publicKeyBase64, secret, receivedAtMillis / 1000L)
        setThreadEncrypted(context, threadId, true)
        if (!differsFromContact) {
            storeContactPublicKeyForAddress(context, address, publicKeyBase64)
        }

        if (!isKeySent(context, threadId)) {
            markKeySent(context, threadId)
            val message = buildKeyExchangeMessage(context)
            context.sendMessageCompat(message, listOf(address), subscriptionId, emptyList())
        }
        return KeyExchangeResult.ACCEPTED
    }

    data class UnconfirmedKey(val publicKey: String, val receivedAtSeconds: Long)

    /** A key that differs from the known one. The user has to decide between [useKey] and [discardUnconfirmedKey]. */
    fun getUnconfirmedKey(context: Context, threadId: Long): UnconfirmedKey? {
        val stored = decodeMap(context.config.e2eUnconfirmedKeys)[threadId.toString()] ?: return null
        val receivedAt = stored.substringBefore(UNCONFIRMED_KEY_SEPARATOR).toLongOrNull() ?: return null
        return UnconfirmedKey(stored.substringAfter(UNCONFIRMED_KEY_SEPARATOR), receivedAt)
    }

    fun discardUnconfirmedKey(context: Context, threadId: Long) {
        setUnconfirmedKey(context, threadId, null)
    }

    private fun setUnconfirmedKey(context: Context, threadId: Long, key: UnconfirmedKey?) {
        val keys = decodeMap(context.config.e2eUnconfirmedKeys).toMutableMap()
        if (key == null) {
            keys.remove(threadId.toString())
        } else {
            keys[threadId.toString()] = "${key.receivedAtSeconds}$UNCONFIRMED_KEY_SEPARATOR${key.publicKey}"
        }
        context.config.e2eUnconfirmedKeys = encodeMap(keys)
    }

    /**
     * Encrypts the conversation with a key that the user has chosen or confirmed. Replaces any other key.
     *
     * @return false when the key is not valid, then nothing changes
     */
    fun useKey(
        context: Context,
        threadId: Long,
        publicKey: String,
        validFromSeconds: Long = System.currentTimeMillis() / 1000L,
    ): Boolean {
        val secret = deriveSharedSecret(context, publicKey) ?: return false
        storeSharedSecret(context, threadId, publicKey, secret, validFromSeconds)
        setThreadEncrypted(context, threadId, true)
        discardUnconfirmedKey(context, threadId)
        return true
    }

    /** The user has scanned this key, so conversations with the contact must not keep using an older one. */
    fun useKeyInConversationsWith(context: Context, contactId: Long, publicKey: String) {
        val cfg = context.config
        val threadIds = decodeMap(cfg.e2eSharedSecrets).keys + decodeMap(cfg.e2eUnconfirmedKeys).keys
        threadIds.mapNotNull { it.toLongOrNull() }.forEach { threadId ->
            val number = context.getThreadParticipants(threadId, null).singleOrNull()
                ?.phoneNumbers?.firstOrNull()?.value ?: return@forEach
            if (getContactIdForNumber(context, number) == contactId) {
                useKey(context, threadId, publicKey)
            }
        }
    }

    /**
     * The key in the contact when the conversation uses another one. That happens when a key has been scanned into a
     * contact without a phone number, and another key came by text before the number was added.
     *
     * @return null when there is nothing to decide
     */
    fun getDifferentContactKey(
        context: Context,
        threadId: Long,
        contact: org.fossify.commons.models.SimpleContact,
    ): String? {
        val keyInUse = getKeyInUse(context, threadId)
        if (!hasSharedSecret(context, threadId) || keyInUse?.isEmpty() == true) {
            return null
        }
        val contactKey = getContactPublicKey(context, contact)?.takeIf { decodePublicKey(it) != null } ?: return null
        if (isKeyInUse(context, threadId, contactKey)) {
            if (keyInUse == null) {
                setKeyInUse(context.config, threadId, contactKey)
            }
            return null
        }
        val rejected = decodeMap(context.config.e2eRejectedContactKeys)[threadId.toString()]
        return contactKey.takeUnless { rejected != null && isSameKey(rejected, it) }
    }

    fun rejectContactKey(context: Context, threadId: Long, publicKey: String) {
        val cfg = context.config
        cfg.e2eRejectedContactKeys = encodeMap(decodeMap(cfg.e2eRejectedContactKeys) + (threadId.toString() to publicKey))
    }

    /** @return null for conversations from versions up to 0.7.0, which did not store the key, and empty when it is unknown */
    fun getKeyInUse(context: Context, threadId: Long): String? {
        return decodeMap(context.config.e2eKeysInUse)[threadId.toString()]
    }

    private fun setKeyInUse(cfg: Config, threadId: Long, publicKey: String) {
        cfg.e2eKeysInUse = encodeMap(decodeMap(cfg.e2eKeysInUse) + (threadId.toString() to publicKey.trim()))
    }

    fun isKeyInUse(context: Context, threadId: Long, publicKey: String): Boolean {
        val secret = getSharedSecret(context, threadId) ?: return false
        val keyInUse = getKeyInUse(context, threadId)
        return if (keyInUse != null) {
            isSameKey(keyInUse, publicKey)
        } else {
            // Versions up to 0.7.0 did not store the key.
            deriveSharedSecret(context, publicKey)?.contentEquals(secret) == true
        }
    }

    private fun isSameKey(first: String, second: String): Boolean {
        val key = decodePublicKey(first)?.encoded ?: return false
        return decodePublicKey(second)?.encoded?.contentEquals(key) == true
    }

    /** A short form of a key that two people can compare, for example on the phone. */
    fun getSecurityCode(publicKey: String): String? {
        val key = decodePublicKey(publicKey) ?: return null
        val hash = MessageDigest.getInstance("SHA-256").digest(key.encoded)
        return (0 until SECURITY_CODE_GROUPS).joinToString(" ") { group ->
            val start = group * SECURITY_CODE_GROUP_BYTES
            val number = hash.copyOfRange(start, start + SECURITY_CODE_GROUP_BYTES)
                .fold(0L) { acc, byte -> (acc shl 8) or (byte.toLong() and 0xFF) }
            (number % 100_000).toString().padStart(5, '0')
        }
    }

    fun encryptOutgoing(context: Context, threadId: Long, text: String): String? {
        if (!isThreadEncrypted(context, threadId)) {
            return null
        }
        if (isKeyExchangeMessage(text) || isEncryptedMessage(text) || MeshDiscoveryManager.isMeshAddressMessage(text)) {
            return null
        }

        val secret = getSharedSecret(context, threadId) ?: return null
        val key = deriveAesKey(secret)
        val nonce = ByteArray(NONCE_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(CIPHER_TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
        val ciphertext = cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(nonce.size + ciphertext.size)
        nonce.copyInto(combined, 0, 0, nonce.size)
        ciphertext.copyInto(combined, nonce.size, 0, ciphertext.size)
        return E2E_ENCRYPTED_MESSAGE_PREFIX + encodeBase64(combined)
    }

    /** True when the user expects encryption, but there is no key. Sending the plain text would be a silent leak. */
    fun isMissingKeyFor(context: Context, threadId: Long, text: String): Boolean {
        return isThreadEncrypted(context, threadId) &&
            !hasSharedSecret(context, threadId) &&
            !isKeyExchangeMessage(text) &&
            !MeshDiscoveryManager.isMeshAddressMessage(text)
    }

    data class DisplayResult(
        val body: String,
        val shouldPersist: Boolean
    )

    fun getDisplayBody(context: Context, threadId: Long, text: String): String {
        return getDisplayResult(context, threadId, text, null).body
    }

    fun getDisplayBody(
        context: Context,
        threadId: Long,
        text: String,
        messageDateSeconds: Long?
    ): String {
        return getDisplayResult(context, threadId, text, messageDateSeconds).body
    }

    fun getDisplayResult(
        context: Context,
        threadId: Long,
        text: String,
        messageDateSeconds: Long?
    ): DisplayResult {
        if (MeshDiscoveryManager.isMeshAddressMessage(text)) {
            return DisplayResult(context.getString(R.string.mesh_address_exchange_message), false)
        }
        if (isKeyExchangeMessage(text)) {
            return DisplayResult(context.getString(R.string.e2e_key_exchange_message), false)
        }
        if (!isEncryptedMessage(text)) {
            return DisplayResult(text, false)
        }

        val secrets = getAllSecrets(context, threadId)
        if (secrets.isEmpty()) {
            return DisplayResult(text, false)
        }
        val payload = decodeBase64(text.removePrefix(E2E_ENCRYPTED_MESSAGE_PREFIX)) ?: return context.getString(
            R.string.e2e_decrypt_failed
        ).let { DisplayResult(it, false) }
        if (payload.size <= NONCE_BYTES) {
            return DisplayResult(context.getString(R.string.e2e_decrypt_failed), false)
        }

        val nonce = payload.copyOfRange(0, NONCE_BYTES)
        val ciphertext = payload.copyOfRange(NONCE_BYTES, payload.size)
        val plain = secrets.firstNotNullOfOrNull { secret ->
            decrypt(deriveAesKey(secret), nonce, ciphertext)
                ?: decrypt(deriveLegacyAesKey(secret, threadId), nonce, ciphertext)
        }
        if (plain != null) {
            return DisplayResult(String(plain, Charsets.UTF_8), true)
        }

        val keySetTime = getKeySetTimeSeconds(context, threadId)
        if (keySetTime != null && messageDateSeconds != null && messageDateSeconds < keySetTime) {
            return DisplayResult(text, false)
        }
        return DisplayResult(context.getString(R.string.e2e_decrypt_failed), false)
    }

    /** @throws IllegalStateException when there is no key */
    fun encryptAttachment(context: Context, threadId: Long, content: E2eAttachments.Content): ByteArray {
        val secret = getSharedSecret(context, threadId)
            ?: throw IllegalStateException(context.getString(R.string.e2e_not_sent_unencrypted))
        return E2eAttachments.encrypt(secret, content)
    }

    fun decryptAttachment(context: Context, threadId: Long, payload: ByteArray): E2eAttachments.Content? {
        return getAllSecrets(context, threadId).firstNotNullOfOrNull { E2eAttachments.decrypt(it, payload) }
    }

    private fun decrypt(key: ByteArray, nonce: ByteArray, ciphertext: ByteArray): ByteArray? {
        return try {
            val cipher = Cipher.getInstance(CIPHER_TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
            cipher.doFinal(ciphertext)
        } catch (_: Exception) {
            null
        }
    }

    fun isThreadEncrypted(context: Context, threadId: Long): Boolean {
        return context.config.e2eEncryptedThreads.contains(threadId.toString())
    }

    fun setThreadEncrypted(context: Context, threadId: Long, enabled: Boolean) {
        val cfg = context.config
        cfg.e2eEncryptedThreads = if (enabled) {
            cfg.e2eEncryptedThreads.plus(threadId.toString())
        } else {
            cfg.e2eEncryptedThreads.minus(threadId.toString())
        }
    }

    fun markKeySent(context: Context, threadId: Long) {
        val cfg = context.config
        cfg.e2eKeySentThreads = cfg.e2eKeySentThreads.plus(threadId.toString())
    }

    fun isKeySent(context: Context, threadId: Long): Boolean {
        return context.config.e2eKeySentThreads.contains(threadId.toString())
    }

    fun hasSharedSecret(context: Context, threadId: Long): Boolean {
        return getSharedSecret(context, threadId) != null
    }

    fun ensureSharedSecretFromContact(
        context: Context,
        threadId: Long,
        contact: org.fossify.commons.models.SimpleContact,
    ): Boolean {
        if (hasSharedSecret(context, threadId)) {
            return true
        }
        val publicKey = getContactPublicKey(context, contact) ?: return false
        val secret = deriveSharedSecret(context, publicKey) ?: return false
        storeSharedSecret(context, threadId, publicKey, secret, System.currentTimeMillis() / 1000L)
        return true
    }

    fun clearSharedSecret(context: Context, threadId: Long) {
        val cfg = context.config
        val key = threadId.toString()
        cfg.e2eSharedSecrets = encodeMap(decodeMap(cfg.e2eSharedSecrets) - key)
        cfg.e2ePreviousSecrets = encodeMap(decodeMap(cfg.e2ePreviousSecrets) - key)
        cfg.e2eKeySetTimes = encodeMap(decodeMap(cfg.e2eKeySetTimes) - key)
        cfg.e2eKeysInUse = encodeMap(decodeMap(cfg.e2eKeysInUse) - key)
        discardUnconfirmedKey(context, threadId)
    }

    fun storeContactPublicKey(
        context: Context,
        contact: org.fossify.commons.models.SimpleContact,
        publicKey: String,
    ): Boolean {
        if (!context.hasPermission(PERMISSION_WRITE_CONTACTS)) {
            return false
        }
        val rawId = resolveRawContactId(context, contact) ?: return false
        val resolver = context.contentResolver
        val storedCustom = upsertContactKeyCustomData(resolver, rawId, publicKey)
        val storedIm = upsertContactKeyImData(resolver, rawId, publicKey)
        return storedCustom || storedIm
    }

    fun storeContactPublicKeyForRawContact(
        context: Context,
        rawContactId: Long,
        publicKey: String,
    ): Boolean {
        if (!context.hasPermission(PERMISSION_WRITE_CONTACTS)) {
            return false
        }
        val resolver = context.contentResolver
        val storedCustom = upsertContactKeyCustomData(resolver, rawContactId, publicKey)
        val storedIm = upsertContactKeyImData(resolver, rawContactId, publicKey)
        return storedCustom || storedIm
    }

    fun addE2ePublicKeyInsertExtras(intent: Intent, publicKey: String) {
        val data = intent.getParcelableArrayListExtra<ContentValues>(ContactsContract.Intents.Insert.DATA)
            ?: arrayListOf()

        // Store both a custom MIME row (for reliability) and an IM row (for editability/visibility).
        data.add(
            ContentValues().apply {
                put(ContactsContract.Data.MIMETYPE, CONTACT_KEY_MIME)
                put(ContactsContract.Data.DATA1, publicKey.trim())
            }
        )
        data.add(
            ContentValues().apply {
                put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Im.CONTENT_ITEM_TYPE)
                put(ContactsContract.CommonDataKinds.Im.DATA, publicKey.trim())
                put(ContactsContract.CommonDataKinds.Im.TYPE, ContactsContract.CommonDataKinds.Im.TYPE_CUSTOM)
                put(ContactsContract.CommonDataKinds.Im.LABEL, CONTACT_KEY_LABEL)
                put(ContactsContract.CommonDataKinds.Im.PROTOCOL, ContactsContract.CommonDataKinds.Im.PROTOCOL_CUSTOM)
                // We use the label as protocol to keep matching logic consistent across editors.
                put(ContactsContract.CommonDataKinds.Im.CUSTOM_PROTOCOL, CONTACT_KEY_LABEL)
            }
        )

        intent.putParcelableArrayListExtra(ContactsContract.Intents.Insert.DATA, data)
    }

    fun removeContactPublicKey(
        context: Context,
        contact: org.fossify.commons.models.SimpleContact,
    ): Boolean {
        if (!context.hasPermission(PERMISSION_WRITE_CONTACTS)) {
            return false
        }
        val rawId = resolveRawContactId(context, contact) ?: return false
        val resolver = context.contentResolver
        val customSelection = "${ContactsContract.Data.MIMETYPE}=? AND ${ContactsContract.Data.RAW_CONTACT_ID}=?"
        val customArgs = arrayOf(CONTACT_KEY_MIME, rawId.toString())
        val removedCustom = resolver.delete(ContactsContract.Data.CONTENT_URI, customSelection, customArgs) > 0
        val removedIm = deleteContactKeyImData(resolver, rawId)
        return removedCustom || removedIm
    }

    fun getContactPublicKey(
        context: Context,
        contact: org.fossify.commons.models.SimpleContact,
    ): String? {
        return getContactId(context, contact)?.let { getContactPublicKey(context, it) }
    }

    private fun getContactPublicKeyForAddress(context: Context, address: String): String? {
        return getContactIdForNumber(context, address)?.let { getContactPublicKey(context, it) }
    }

    /**
     * Participants of a conversation carry the id of the phone number in the conversation instead of the id of the
     * contact. That can be the id of someone else, so only the phone number tells who the contact is.
     */
    private fun getContactId(context: Context, contact: org.fossify.commons.models.SimpleContact): Long? {
        return contact.phoneNumbers.firstNotNullOfOrNull { getContactIdForNumber(context, it.value.orEmpty()) }
    }

    private fun getContactIdForNumber(context: Context, number: String): Long? {
        if (number.isBlank() || LxmfAddress.isMeshLike(number) || !context.hasPermission(PERMISSION_READ_CONTACTS)) {
            return null
        }
        return context.contentResolver.query(
            Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
            arrayOf(ContactsContract.PhoneLookup.CONTACT_ID),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0).takeIf { it > 0 } else null
        }
    }

    private fun getContactPublicKey(context: Context, contactId: Long): String? {
        val resolver = context.contentResolver
        val customKey = resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.DATA1),
            CONTACT_KEY_SELECTION,
            arrayOf(CONTACT_KEY_MIME, contactId.toString()),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
        if (!customKey.isNullOrBlank()) {
            return customKey
        }

        return getContactKeyFromImData(resolver, contactId)
    }

    fun storeContactPublicKeyForAddress(context: Context, address: String, publicKey: String) {
        context.getContactFromAddress(address) { contact ->
            if (contact != null) {
                storeContactPublicKey(context, contact, publicKey)
            }
        }
    }

    private fun resolveRawContactId(
        context: Context,
        contact: org.fossify.commons.models.SimpleContact,
    ): Long? {
        val contactId = getContactId(context, contact) ?: return null
        // A contact can consist of several raw contacts. An existing key is replaced where it is.
        val withKey = context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.RAW_CONTACT_ID),
            CONTACT_KEY_SELECTION,
            arrayOf(CONTACT_KEY_MIME, contactId.toString()),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else null
        }
        return withKey ?: context.contentResolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID),
            "${ContactsContract.RawContacts.CONTACT_ID}=? AND ${ContactsContract.RawContacts.DELETED}=0",
            arrayOf(contactId.toString()),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else null
        }
    }

    private fun upsertContactKeyCustomData(
        resolver: android.content.ContentResolver,
        rawId: Long,
        publicKey: String,
    ): Boolean {
        val selection = "${ContactsContract.Data.MIMETYPE}=? AND ${ContactsContract.Data.RAW_CONTACT_ID}=?"
        val selectionArgs = arrayOf(CONTACT_KEY_MIME, rawId.toString())
        val existingId = resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data._ID),
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else null
        }

        val values = android.content.ContentValues().apply {
            put(ContactsContract.Data.MIMETYPE, CONTACT_KEY_MIME)
            put(ContactsContract.Data.RAW_CONTACT_ID, rawId)
            put(ContactsContract.Data.DATA1, publicKey)
        }

        return if (existingId != null) {
            resolver.update(
                ContactsContract.Data.CONTENT_URI,
                values,
                "${ContactsContract.Data._ID}=?",
                arrayOf(existingId.toString())
            ) > 0
        } else {
            resolver.insert(ContactsContract.Data.CONTENT_URI, values) != null
        }
    }

    @Suppress("DEPRECATION")
    private fun upsertContactKeyImData(
        resolver: android.content.ContentResolver,
        rawId: Long,
        publicKey: String,
    ): Boolean {
        val (selection, selectionArgs) = buildImSelection(
            idColumn = ContactsContract.Data.RAW_CONTACT_ID,
            idValue = rawId.toString()
        )
        val existingId = resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data._ID),
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else null
        }

        val values = android.content.ContentValues().apply {
            put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Im.CONTENT_ITEM_TYPE)
            put(ContactsContract.Data.RAW_CONTACT_ID, rawId)
            put(ContactsContract.CommonDataKinds.Im.DATA, publicKey)
            put(ContactsContract.CommonDataKinds.Im.TYPE, ContactsContract.CommonDataKinds.Im.TYPE_CUSTOM)
            put(ContactsContract.CommonDataKinds.Im.LABEL, CONTACT_KEY_LABEL)
            put(ContactsContract.CommonDataKinds.Im.PROTOCOL, ContactsContract.CommonDataKinds.Im.PROTOCOL_CUSTOM)
            put(ContactsContract.CommonDataKinds.Im.CUSTOM_PROTOCOL, CONTACT_KEY_LABEL)
        }

        return if (existingId != null) {
            resolver.update(
                ContactsContract.Data.CONTENT_URI,
                values,
                "${ContactsContract.Data._ID}=?",
                arrayOf(existingId.toString())
            ) > 0
        } else {
            resolver.insert(ContactsContract.Data.CONTENT_URI, values) != null
        }
    }

    private fun deleteContactKeyImData(
        resolver: android.content.ContentResolver,
        rawId: Long,
    ): Boolean {
        val (selection, selectionArgs) = buildImSelection(
            idColumn = ContactsContract.Data.RAW_CONTACT_ID,
            idValue = rawId.toString()
        )
        return resolver.delete(ContactsContract.Data.CONTENT_URI, selection, selectionArgs) > 0
    }

    @Suppress("DEPRECATION")
    private fun getContactKeyFromImData(
        resolver: android.content.ContentResolver,
        contactId: Long,
    ): String? {
        val (selection, selectionArgs) = buildImSelection(ContactsContract.Data.CONTACT_ID, contactId.toString())
        return resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Im.DATA),
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }?.takeIf { it.isNotBlank() }
    }

    @Suppress("DEPRECATION")
    private fun buildImSelection(idColumn: String, idValue: String): Pair<String, Array<String>> {
        val selection = buildString {
            append("${ContactsContract.Data.MIMETYPE}=?")
            append(" AND $idColumn=?")
            append(" AND ((")
            append("${ContactsContract.CommonDataKinds.Im.PROTOCOL}=? AND ")
            append("${ContactsContract.CommonDataKinds.Im.CUSTOM_PROTOCOL}=?")
            append(") OR (")
            append("${ContactsContract.CommonDataKinds.Im.TYPE}=? AND ")
            append("${ContactsContract.CommonDataKinds.Im.LABEL}=?")
            append("))")
        }
        val selectionArgs = arrayOf(
            ContactsContract.CommonDataKinds.Im.CONTENT_ITEM_TYPE,
            idValue,
            ContactsContract.CommonDataKinds.Im.PROTOCOL_CUSTOM.toString(),
            CONTACT_KEY_LABEL,
            ContactsContract.CommonDataKinds.Im.TYPE_CUSTOM.toString(),
            CONTACT_KEY_LABEL
        )
        return selection to selectionArgs
    }

    private fun storeSharedSecret(
        context: Context,
        threadId: Long,
        publicKey: String,
        secret: ByteArray,
        keySetTimeSeconds: Long
    ) {
        val cfg = context.config
        val key = threadId.toString()
        val newSecret = encodeBase64(secret)
        val secrets = decodeMap(cfg.e2eSharedSecrets)
        val oldSecret = secrets[key]
        if (oldSecret != null && oldSecret != newSecret) {
            keepForOldMessages(cfg, key, oldSecret, newSecret)
        }
        cfg.e2eSharedSecrets = encodeMap(secrets + (key to newSecret))
        cfg.e2eKeySetTimes = encodeMap(decodeMap(cfg.e2eKeySetTimes) + (key to keySetTimeSeconds.toString()))
        setKeyInUse(cfg, threadId, publicKey)
    }

    private fun keepForOldMessages(cfg: Config, key: String, oldSecret: String, newSecret: String? = null) {
        val previous = decodeMap(cfg.e2ePreviousSecrets)
        val ofThread = listOf(oldSecret) + previous[key].orEmpty().split(SECRET_SEPARATOR)
        cfg.e2ePreviousSecrets = encodeMap(
            previous + (key to ofThread.filter { it.isNotEmpty() && it != newSecret }.distinct()
                .take(MAX_PREVIOUS_SECRETS).joinToString(SECRET_SEPARATOR))
        )
    }

    /** The secret in use first, then those from before the key of the conversation changed. */
    private fun getAllSecrets(context: Context, threadId: Long): List<ByteArray> {
        val previous = decodeMap(context.config.e2ePreviousSecrets)[threadId.toString()].orEmpty()
            .split(SECRET_SEPARATOR).filter { it.isNotEmpty() }.mapNotNull { decodeBase64(it) }
        return listOfNotNull(getSharedSecret(context, threadId)) + previous
    }

    private fun getSharedSecret(context: Context, threadId: Long): ByteArray? {
        val secrets = decodeMap(context.config.e2eSharedSecrets)
        val encoded = secrets[threadId.toString()] ?: return null
        return decodeBase64(encoded)
    }

    private fun deriveSharedSecret(context: Context, remotePublicKeyBase64: String): ByteArray? {
        ensureKeyPair(context)
        val privateKey = decodePrivateKey(context.config.e2ePrivateKey) ?: return null
        val publicKey = decodePublicKey(remotePublicKeyBase64) ?: return null
        val agreement = KeyAgreement.getInstance(AGREEMENT_ALGORITHM)
        agreement.init(privateKey)
        agreement.doPhase(publicKey, true)
        return agreement.generateSecret()
    }

    private fun deriveAesKey(secret: ByteArray): ByteArray {
        return RnsHkdf.derive(AES_KEY_BYTES, secret, context = AES_KEY_CONTEXT)
    }

    /**
     * Versions up to 0.7.0 mixed in the thread id. Each phone numbers its threads itself, so the other phone could not
     * read these messages. Only used to show the old messages on the phone that sent them.
     */
    private fun deriveLegacyAesKey(secret: ByteArray, threadId: Long): ByteArray {
        val context = threadId.toString().toByteArray(Charsets.UTF_8)
        return RnsHkdf.derive(AES_KEY_BYTES, secret, context = context)
    }

    private fun extractKeyFromMessage(text: String): String? {
        if (!isKeyExchangeMessage(text)) {
            return null
        }
        val encoded = text.removePrefix(E2E_KEY_MESSAGE_PREFIX).trim()
        if (encoded.isEmpty()) {
            return null
        }
        return encoded
    }

    private fun generateKeyPair(): KeyPair {
        val generator = KeyPairGenerator.getInstance(KEY_ALGORITHM)
        generator.initialize(ECGenParameterSpec(CURVE_NAME), SecureRandom())
        return generator.generateKeyPair()
    }

    private fun isValidKeyPair(publicKeyEncoded: String, privateKeyEncoded: String): Boolean {
        val privateKey = decodePrivateKey(privateKeyEncoded) ?: return false
        val publicKey = decodePublicKey(publicKeyEncoded) ?: return false

        return runCatching {
            val challenge = ByteArray(32).also { SecureRandom().nextBytes(it) }
            val signer = Signature.getInstance("SHA256withECDSA")
            signer.initSign(privateKey)
            signer.update(challenge)
            val signature = signer.sign()

            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(publicKey)
            verifier.update(challenge)
            verifier.verify(signature)
        }.getOrDefault(false)
    }

    private fun decodePrivateKey(encoded: String): PrivateKey? {
        return runCatching {
            val bytes = decodeBase64(encoded) ?: return null
            val spec = PKCS8EncodedKeySpec(bytes)
            KeyFactory.getInstance(KEY_ALGORITHM).generatePrivate(spec)
        }.getOrNull()
    }

    private fun decodePublicKey(encoded: String): PublicKey? {
        return runCatching {
            val bytes = decodeBase64(encoded) ?: return null
            val spec = X509EncodedKeySpec(bytes)
            KeyFactory.getInstance(KEY_ALGORITHM).generatePublic(spec)
        }.getOrNull()
    }

    private fun encodeBase64(data: ByteArray): String {
        return Base64.encodeToString(data, Base64.NO_WRAP)
    }

    private fun decodeBase64(data: String): ByteArray? {
        return runCatching { Base64.decode(data, Base64.NO_WRAP) }.getOrNull()
    }

    private fun encodeMap(map: Map<String, String>): String {
        if (map.isEmpty()) {
            return ""
        }
        return org.fossify.messages.extensions.gson.gson.toJson(map)
    }

    private fun decodeMap(data: String): Map<String, String> {
        if (data.isBlank()) {
            return emptyMap()
        }
        val type = object : com.google.gson.reflect.TypeToken<Map<String, String>>() {}.type
        return org.fossify.messages.extensions.gson.gson.fromJson(data, type) ?: emptyMap()
    }

    private fun getKeySetTimeSeconds(context: Context, threadId: Long): Long? {
        return decodeMap(context.config.e2eKeySetTimes)[threadId.toString()]?.toLongOrNull()
    }
}
