package org.fossify.messages.helpers

import org.fossify.messages.models.Attachment
import org.fossify.messages.models.Message
import org.fossify.messages.models.MessageAttachment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionHelperTest {

    @Test
    fun parsesAllSixIPhoneTapbacks() {
        val expected = mapOf(
            "Loved “See you at 6”" to ReactionType.LOVE,
            "Liked “See you at 6”" to ReactionType.LIKE,
            "Disliked “See you at 6”" to ReactionType.DISLIKE,
            "Laughed at “See you at 6”" to ReactionType.LAUGH,
            "Emphasized “See you at 6”" to ReactionType.EMPHASIZE,
            "Questioned “See you at 6”" to ReactionType.QUESTION,
        )
        expected.forEach { (body, type) ->
            val tapback = ReactionHelper.parseTapback(body)!!
            assertEquals(body, type, tapback.type)
            assertEquals(body, type.emoji, tapback.emoji)
            assertEquals(body, "See you at 6", tapback.targetText)
            assertFalse(body, tapback.isRemoval)
        }
    }

    @Test
    fun parsesIPhoneRemovalWording() {
        val expected = mapOf(
            "Removed a heart from “ok”" to ReactionType.LOVE,
            "Removed a like from “ok”" to ReactionType.LIKE,
            "Removed a dislike from “ok”" to ReactionType.DISLIKE,
            "Removed a laugh from “ok”" to ReactionType.LAUGH,
            "Removed an exclamation from “ok”" to ReactionType.EMPHASIZE,
            "Removed a question mark from “ok”" to ReactionType.QUESTION,
        )
        expected.forEach { (body, type) ->
            val tapback = ReactionHelper.parseTapback(body)!!
            assertEquals(body, type, tapback.type)
            assertEquals(body, "ok", tapback.targetText)
            assertTrue(body, tapback.isRemoval)
        }
    }

    @Test
    fun parsesIos18EmojiReactions() {
        val tapback = ReactionHelper.parseTapback("Reacted 🔥 to “new job!”")!!
        assertEquals(ReactionType.CUSTOM, tapback.type)
        assertEquals("🔥", tapback.emoji)
        assertEquals("new job!", tapback.targetText)
        assertFalse(tapback.isRemoval)

        // ZWJ sequence with skin tone, and a flag.
        assertEquals("🧑🏽‍💻", ReactionHelper.parseTapback("Reacted 🧑🏽‍💻 to “ship it”")!!.emoji)
        assertEquals("🇨🇦", ReactionHelper.parseTapback("Reacted 🇨🇦 to “eh”")!!.emoji)

        val removal = ReactionHelper.parseTapback("Removed 🔥 from “new job!”")!!
        assertEquals("🔥", removal.emoji)
        assertTrue(removal.isRemoval)
    }

    @Test
    fun emojiReactionWithATapbackEmojiShowsAsThatTapback() {
        val tapback = ReactionHelper.parseTapback("Reacted ❤ to “hi”")!!
        assertEquals(ReactionType.LOVE, tapback.type)
        assertEquals(ReactionType.LOVE.emoji, tapback.emoji)
    }

    @Test
    fun parsesReactionsToImagesAndMultilineQuotes() {
        val image = ReactionHelper.parseTapback("Loved an image")!!
        assertEquals(ReactionType.LOVE, image.type)
        assertNull(image.targetText)
        assertEquals(AttachmentKind.IMAGE, image.targetAttachment)

        assertEquals(AttachmentKind.VIDEO, ReactionHelper.parseTapback("Laughed at a movie")!!.targetAttachment)
        assertEquals(AttachmentKind.IMAGE, ReactionHelper.parseTapback("Reacted 😍 to an image")!!.targetAttachment)

        val multiline = ReactionHelper.parseTapback("Liked “line one\nline two”")!!
        assertEquals("line one\nline two", multiline.targetText)

        val withQuotes = ReactionHelper.parseTapback("Emphasized “he said “now” twice”")!!
        assertEquals("he said “now” twice", withQuotes.targetText)
    }

    @Test
    fun ignoresOrdinaryMessages() {
        listOf(
            "Loved it",
            "Reacted badly to “the news”",
            "Reacted 2 to “x”",
            "I liked “that”",
            "Removed a tooth from “my mouth”",
            "“just a quote”",
            "",
        ).forEach { assertNull(it, ReactionHelper.parseTapback(it)) }
    }

    @Test
    fun buildsTheSameTextAnIPhoneSends() {
        assertEquals(
            "Loved “See you at 6”",
            ReactionHelper.buildTapback(ReactionType.LOVE, "❤️", "See you at 6", null, isRemoval = false)
        )
        assertEquals(
            "Removed an exclamation from “ok”",
            ReactionHelper.buildTapback(ReactionType.EMPHASIZE, "‼️", "ok", null, isRemoval = true)
        )
        assertEquals(
            "Reacted 🔥 to “new job!”",
            ReactionHelper.buildTapback(ReactionType.CUSTOM, "🔥", "new job!", null, isRemoval = false)
        )
        assertEquals(
            "Liked an image",
            ReactionHelper.buildTapback(ReactionType.LIKE, "👍", null, AttachmentKind.IMAGE, isRemoval = false)
        )
    }

    @Test
    fun builtReactionsParseBack() {
        ReactionType.TAPBACKS.forEach { type ->
            listOf(false, true).forEach { removal ->
                val body = ReactionHelper.buildTapback(type, type.emoji, "Text", null, removal)
                val parsed = ReactionHelper.parseTapback(body)!!
                assertEquals(body, type, parsed.type)
                assertEquals(body, removal, parsed.isRemoval)
            }
        }
    }

    @Test
    fun matchesTruncatedQuotesOnlyWhenLongEnough() {
        assertTrue(ReactionHelper.textMatches("  hello there  ", "hello there"))
        assertTrue(ReactionHelper.textMatches("This is a fairly long message", "This is a fairly…"))
        assertTrue(ReactionHelper.textMatches("This is a fairly long message", "This is a fairly..."))
        assertFalse(ReactionHelper.textMatches("Hi there friend", "Hi…"))
        assertFalse(ReactionHelper.textMatches("hello there", "hello"))
    }

    @Test
    fun findsTargetInPreferredDirectionThenAnyDirection() {
        val mineOld = message(id = 1, body = "ok", received = false)
        val theirs = message(id = 2, body = "ok", received = true)
        val mineNew = message(id = 3, body = "ok", received = false)
        val thread = listOf(mineOld, theirs, mineNew)
        val tapback = ReactionHelper.parseTapback("Liked “ok”")!!

        assertSame(mineNew, ReactionHelper.findTargetMessage(thread, tapback, preferReceived = false))
        assertSame(theirs, ReactionHelper.findTargetMessage(thread, tapback, preferReceived = true))
        // Group chats: someone reacting to another participant's message.
        assertSame(theirs, ReactionHelper.findTargetMessage(listOf(theirs), tapback, preferReceived = false))
    }

    @Test
    fun findsImageTargets() {
        val text = message(id = 1, body = "look", received = false)
        val photo = message(id = 2, body = "", received = false, mimetype = "image/jpeg")
        val tapback = ReactionHelper.parseTapback("Loved an image")!!
        assertSame(photo, ReactionHelper.findTargetMessage(listOf(photo, text), tapback, preferReceived = false))
        assertNull(ReactionHelper.findTargetMessage(listOf(text), tapback, preferReceived = false))
    }

    private fun message(id: Long, body: String, received: Boolean, mimetype: String? = null): Message {
        val attachment = mimetype?.let {
            MessageAttachment(id, "", arrayListOf(Attachment(null, id, "content://mms/part/$id", it, 0, 0, "")))
        }
        return Message(
            id = id,
            body = body,
            type = if (received) 1 else 2,
            status = 0,
            participants = ArrayList(),
            date = id.toInt(),
            read = true,
            threadId = 1,
            isMMS = mimetype != null,
            attachment = attachment,
            senderPhoneNumber = "",
            senderName = "",
            senderPhotoUri = "",
            subscriptionId = 0
        )
    }
}
