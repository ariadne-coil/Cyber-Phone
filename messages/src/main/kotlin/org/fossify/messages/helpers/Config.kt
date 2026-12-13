package org.fossify.messages.helpers

import android.content.Context
import org.fossify.commons.helpers.BaseConfig
import org.fossify.messages.extensions.getDefaultKeyboardHeight
import org.fossify.messages.models.Conversation

class Config(context: Context) : BaseConfig(context) {
    companion object {
        fun newInstance(context: Context) = Config(context)
    }

    fun saveUseSIMIdAtNumber(number: String, SIMId: Int) {
        prefs.edit().putInt(USE_SIM_ID_PREFIX + number, SIMId).apply()
    }

    fun getUseSIMIdAtNumber(number: String) = prefs.getInt(USE_SIM_ID_PREFIX + number, 0)

    var showCharacterCounter: Boolean
        get() = prefs.getBoolean(SHOW_CHARACTER_COUNTER, false)
        set(showCharacterCounter) = prefs.edit()
            .putBoolean(SHOW_CHARACTER_COUNTER, showCharacterCounter).apply()

    var useSimpleCharacters: Boolean
        get() = prefs.getBoolean(USE_SIMPLE_CHARACTERS, false)
        set(useSimpleCharacters) = prefs.edit()
            .putBoolean(USE_SIMPLE_CHARACTERS, useSimpleCharacters).apply()

    var sendOnEnter: Boolean
        get() = prefs.getBoolean(SEND_ON_ENTER, false)
        set(sendOnEnter) = prefs.edit().putBoolean(SEND_ON_ENTER, sendOnEnter).apply()

    var enableDeliveryReports: Boolean
        get() = prefs.getBoolean(ENABLE_DELIVERY_REPORTS, false)
        set(enableDeliveryReports) = prefs.edit()
            .putBoolean(ENABLE_DELIVERY_REPORTS, enableDeliveryReports).apply()

    var sendLongMessageMMS: Boolean
        get() = prefs.getBoolean(SEND_LONG_MESSAGE_MMS, false)
        set(sendLongMessageMMS) = prefs.edit().putBoolean(SEND_LONG_MESSAGE_MMS, sendLongMessageMMS)
            .apply()

    var sendGroupMessageMMS: Boolean
        get() = prefs.getBoolean(SEND_GROUP_MESSAGE_MMS, false)
        set(sendGroupMessageMMS) = prefs.edit()
            .putBoolean(SEND_GROUP_MESSAGE_MMS, sendGroupMessageMMS).apply()

    val isGroupMessageMmsPreferenceResolved: Boolean
        get() = prefs.contains(SEND_GROUP_MESSAGE_MMS)

    var lockScreenVisibilitySetting: Int
        get() = prefs.getInt(LOCK_SCREEN_VISIBILITY, LOCK_SCREEN_SENDER_MESSAGE)
        set(lockScreenVisibilitySetting) = prefs.edit()
            .putInt(LOCK_SCREEN_VISIBILITY, lockScreenVisibilitySetting).apply()

    var mmsFileSizeLimit: Long
        get() = prefs.getLong(MMS_FILE_SIZE_LIMIT, FILE_SIZE_200_KB)
        set(mmsFileSizeLimit) = prefs.edit().putLong(MMS_FILE_SIZE_LIMIT, mmsFileSizeLimit).apply()

    var pinnedConversations: Set<String>
        get() = prefs.getStringSet(PINNED_CONVERSATIONS, HashSet<String>())!!
        set(pinnedConversations) = prefs.edit()
            .putStringSet(PINNED_CONVERSATIONS, pinnedConversations).apply()

    fun addPinnedConversationByThreadId(threadId: Long) {
        pinnedConversations = pinnedConversations.plus(threadId.toString())
    }

    fun addPinnedConversations(conversations: List<Conversation>) {
        pinnedConversations = pinnedConversations.plus(conversations.map { it.threadId.toString() })
    }

