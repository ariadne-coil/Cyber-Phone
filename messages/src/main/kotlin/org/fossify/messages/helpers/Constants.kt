package org.fossify.messages.helpers

import org.fossify.messages.models.Events
import org.greenrobot.eventbus.EventBus
import org.joda.time.DateTime
import org.joda.time.DateTimeZone
import kotlin.math.abs
import kotlin.random.Random

const val THREAD_ID = "thread_id"
const val THREAD_TITLE = "thread_title"
const val THREAD_TEXT = "thread_text"
const val THREAD_AUTO_SEND = "thread_auto_send"
const val THREAD_NUMBER = "thread_number"
const val THREAD_ATTACHMENT_URI = "thread_attachment_uri"
const val THREAD_ATTACHMENT_URIS = "thread_attachment_uris"
const val SEARCHED_MESSAGE_ID = "searched_message_id"
const val USE_SIM_ID_PREFIX = "use_sim_id_"
const val NOTIFICATION_CHANNEL_ID = "fossify_messages"
const val SHOW_CHARACTER_COUNTER = "show_character_counter"
const val USE_SIMPLE_CHARACTERS = "use_simple_characters"
const val SEND_ON_ENTER = "send_on_enter"
const val LOCK_SCREEN_VISIBILITY = "lock_screen_visibility"
const val ENABLE_DELIVERY_REPORTS = "enable_delivery_reports"
const val SEND_LONG_MESSAGE_MMS = "send_long_message_mms"
const val SEND_GROUP_MESSAGE_MMS = "send_group_message_mms"
const val MMS_FILE_SIZE_LIMIT = "mms_file_size_limit"
const val PINNED_CONVERSATIONS = "pinned_conversations"
const val BLOCKED_KEYWORDS = "blocked_keywords"
const val LAST_BLOCKED_KEYWORD_EXPORT_PATH = "last_blocked_keyword_export_path"
const val EXPORT_SMS = "export_sms"
const val EXPORT_MMS = "export_mms"
const val JSON_FILE_EXTENSION = ".json"
const val JSON_MIME_TYPE = "application/json"
const val XML_MIME_TYPE = "text/xml"
const val TXT_MIME_TYPE = "text/plain"
const val IMPORT_SMS = "import_sms"
const val IMPORT_MMS = "import_mms"
const val WAS_DB_CLEARED = "was_db_cleared_4"
const val EXTRA_VCARD_URI = "vcard"
const val SCHEDULED_MESSAGE_ID = "scheduled_message_id"
const val SOFT_KEYBOARD_HEIGHT = "soft_keyboard_height"
const val IS_MMS = "is_mms"
const val MESSAGE_ID = "message_id"
const val USE_RECYCLE_BIN = "use_recycle_bin"
const val LAST_RECYCLE_BIN_CHECK = "last_recycle_bin_check"
const val IS_RECYCLE_BIN = "is_recycle_bin"
const val IS_ARCHIVE_AVAILABLE = "is_archive_available"
const val CUSTOM_NOTIFICATIONS = "custom_notifications"
const val IS_LAUNCHED_FROM_SHORTCUT = "is_launched_from_shortcut"
const val KEEP_CONVERSATIONS_ARCHIVED = "keep_conversations_archived"
const val MESSAGE_CATEGORY_FILTER = "message_category_filter"
const val MESSAGE_CATEGORY_MAIN = "category_main"
const val MESSAGE_CATEGORY_OTP = "category_otp"
const val MESSAGE_CATEGORY_SPAM = "category_spam"
const val SPAM_REPUTATION_THRESHOLD = "spam_reputation_threshold"
const val YACB_COMMUNITY_ENABLED = "yacb_community_enabled"
const val YACB_PROMINENT_DISCLOSURE_ACCEPTED = "yacb_prominent_disclosure_accepted"
const val YACB_LAST_REFRESH = "yacb_last_refresh"
const val YACB_AUTO_UPDATE = "yacb_auto_update"
const val SPAM_REPUTATION_AGGRESSIVE = 0
const val SPAM_REPUTATION_BALANCED = 1
const val SPAM_REPUTATION_CONSERVATIVE = 2
const val SPAM_REPUTATION_VERY_CONSERVATIVE = 3
const val SHORT_CODE_FILTER_MODE = "short_code_filter_mode"
const val SHORT_CODE_FILTER_NEVER_SPAM = 0
const val SHORT_CODE_FILTER_STANDARD = 1
const val SHORT_CODE_FILTER_ALWAYS_SPAM = 2
const val AI_SPAM_ENABLED = "ai_spam_enabled"
const val AI_SPAM_MODEL_URL = "ai_spam_model_url"
const val AI_SPAM_MODEL_ETAG = "ai_spam_model_etag"
const val AI_SPAM_MODEL_LAST_CHECK = "ai_spam_model_last_check"
const val SAFE_NUMBERS = "safe_numbers"
const val SPAM_RATED_NUMBERS = "spam_rated_numbers"
const val NOT_SPAM_RATED_NUMBERS = "not_spam_rated_numbers"
const val E2E_PUBLIC_KEY = "e2e_public_key"
const val E2E_PRIVATE_KEY = "e2e_private_key"
const val E2E_SHARED_SECRETS = "e2e_shared_secrets"
const val E2E_ENCRYPTED_THREADS = "e2e_encrypted_threads"
const val E2E_KEY_SENT_THREADS = "e2e_key_sent_threads"
const val E2E_KEY_SET_TIMES = "e2e_key_set_times"
const val E2E_PREVIOUS_SECRETS = "e2e_previous_secrets"
const val E2E_UNCONFIRMED_KEYS = "e2e_unconfirmed_keys"
const val E2E_KEYS_IN_USE = "e2e_keys_in_use"
const val E2E_REJECTED_CONTACT_KEYS = "e2e_rejected_contact_keys"
const val MESH_UNCONFIRMED_ADDRESSES = "mesh_unconfirmed_addresses"
const val E2E_KEY_MESSAGE_PREFIX = "E2EKEY1:"
const val E2E_ENCRYPTED_MESSAGE_PREFIX = "E2E1:"
const val MESH_ADDRESS_MESSAGE_PREFIX = "MESHADDR1:"
const val MESH_ADDRESS_REPLY_THREADS = "mesh_address_reply_threads"
const val EXTRA_WALLET_DESTINATION = "org.fossify.phone.extra.WALLET_DESTINATION"
const val EXTRA_WALLET_FEDERATION_ID_HINT = "org.fossify.phone.extra.WALLET_FEDERATION_ID_HINT"
// Optional hint for the wallet UI: whether the payment request arrived via an encrypted channel
// (mesh or E2E). Used for applying high-value safety policy.
const val EXTRA_WALLET_SECURE_CHANNEL = "org.fossify.phone.extra.WALLET_SECURE_CHANNEL"
const val EXTRA_WALLET_TOKEN_TEXT = "org.fossify.phone.extra.WALLET_TOKEN_TEXT"
const val EXTRA_WALLET_PAYMENT_REQUEST_TEXT = "org.fossify.phone.extra.WALLET_PAYMENT_REQUEST_TEXT"
const val EXTRA_WALLET_REQUEST_ACTION = "org.fossify.phone.extra.WALLET_REQUEST_ACTION"
const val EXTRA_WALLET_AUTO_PAY = "org.fossify.phone.extra.WALLET_AUTO_PAY"
const val EXTRA_WALLET_REQUEST_ID = "org.fossify.phone.extra.WALLET_REQUEST_ID"
const val EXTRA_WALLET_REQUEST_AMOUNT_SATS = "org.fossify.phone.extra.WALLET_REQUEST_AMOUNT_SATS"
const val EXTRA_WALLET_REQUEST_THREAD_ID = "org.fossify.phone.extra.WALLET_REQUEST_THREAD_ID"
const val WALLET_REQUEST_ACTION_APPROVE = "approve"
const val WALLET_REQUEST_ACTION_DENY = "deny"

