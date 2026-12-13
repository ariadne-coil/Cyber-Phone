package org.fossify.messages.databases

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.Room
import org.fossify.messages.models.Message
import org.fossify.messages.models.RecycleBinMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
class MessagesDatabaseTest {
    private val context: Application = RuntimeEnvironment.getApplication()

    @Test
    fun clearingTheCacheKeepsMessagesThatExistNowhereElse() {
        val database = createDatabase()
        val dao = database.MessagesDao()
        dao.insertMessages(
            message(id = 1, threadId = 5),
            message(id = 2, threadId = 5, isScheduled = true),
            message(id = -3, threadId = -7),
        )
        dao.deleteAllThatCanBeReloaded()
        assertEquals(setOf(2L, -3L), dao.getAll().map { it.id }.toSet())
        database.close()
    }

    /** Android numbers texts and MMS separately, so both kinds use the same ids. */
    @Test
    fun aTextAndAnMmsWithTheSameIdDoNotAffectEachOther() {
        val database = createDatabase()
        val dao = database.MessagesDao()
        val text = message(id = 7, threadId = 5, body = "Text")
        val mms = message(id = 7, threadId = 6, body = "MMS", isMMS = true)
        dao.insertMessages(text, mms)
        assertEquals(2, dao.getAll().size)

        dao.updateBody(7, isMMS = true, "New")
        dao.updateStatus(7, 64)
        assertEquals("Text" to 64, dao.getThreadMessages(5).single().let { it.body to it.status })
        assertEquals("New" to 0, dao.getThreadMessages(6).single().let { it.body to it.status })

        dao.insertRecycleBinEntry(RecycleBinMessage(7, isMMS = true, deletedTS = 1000))
        assertEquals(listOf(true), dao.getAllRecycleBinMessages().map { it.isMMS })
        assertEquals(listOf(true), dao.getOldRecycleBinMessages(2000).map { it.isMMS })
        assertEquals(1, dao.getNonRecycledThreadMessages(5).size)
        assertTrue(dao.getNonRecycledThreadMessages(6).isEmpty())
        dao.deleteThreadMessages(5)
        assertEquals(1, dao.getAllRecycleBinMessages().size)

        dao.insertMessages(text)
        dao.delete(7, isMMS = true)
        assertEquals(listOf(false), dao.getAll().map { it.isMMS })
        assertEquals(0, dao.getArchivedCount())
        database.close()
    }