    fun removePinnedConversationByThreadId(threadId: Long) {
        pinnedConversations = pinnedConversations.minus(threadId.toString())
    }

    fun removePinnedConversations(conversations: List<Conversation>) {
        pinnedConversations =
            pinnedConversations.minus(conversations.map { it.threadId.toString() })
    }

    var blockedKeywords: Set<String>
        get() = prefs.getStringSet(BLOCKED_KEYWORDS, HashSet<String>())!!
        set(blockedKeywords) = prefs.edit().putStringSet(BLOCKED_KEYWORDS, blockedKeywords).apply()

    fun addBlockedKeyword(keyword: String) {
        blockedKeywords = blockedKeywords.plus(keyword)
    }

    fun removeBlockedKeyword(keyword: String) {
        blockedKeywords = blockedKeywords.minus(keyword)
    }

    var exportSms: Boolean
        get() = prefs.getBoolean(EXPORT_SMS, true)
        set(exportSms) = prefs.edit().putBoolean(EXPORT_SMS, exportSms).apply()

    var exportMms: Boolean
        get() = prefs.getBoolean(EXPORT_MMS, true)
        set(exportMms) = prefs.edit().putBoolean(EXPORT_MMS, exportMms).apply()

    var importSms: Boolean
        get() = prefs.getBoolean(IMPORT_SMS, true)
        set(importSms) = prefs.edit().putBoolean(IMPORT_SMS, importSms).apply()

    var importMms: Boolean
        get() = prefs.getBoolean(IMPORT_MMS, true)
        set(importMms) = prefs.edit().putBoolean(IMPORT_MMS, importMms).apply()

    var wasDbCleared: Boolean
        get() = prefs.getBoolean(WAS_DB_CLEARED, false)
        set(wasDbCleared) = prefs.edit().putBoolean(WAS_DB_CLEARED, wasDbCleared).apply()

    var keyboardHeight: Int
        get() = prefs.getInt(SOFT_KEYBOARD_HEIGHT, context.getDefaultKeyboardHeight())
        set(keyboardHeight) = prefs.edit().putInt(SOFT_KEYBOARD_HEIGHT, keyboardHeight).apply()

    var useRecycleBin: Boolean
        get() = prefs.getBoolean(USE_RECYCLE_BIN, false)
        set(useRecycleBin) = prefs.edit().putBoolean(USE_RECYCLE_BIN, useRecycleBin).apply()

    var lastRecycleBinCheck: Long
        get() = prefs.getLong(LAST_RECYCLE_BIN_CHECK, 0L)
        set(lastRecycleBinCheck) = prefs.edit().putLong(LAST_RECYCLE_BIN_CHECK, lastRecycleBinCheck)
            .apply()

    var isArchiveAvailable: Boolean
        get() = prefs.getBoolean(IS_ARCHIVE_AVAILABLE, true)
        set(isArchiveAvailable) = prefs.edit().putBoolean(IS_ARCHIVE_AVAILABLE, isArchiveAvailable)
            .apply()

    var customNotifications: Set<String>
        get() = prefs.getStringSet(CUSTOM_NOTIFICATIONS, HashSet<String>())!!
        set(customNotifications) = prefs.edit()
            .putStringSet(CUSTOM_NOTIFICATIONS, customNotifications).apply()

    fun addCustomNotificationsByThreadId(threadId: Long) {
        customNotifications = customNotifications.plus(threadId.toString())
    }

    fun removeCustomNotificationsByThreadId(threadId: Long) {
        customNotifications = customNotifications.minus(threadId.toString())
    }

    var lastBlockedKeywordExportPath: String
        get() = prefs.getString(LAST_BLOCKED_KEYWORD_EXPORT_PATH, "")!!
        set(lastBlockedNumbersExportPath) = prefs.edit()
            .putString(LAST_BLOCKED_KEYWORD_EXPORT_PATH, lastBlockedNumbersExportPath).apply()

