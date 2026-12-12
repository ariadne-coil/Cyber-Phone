package org.fossify.messages.databases

import androidx.room.Room
import org.fossify.messages.models.Message
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MessagesDatabaseTest {
    @Test
    fun clearingTheCacheKeepsMessagesThatExistNowhereElse() {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MessagesDatabase::class.java)
            .allowMainThreadQueries().build()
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

    private fun message(id: Long, threadId: Long, isScheduled: Boolean = false) = Message(
        id = id,
        body = "Hi",
        type = 1,
        status = 0,
        participants = ArrayList(),
        date = 1,
        read = true,
        threadId = threadId,
        isMMS = false,
        attachment = null,
        senderPhoneNumber = "",
        senderName = "",
        senderPhotoUri = "",
        subscriptionId = 0,
        isScheduled = isScheduled,
    )
}
