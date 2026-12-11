package org.fossify.messages.helpers

import android.content.Context
import org.fossify.messages.extensions.messageReactionsDB
import org.fossify.messages.models.Message
import org.fossify.messages.models.MessageReaction

/**
 * iMessage tapbacks, in the order iMessage shows them.
 *
 * SMS/MMS can't carry reactions, so iPhones send them to non-iMessage recipients as text, e.g.
 * `Loved “See you at 6”` / `Removed a heart from “See you at 6”`. iOS 18+ can react with any emoji,
 * which is sent as `Reacted 😀 to “See you at 6”`. Google Messages understands the same format.
 */
enum class ReactionType(val emoji: String, val addPhrase: String, val removalNoun: String) {
    LOVE("❤️", "Loved", "a heart"),
    LIKE("👍", "Liked", "a like"),
    DISLIKE("👎", "Disliked", "a dislike"),
    LAUGH("😂", "Laughed at", "a laugh"),
    EMPHASIZE("‼️", "Emphasized", "an exclamation"),
    QUESTION("❓", "Questioned", "a question mark"),

    /** Any other emoji (iOS 18+). The emoji itself is carried separately. */
    CUSTOM("", "Reacted", "");

    companion object {
        /** The six classic tapbacks, in iMessage's order. */
        val TAPBACKS = listOf(LOVE, LIKE, DISLIKE, LAUGH, EMPHASIZE, QUESTION)

        fun fromEmoji(emoji: String): ReactionType? {
            val normalized = ReactionHelper.normalizeEmoji(emoji)
            return TAPBACKS.firstOrNull { ReactionHelper.normalizeEmoji(it.emoji) == normalized }
        }
    }
}

/** What a reaction points at when the reacted-to message has no text, e.g. `Loved an image`. */
enum class AttachmentKind(val phrase: String) {
    IMAGE("an image"),
    VIDEO("a video"),
    AUDIO("an audio message"),
    ATTACHMENT("an attachment");

    fun matches(mimetype: String): Boolean = when (this) {
        IMAGE -> mimetype.startsWith("image/", ignoreCase = true)
        VIDEO -> mimetype.startsWith("video/", ignoreCase = true)
        AUDIO -> mimetype.startsWith("audio/", ignoreCase = true)
        ATTACHMENT -> true
    }

    companion object {
        fun fromMimetype(mimetype: String): AttachmentKind = when {
            mimetype.startsWith("image/", ignoreCase = true) -> IMAGE
            mimetype.startsWith("video/", ignoreCase = true) -> VIDEO
            mimetype.startsWith("audio/", ignoreCase = true) -> AUDIO
            else -> ATTACHMENT
        }

        internal fun fromPhrase(phrase: String): AttachmentKind = when (phrase.lowercase()) {
            "an image", "a photo", "a gif" -> IMAGE
            "a video", "a movie" -> VIDEO
            "an audio message" -> AUDIO
            else -> ATTACHMENT
        }
    }
}

data class Tapback(
    val type: ReactionType,
    /** The emoji to show: the tapback's emoji, or the custom emoji for [ReactionType.CUSTOM]. */
    val emoji: String,
    /** Quoted text of the reacted-to message, or null when the target is an attachment. */
    val targetText: String?,
    /** Set when the reaction points at an attachment instead of text. */
    val targetAttachment: AttachmentKind?,
    val isRemoval: Boolean
)

data class PendingTapback(
    val tapback: Tapback,
    val isMine: Boolean,
    val sender: String,
    /** Date of the reaction message, in seconds, used to replay reactions in order. */
    val date: Long,
    /** The reaction message itself, shown as a normal message if its target can't be found. */
    val message: Message
)

object ReactionHelper {
    const val SENDER_ME = "__me__"

    /** Shortest quote that is matched as a prefix when the sender truncated it with "…". */
    private const val MIN_TRUNCATED_QUOTE_LENGTH = 8

    private const val VARIATION_SELECTOR_16 = "️"