    var keepConversationsArchived: Boolean
        get() = prefs.getBoolean(KEEP_CONVERSATIONS_ARCHIVED, false)
        set(keepConversationsArchived) = prefs.edit()
            .putBoolean(KEEP_CONVERSATIONS_ARCHIVED, keepConversationsArchived).apply()

    var messageCategoryFilter: String
        get() = prefs.getString(MESSAGE_CATEGORY_FILTER, MESSAGE_CATEGORY_MAIN) ?: MESSAGE_CATEGORY_MAIN
        set(value) = prefs.edit().putString(MESSAGE_CATEGORY_FILTER, value).apply()

    var spamReputationThreshold: Int
        get() = prefs.getInt(SPAM_REPUTATION_THRESHOLD, SPAM_REPUTATION_BALANCED)
        set(value) = prefs.edit().putInt(SPAM_REPUTATION_THRESHOLD, value).apply()

    var yacbCommunityEnabled: Boolean
        get() = prefs.getBoolean(YACB_COMMUNITY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(YACB_COMMUNITY_ENABLED, value).apply()

    var yacbProminentDisclosureAccepted: Boolean
        get() = prefs.getBoolean(YACB_PROMINENT_DISCLOSURE_ACCEPTED, false)
        set(value) = prefs.edit().putBoolean(YACB_PROMINENT_DISCLOSURE_ACCEPTED, value).apply()

    var yacbLastRefresh: Long
        get() = prefs.getLong(YACB_LAST_REFRESH, 0L)
        set(value) = prefs.edit().putLong(YACB_LAST_REFRESH, value).apply()

    var yacbAutoUpdate: Boolean
        get() = prefs.getBoolean(YACB_AUTO_UPDATE, true)
        set(value) = prefs.edit().putBoolean(YACB_AUTO_UPDATE, value).apply()

    var shortCodeFilterMode: Int
        get() = prefs.getInt(SHORT_CODE_FILTER_MODE, SHORT_CODE_FILTER_NEVER_SPAM)
        set(value) = prefs.edit().putInt(SHORT_CODE_FILTER_MODE, value).apply()

    var aiSpamEnabled: Boolean
        get() = prefs.getBoolean(AI_SPAM_ENABLED, false)
        set(value) = prefs.edit().putBoolean(AI_SPAM_ENABLED, value).apply()

    var aiSpamModelUrl: String
        get() = prefs.getString(AI_SPAM_MODEL_URL, "") ?: ""
        set(value) = prefs.edit().putString(AI_SPAM_MODEL_URL, value).apply()

    var aiSpamModelEtag: String
        get() = prefs.getString(AI_SPAM_MODEL_ETAG, "") ?: ""
        set(value) = prefs.edit().putString(AI_SPAM_MODEL_ETAG, value).apply()

    var aiSpamModelLastCheck: Long
        get() = prefs.getLong(AI_SPAM_MODEL_LAST_CHECK, 0L)
        set(value) = prefs.edit().putLong(AI_SPAM_MODEL_LAST_CHECK, value).apply()

    var safeNumbers: Set<String>
        get() = prefs.getStringSet(SAFE_NUMBERS, HashSet()) ?: HashSet()
        set(value) = prefs.edit().putStringSet(SAFE_NUMBERS, value).apply()

    fun addSafeNumber(number: String) {
        safeNumbers = safeNumbers.plus(number)
    }

    fun removeSafeNumber(number: String) {
        safeNumbers = safeNumbers.minus(number)
    }

    var spamRatedNumbers: Set<String>
        get() = prefs.getStringSet(SPAM_RATED_NUMBERS, HashSet()) ?: HashSet()
        set(value) = prefs.edit().putStringSet(SPAM_RATED_NUMBERS, value).apply()

    var notSpamRatedNumbers: Set<String>
        get() = prefs.getStringSet(NOT_SPAM_RATED_NUMBERS, HashSet()) ?: HashSet()
        set(value) = prefs.edit().putStringSet(NOT_SPAM_RATED_NUMBERS, value).apply()

    fun addSpamRatedNumber(number: String) {
        spamRatedNumbers = spamRatedNumbers.plus(number)
    }

    fun addNotSpamRatedNumber(number: String) {
        notSpamRatedNumbers = notSpamRatedNumbers.plus(number)
    }

    var e2ePublicKey: String
        get() = SensitivePrefs.getString(prefs, E2E_PUBLIC_KEY)
        set(value) = SensitivePrefs.putString(prefs, E2E_PUBLIC_KEY, value)

    var e2ePrivateKey: String
        get() = SensitivePrefs.getString(prefs, E2E_PRIVATE_KEY)
        set(value) = SensitivePrefs.putString(prefs, E2E_PRIVATE_KEY, value)

    var e2eSharedSecrets: String
        get() = SensitivePrefs.getString(prefs, E2E_SHARED_SECRETS)
        set(value) = SensitivePrefs.putString(prefs, E2E_SHARED_SECRETS, value)

    /** Former secrets of conversations whose key has changed, to keep the older messages readable. */
    var e2ePreviousSecrets: String
        get() = SensitivePrefs.getString(prefs, E2E_PREVIOUS_SECRETS)
        set(value) = SensitivePrefs.putString(prefs, E2E_PREVIOUS_SECRETS, value)

    /** Changed keys that the user has not confirmed yet, by thread id. */
    var e2eUnconfirmedKeys: String
        get() = prefs.getString(E2E_UNCONFIRMED_KEYS, "") ?: ""
        set(value) = prefs.edit().putString(E2E_UNCONFIRMED_KEYS, value).apply()

    /** The key of the other person that a conversation uses, by thread id. Empty when it is not known. */
    var e2eKeysInUse: String
        get() = prefs.getString(E2E_KEYS_IN_USE, "") ?: ""
        set(value) = prefs.edit().putString(E2E_KEYS_IN_USE, value).apply()

    /** Keys in contacts that the user does not want to use for the conversation, by thread id. */
    var e2eRejectedContactKeys: String
        get() = prefs.getString(E2E_REJECTED_CONTACT_KEYS, "") ?: ""
        set(value) = prefs.edit().putString(E2E_REJECTED_CONTACT_KEYS, value).apply()

    /** Changed mesh addresses that the user has not confirmed yet, by thread id. */
    var meshUnconfirmedAddresses: String
        get() = prefs.getString(MESH_UNCONFIRMED_ADDRESSES, "") ?: ""
        set(value) = prefs.edit().putString(MESH_UNCONFIRMED_ADDRESSES, value).apply()

    var e2eEncryptedThreads: Set<String>
        get() = prefs.getStringSet(E2E_ENCRYPTED_THREADS, HashSet()) ?: HashSet()
        set(value) = prefs.edit().putStringSet(E2E_ENCRYPTED_THREADS, value).apply()

    var e2eKeySentThreads: Set<String>
        get() = prefs.getStringSet(E2E_KEY_SENT_THREADS, HashSet()) ?: HashSet()
        set(value) = prefs.edit().putStringSet(E2E_KEY_SENT_THREADS, value).apply()

    var e2eKeySetTimes: String
        get() = prefs.getString(E2E_KEY_SET_TIMES, "") ?: ""
        set(value) = prefs.edit().putString(E2E_KEY_SET_TIMES, value).apply()

    var meshAddressReplyThreads: Set<String>
        get() = prefs.getStringSet(MESH_ADDRESS_REPLY_THREADS, HashSet()) ?: HashSet()
        set(value) = prefs.edit().putStringSet(MESH_ADDRESS_REPLY_THREADS, value).apply()
}