private const val PATH = "org.fossify.messages.action."
const val MARK_AS_READ = PATH + "mark_as_read"
const val REPLY = PATH + "reply"
const val COPY_OTP = PATH + "copy_otp"
const val EXTRA_OTP = "extra_otp"

// view types for the thread list view
const val THREAD_DATE_TIME = 1
const val THREAD_RECEIVED_MESSAGE = 2
const val THREAD_SENT_MESSAGE = 3
const val THREAD_SENT_MESSAGE_ERROR = 4
const val THREAD_SENT_MESSAGE_SENT = 5
const val THREAD_SENT_MESSAGE_SENDING = 6
const val THREAD_TYPE_BITS = 3
const val THREAD_KEY_BITS = Long.SIZE_BITS - THREAD_TYPE_BITS
const val THREAD_TYPE_SHIFT = THREAD_KEY_BITS
const val THREAD_KEY_MASK = (1L shl THREAD_KEY_BITS) - 1

// view types for attachment list
const val ATTACHMENT_DOCUMENT = 7
const val ATTACHMENT_MEDIA = 8
const val ATTACHMENT_VCARD = 9
const val ATTACHMENT_AUDIO = 10

// lock screen visibility constants
const val LOCK_SCREEN_SENDER_MESSAGE = 1
const val LOCK_SCREEN_SENDER = 2
const val LOCK_SCREEN_NOTHING = 3

const val FILE_SIZE_NONE = -1L
const val FILE_SIZE_100_KB = 102_400L
const val FILE_SIZE_200_KB = 204_800L
const val FILE_SIZE_300_KB = 307_200L
const val FILE_SIZE_600_KB = 614_400L
const val FILE_SIZE_1_MB = 1_048_576L
const val FILE_SIZE_2_MB = 2_097_152L

const val MESSAGES_LIMIT = 50
const val MAX_MESSAGE_LENGTH = 5000

// intent launch request codes
const val PICK_PHOTO_INTENT = 42
const val PICK_VIDEO_INTENT = 49
const val PICK_SAVE_FILE_INTENT = 43
const val CAPTURE_PHOTO_INTENT = 44
const val CAPTURE_VIDEO_INTENT = 45
const val CAPTURE_AUDIO_INTENT = 46
const val PICK_DOCUMENT_INTENT = 47
const val PICK_CONTACT_INTENT = 48
const val PICK_SAVE_DIR_INTENT = 50
const val WALLET_SEND_TOKEN_INTENT = 51
const val WALLET_RESPOND_REQUEST_INTENT = 52

const val BLOCKED_KEYWORDS_EXPORT_DELIMITER = ","
const val BLOCKED_KEYWORDS_EXPORT_EXTENSION = ".txt"

fun refreshMessages() {
    EventBus.getDefault().post(Events.RefreshMessages())
}

fun refreshConversations() {
    EventBus.getDefault().post(Events.RefreshConversations())
}

/** Not to be used with real messages persisted in the telephony db. This is for internal use only (e.g. scheduled messages, notification ids etc). */
fun generateRandomId(length: Int = 9): Long {
    val millis = DateTime.now(DateTimeZone.UTC).millis
    val random = abs(Random(millis).nextLong())
    return random.toString().takeLast(length).toLong()
}

fun generateStableId(type: Int, key: Long): Long {
    require(type in 0 until (1 shl THREAD_TYPE_BITS))
    return (type.toLong() shl THREAD_TYPE_SHIFT) or (key and THREAD_KEY_MASK)
}