    private val regexOptions = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)

    // Group 1 (of the target): quoted text. Group 2: attachment phrase.
    private const val TARGET =
        """(?:[“"](.*)[”"]|(an image|a photo|a gif|a video|a movie|an audio message|an attachment))"""

    private val addTapbackRegex = Regex(
        """^(Loved|Liked|Disliked|Laughed at|Emphasized|Questioned)\s+$TARGET$""",
        regexOptions
    )
    private val addCustomRegex = Regex("""^Reacted\s+(\S+)\s+to\s+$TARGET$""", regexOptions)
    private val removeTapbackRegex = Regex(
        """^Removed\s+(an?\s+(?:heart|like|dislike|laugh|exclamation(?:\s+mark)?|emphasis|question(?:\s+mark)?))\s+from\s+$TARGET$""",
        regexOptions
    )

    // Removal of an iOS 18 emoji reaction. Not confirmed against a real iPhone; accepted loosely.
    private val removeCustomRegex = Regex(
        """^Removed\s+(?:an?\s+)?(\S+)\s+(?:reaction\s+)?from\s+$TARGET$""",
        regexOptions
    )

    fun emojiFor(type: ReactionType): String = type.emoji

    /** Compares emoji ignoring the emoji-presentation selector, so "❤" and "❤️" are the same. */
    fun normalizeEmoji(emoji: String): String = emoji.trim().replace(VARIATION_SELECTOR_16, "")

    /**
     * Builds the text an iPhone would send for this reaction. [targetText] wins over
     * [targetAttachment]; one of them must be set.
     */
    fun buildTapback(
        type: ReactionType,
        emoji: String,
        targetText: String?,
        targetAttachment: AttachmentKind?,
        isRemoval: Boolean
    ): String {
        val target = when {
            !targetText.isNullOrBlank() -> "“$targetText”"
            targetAttachment != null -> targetAttachment.phrase
            else -> throw IllegalArgumentException("A reaction needs a text or attachment target")
        }
        return when {
            type == ReactionType.CUSTOM && isRemoval -> "Removed $emoji from $target"
            type == ReactionType.CUSTOM -> "Reacted $emoji to $target"
            isRemoval -> "Removed ${type.removalNoun} from $target"
            else -> "${type.addPhrase} $target"
        }
    }

    fun parseTapback(body: String): Tapback? {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return null

        addTapbackRegex.find(trimmed)?.let { match ->
            val type = phraseToType(match.groupValues[1]) ?: return null
            return Tapback(type, type.emoji, quotedText(match, 2), attachment(match, 3), isRemoval = false)
        }

        removeTapbackRegex.find(trimmed)?.let { match ->
            val type = removalNounToType(match.groupValues[1]) ?: return null
            return Tapback(type, type.emoji, quotedText(match, 2), attachment(match, 3), isRemoval = true)
        }

        addCustomRegex.find(trimmed)?.let { match ->
            val emoji = match.groupValues[1]
            if (!isEmojiToken(emoji)) return null
            return customTapback(emoji, quotedText(match, 2), attachment(match, 3), isRemoval = false)
        }

        removeCustomRegex.find(trimmed)?.let { match ->
            val emoji = match.groupValues[1]
            if (!isEmojiToken(emoji)) return null
            return customTapback(emoji, quotedText(match, 2), attachment(match, 3), isRemoval = true)
        }

        return null
    }

    private fun customTapback(
        emoji: String,
        targetText: String?,
        targetAttachment: AttachmentKind?,
        isRemoval: Boolean
    ): Tapback {
        // An emoji reaction that happens to be a classic tapback emoji shows the same way.
        val type = ReactionType.fromEmoji(emoji) ?: ReactionType.CUSTOM
        val shownEmoji = if (type == ReactionType.CUSTOM) emoji else type.emoji
        return Tapback(type, shownEmoji, targetText, targetAttachment, isRemoval)
    }

    private fun quotedText(match: MatchResult, group: Int): String? =
        match.groups[group]?.value?.takeIf { it.isNotBlank() }

    private fun attachment(match: MatchResult, group: Int): AttachmentKind? =
        match.groups[group]?.value?.let { AttachmentKind.fromPhrase(it) }

    private fun phraseToType(phrase: String): ReactionType? =
        ReactionType.TAPBACKS.firstOrNull { it.addPhrase.equals(phrase.trim(), ignoreCase = true) }

    private fun removalNounToType(noun: String): ReactionType? {
        val word = noun.trim().lowercase().replace(Regex("""\s+"""), " ")
        return when {
            word.endsWith("heart") -> ReactionType.LOVE
            word.endsWith("dislike") -> ReactionType.DISLIKE
            word.endsWith("like") -> ReactionType.LIKE
            word.endsWith("laugh") -> ReactionType.LAUGH
            word.contains("exclamation") || word.endsWith("emphasis") -> ReactionType.EMPHASIZE
            word.contains("question") -> ReactionType.QUESTION
            else -> null
        }
    }

    /**
     * True for a single emoji (including ZWJ sequences, skin tones, flags and keycaps), so that
     * ordinary sentences like `Reacted badly to “…”` aren't taken for reactions.
     */
    internal fun isEmojiToken(token: String): Boolean {
        if (token.isEmpty() || token.length > 40) return false
        val isKeycap = token.contains('⃣')
        var hasSymbol = false
        var index = 0
        while (index < token.length) {
            val codePoint = token.codePointAt(index)
            index += Character.charCount(codePoint)
            if (Character.isWhitespace(codePoint)) return false
            if (Character.isLetter(codePoint)) return false
            if (Character.isDigit(codePoint) && !isKeycap) return false
            val type = Character.getType(codePoint)
            if (type == Character.OTHER_SYMBOL.toInt() || codePoint == 0x203C || codePoint == 0x2049 || isKeycap) {
                hasSymbol = true
            }
        }
        return hasSymbol
    }

    fun applyTapback(
        context: Context,
        targetMessageId: Long,
        threadId: Long,
        sender: String,
        isMine: Boolean,
        emoji: String,
        isRemoval: Boolean
    ) {
        val dao = context.messageReactionsDB
        if (isRemoval) {
            // Like iMessage, a removal only removes the reaction it names.
            val current = dao.get(targetMessageId, sender) ?: return
            if (normalizeEmoji(current.emoji) == normalizeEmoji(emoji)) {
                dao.delete(targetMessageId, sender)
            }
            return
        }
        val reaction = MessageReaction(
            messageId = targetMessageId,
            threadId = threadId,
            sender = sender,
            emoji = emoji,
            isMine = if (isMine) 1 else 0,
            updatedAt = System.currentTimeMillis()
        )
        dao.insert(reaction)
    }

    /**
     * Finds the newest message the reaction points at. Messages from [preferReceived]'s direction
     * are tried first; in group chats people also react to other participants' messages, so any
     * matching message is accepted after that.
     */
    fun findTargetMessage(messages: List<Message>, tapback: Tapback, preferReceived: Boolean): Message? {
        val candidates = messages.asReversed().filter { !it.isScheduled }
        val matches: (Message) -> Boolean = { message ->
            val text = tapback.targetText
            val attachmentKind = tapback.targetAttachment
            when {
                text != null -> textMatches(message.body, text)
                attachmentKind != null -> message.attachment?.attachments.orEmpty().any {
                    attachmentKind.matches(it.mimetype)
                }

                else -> false
            }
        }
        return candidates.firstOrNull { it.isReceivedMessage() == preferReceived && matches(it) }
            ?: candidates.firstOrNull(matches)
    }

    /** Exact match after trimming, or a prefix match when the quote was truncated with "…". */
    internal fun textMatches(body: String, quoted: String): Boolean {
        val normalizedBody = normalizeText(body)
        val normalizedQuote = normalizeText(quoted)
        if (normalizedQuote.isEmpty()) return false
        if (normalizedBody == normalizedQuote) return true

        val withoutEllipsis = when {
            normalizedQuote.endsWith("…") -> normalizedQuote.dropLast(1)
            normalizedQuote.endsWith("...") -> normalizedQuote.dropLast(3)
            else -> return false
        }.trimEnd()
        return withoutEllipsis.length >= MIN_TRUNCATED_QUOTE_LENGTH &&
            normalizedBody.length > withoutEllipsis.length &&
            normalizedBody.startsWith(withoutEllipsis)
    }

    private fun normalizeText(text: String): String = text.replace("\r\n", "\n").trim()
}
