package org.fossify.messages.helpers

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.SimpleContact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver

/** Participants of a conversation carry the id of the phone number, which can be the id of someone else's contact. */
@RunWith(RobolectricTestRunner::class)
class ContactLookupTest {
    private val context: Application = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, Contacts())
    }

    @Test
    fun theKeyIsFoundByPhoneNumber() {
        assertEquals("key of 2", E2eManager.getContactPublicKey(context, participant(id = 6, number = "5550102")))
        assertNull(E2eManager.getContactPublicKey(context, participant(id = 6, number = "5550999")))
        assertNull(E2eManager.getContactPublicKey(context, participant(id = 6, number = MESH_ADDRESS)))
    }

    @Test
    fun theMeshAddressIsFoundByPhoneNumber() {
        val address = MeshDiscoveryManager.getMeshAddressForContact(context, participant(id = 6, number = "5550102"))
        assertEquals("mesh:" + "2".repeat(32), address)
        assertNull(MeshDiscoveryManager.getMeshAddressForContact(context, participant(id = 6, number = "5550999")))
    }

    private fun participant(id: Int, number: String) = SimpleContact(
        rawId = id,
        contactId = id,
        name = "Ben",
        photoUri = "",
        phoneNumbers = arrayListOf(PhoneNumber(number, 0, "", number)),
        birthdays = ArrayList(),
        anniversaries = ArrayList(),
    )

    /** Knows the contacts 2 with the number 5550102 and 6 with the number 5550106. */
    private class Contacts : ContentProvider() {
        override fun onCreate() = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            val cursor = MatrixCursor(projection)
            val id = if (uri.pathSegments.first() == "phone_lookup") {
                when (uri.lastPathSegment) {
                    "5550102" -> "2"
                    "5550106" -> "6"
                    else -> null
                }
            } else {
                selectionArgs.orEmpty().firstOrNull { it == "2" || it == "6" }
            }
            if (id != null) {
                val isKey = selectionArgs.orEmpty().any { it.contains("e2e_key") }
                cursor.addRow(
                    projection.orEmpty().map { column ->
                        when {
                            column != ContactsContract.Data.DATA1 -> id
                            isKey -> "key of $id"
                            else -> "mesh:" + id.repeat(32)
                        }
                    }
                )
            }
            return cursor
        }

        override fun getType(uri: Uri) = null
        override fun insert(uri: Uri, values: ContentValues?) = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
    }

    private companion object {
        const val MESH_ADDRESS = "mesh:5adb7ef8e5497b061eae0151322052ac"
    }
}