    @Test
    fun messagesOfTheSameSecondKeepTheirOrder() {
        val database = createDatabase()
        val dao = database.MessagesDao()
        listOf(3L, 1L, 2L).forEach { dao.insertMessages(message(id = it, threadId = 5)) }
        assertEquals(listOf(1L, 2L, 3L), dao.getThreadMessages(5).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), dao.getNonRecycledThreadMessages(5).map { it.id })
        database.close()
    }

    @Test
    fun aTextAndAnMmsWithTheSameIdAreSelectedSeparately() {
        val text = message(id = 7, threadId = 5)
        val mms = message(id = 7, threadId = 5, isMMS = true)
        assertNotEquals(text.getSelectionKey(), mms.getSelectionKey())
        assertFalse(Message.areItemsTheSame(text, mms))
    }

    @Test
    fun editingAScheduledTextIntoAnMmsReplacesIt() {
        val database = createDatabase()
        val dao = database.MessagesDao()
        dao.insertMessages(message(id = 8, threadId = 5, isMMS = true))
        dao.insertOrUpdate(message(id = 7, threadId = 5, isScheduled = true))
        dao.insertOrUpdate(message(id = 7, threadId = 5, isScheduled = true, isMMS = true))
        assertEquals(listOf(true), dao.getAllScheduledMessages().map { it.isMMS })
        dao.deleteScheduledMessage(7)
        dao.deleteScheduledMessage(8)
        assertEquals(listOf(8L), dao.getAll().map { it.id })
        database.close()
    }

    @Test
    fun updatingFromVersion070KeepsMessagesAndTheRecycleBin() {
        val file = context.getDatabasePath("update.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            createVersion13(old)
            old.insertMessage(id = 1, date = 100, isMMS = 0)
            old.insertMessage(id = 2, date = 100, isMMS = 1)
            old.insertMessage(id = 3, date = 500, isMMS = 0)
            old.insertMessage(id = -4, date = 900, isMMS = 0)
            old.insertMessage(id = 5, date = 9_000, isMMS = 1, isScheduled = 1)
            // Message 3 is newer than its entry, which must have meant the other kind of message. 9 is not stored.
            // An MMS with the id 6 exists, so the entry may have meant that one.
            old.insertMessage(id = 6, date = 100, isMMS = 0)
            listOf(1, 2, 3, -4, 6, 9).forEach { old.execSQL("INSERT INTO recycle_bin_messages VALUES ($it, 200000)") }
        }

        ShadowContentResolver.registerProviderInternal("mms", MmsProvider(listOf(2, 6)))
        val database = Room.databaseBuilder(context, MessagesDatabase::class.java, "update.db")
            .addMigrations(MessagesDatabase.createMigration13To14(context)).allowMainThreadQueries().build()
        val dao = database.MessagesDao()
        val expected = listOf(-4L to false, 1L to false, 2L to true, 3L to false, 5L to true, 6L to false)
        assertEquals(expected, dao.getAll().map { it.id to it.isMMS }.sortedBy { it.first })
        assertTrue(dao.getAll().all { it.body == "Message ${it.id}" && it.threadId == 5L && it.senderName == "Ben" })
        assertEquals(listOf(-4L, 1L, 2L), dao.getAllRecycleBinMessages().map { it.id }.sorted())
        assertEquals(3, dao.getArchivedCount())
        assertEquals(listOf(5L), dao.getAllScheduledMessages().map { it.id })
        database.close()
    }

    private class MmsProvider(private val ids: List<Long>) : ContentProvider() {
        override fun onCreate() = true
        override fun query(
            uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sortOrder: String?
        ): Cursor = MatrixCursor(projection).apply {
            ids.filter { it.toString() in selection!!.split("(", ")", ", ") }.forEach { addRow(arrayOf(it)) }
        }

        override fun getType(uri: Uri) = null
        override fun insert(uri: Uri, values: ContentValues?) = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
    }

    private fun createVersion13(database: SQLiteDatabase) {
        val statements = javaClass.classLoader!!.getResource("messages-database-13.sql")!!.readText()
        statements.lines().filter { it.isNotBlank() }.forEach { database.execSQL(it) }
        database.version = 13
    }

    private fun SQLiteDatabase.insertMessage(id: Long, date: Int, isMMS: Int, isScheduled: Int = 0) = execSQL(
        "INSERT INTO messages (id, body, type, status, participants, date, read, thread_id, is_mms, attachment, " +
            "sender_phone_number, sender_name, sender_photo_uri, subscription_id, is_scheduled) VALUES " +
            "($id, 'Message $id', 1, 0, '[]', $date, 1, 5, $isMMS, NULL, '5550102', 'Ben', '', 1, $isScheduled)"
    )

    private fun createDatabase() = Room.inMemoryDatabaseBuilder(context, MessagesDatabase::class.java)
        .allowMainThreadQueries().build()

    private fun message(
        id: Long,
        threadId: Long,
        isScheduled: Boolean = false,
        isMMS: Boolean = false,
        body: String = "Hi",
    ) = Message(
        id = id,
        body = body,
        type = 1,
        status = 0,
        participants = ArrayList(),
        date = 1,
        read = true,
        threadId = threadId,
        isMMS = isMMS,
        attachment = null,
        senderPhoneNumber = "",
        senderName = "",
        senderPhotoUri = "",
        subscriptionId = 0,
        isScheduled = isScheduled,
    )
}
