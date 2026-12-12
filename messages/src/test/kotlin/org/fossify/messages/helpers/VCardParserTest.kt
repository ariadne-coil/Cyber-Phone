package org.fossify.messages.helpers

import android.net.Uri
import ezvcard.VCard
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VCardParserTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun parse(text: String): List<VCard> {
        val uri = Uri.parse("content://test/${text.hashCode()}.vcf")
        shadowOf(context.contentResolver).registerInputStream(uri, text.replace("\n", "\r\n").byteInputStream())
        val done = CountDownLatch(1)
        var cards = emptyList<VCard>()
        parseVCardFromUri(context, uri) {
            cards = it
            done.countDown()
        }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        return cards
    }

    @Test
    fun readsContactsFromAndroidAndIphone() {
        val cards = parse(
            """
            BEGIN:VCARD
            VERSION:2.1
            N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:M=C3=BCller;J=C3=BCrgen;;;
            TEL;CELL;PREF:+49 151 23456789
            EMAIL;HOME:juergen@example.com
            BDAY:1980-02-29
            END:VCARD
            BEGIN:VCARD
            VERSION:3.0
            PRODID:-//Apple Inc.//iPhone OS 18.0//EN
            N:Appleseed;Johnny;;Dr.;
            FN:Dr. Johnny Appleseed
            ORG:Example;Design
            item1.TEL;type=pref:(555) 123-4567
            item1.X-ABLabel:_$!<Other>!${'$'}_
            NOTE:Line one\\nLine two
            END:VCARD
            """.trimIndent().replace("\\\\n", "\\n")
        )
        assertEquals(listOf("Jürgen Müller", "Dr. Johnny Appleseed"), cards.map { it.parseNameFromVCard() })
        assertEquals("+49 151 23456789", cards[0].telephoneNumbers.single().text)
        assertEquals("CELL", cards[0].telephoneNumbers.single().parameters.type.uppercase())
        assertEquals("juergen@example.com", cards[0].emails.single().value)
        assertEquals("(555) 123-4567", cards[1].telephoneNumbers.single().text)
        assertEquals(listOf("Example", "Design"), cards[1].organization.values)
        assertEquals(listOf("Line one", "Line two"), cards[1].notes.single().value.lines())
    }

    @Test
    fun readsPhotosWithKnownAndUnknownTypes() {
        for (type in listOf("JPEG", "image/png", "SOMETHING-NEW")) {
            val card = parse(
                "BEGIN:VCARD\nVERSION:3.0\nFN:Photo\nPHOTO;ENCODING=b;TYPE=$type:AAECAwQ=\nEND:VCARD\n"
            ).single()
            assertArrayEquals(type, byteArrayOf(0, 1, 2, 3, 4), card.photos.single().data)
        }
    }

    @Test
    fun survivesBrokenFiles() {
        assertEquals(emptyList<VCard>(), parse(""))
        assertEquals(emptyList<VCard>(), parse("not a contact"))
        assertEquals("Cut off", parse("BEGIN:VCARD\nVERSION:3.0\nFN:Cut off\nTEL:1").single().parseNameFromVCard())
    }
}
