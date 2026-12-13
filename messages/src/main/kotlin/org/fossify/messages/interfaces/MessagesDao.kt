@file:Suppress("MaxLineLength")
package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import org.fossify.messages.models.Message
import org.fossify.messages.models.RecycleBinMessage

@Dao
interface MessagesDao {
    @Transaction
    fun insertOrUpdate(message: Message) {
        if (message.isScheduled) {
            // Editing can turn a text into an MMS, which would not replace the old version.
            deleteScheduledMessage(message.id)
        }
        insertMessages(message)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertRecycleBinEntry(recycleBinMessage: RecycleBinMessage)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertOrIgnore(message: Message): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertMessages(vararg message: Message)

    @Query("SELECT * FROM messages")
    fun getAll(): List<Message>

    @Query("SELECT messages.* FROM messages LEFT OUTER JOIN recycle_bin_messages ON messages.id = recycle_bin_messages.id AND messages.is_mms = recycle_bin_messages.is_mms WHERE recycle_bin_messages.id IS NOT NULL")
    fun getAllRecycleBinMessages(): List<Message>

    @Query("SELECT messages.* FROM messages LEFT OUTER JOIN recycle_bin_messages ON messages.id = recycle_bin_messages.id AND messages.is_mms = recycle_bin_messages.is_mms WHERE recycle_bin_messages.id IS NULL AND is_scheduled = 1")
    fun getAllScheduledMessages(): List<Message>

    @Query("SELECT messages.* FROM messages LEFT OUTER JOIN recycle_bin_messages ON messages.id = recycle_bin_messages.id AND messages.is_mms = recycle_bin_messages.is_mms WHERE recycle_bin_messages.id IS NOT NULL AND recycle_bin_messages.deleted_ts < :timestamp")
    fun getOldRecycleBinMessages(timestamp: Long): List<Message>

    @Query("SELECT * FROM messages WHERE thread_id = :threadId ORDER BY messages.date, messages.id")
    fun getThreadMessages(threadId: Long): List<Message>

    @Query("SELECT messages.* FROM messages LEFT OUTER JOIN recycle_bin_messages ON messages.id = recycle_bin_messages.id AND messages.is_mms = recycle_bin_messages.is_mms WHERE recycle_bin_messages.id IS NULL AND thread_id = :threadId ORDER BY messages.date, messages.id")
    fun getNonRecycledThreadMessages(threadId: Long): List<Message>

    @Query("SELECT messages.* FROM messages LEFT OUTER JOIN recycle_bin_messages ON messages.id = recycle_bin_messages.id AND messages.is_mms = recycle_bin_messages.is_mms WHERE recycle_bin_messages.id IS NOT NULL AND thread_id = :threadId ORDER BY messages.date, messages.id")
    fun getThreadMessagesFromRecycleBin(threadId: Long): List<Message>

    @Query("SELECT messages.* FROM messages LEFT OUTER JOIN recycle_bin_messages ON messages.id = recycle_bin_messages.id AND messages.is_mms = recycle_bin_messages.is_mms WHERE recycle_bin_messages.id IS NULL AND thread_id = :threadId AND is_scheduled = 1")
    fun getScheduledThreadMessages(threadId: Long): List<Message>

    @Query(
        "SELECT m.* FROM messages m " +
            "INNER JOIN (" +
            "SELECT thread_id, MAX(date) AS max_date FROM messages WHERE thread_id < 0 GROUP BY thread_id" +
            ") latest ON latest.thread_id = m.thread_id AND latest.max_date = m.date " +
            "WHERE m.thread_id < 0 " +
            "ORDER BY m.date DESC"
    )
    fun getLatestMeshMessages(): List<Message>

    @Query("SELECT * FROM messages WHERE thread_id = :threadId AND id = :messageId AND is_scheduled = 1")
    fun getScheduledMessageWithId(threadId: Long, messageId: Long): Message

    @Query("SELECT COUNT(*) FROM recycle_bin_messages")
    fun getArchivedCount(): Int

    @Query("SELECT * FROM messages WHERE body LIKE :text")
    fun getMessagesWithText(text: String): List<Message>

    @Query("UPDATE messages SET read = 1 WHERE id = :id AND is_mms = :isMMS")
    fun markRead(id: Long, isMMS: Boolean)

    @Query("UPDATE messages SET read = 1 WHERE thread_id = :threadId")
    fun markThreadRead(threadId: Long)

    /** For texts and mesh messages. MMS have no such status. */
    @Query("UPDATE messages SET type = :type WHERE id = :id AND is_mms = 0")
    fun updateType(id: Long, type: Int): Int

    /** For texts and mesh messages. MMS have no such status. */
    @Query("UPDATE messages SET status = :status WHERE id = :id AND is_mms = 0")
    fun updateStatus(id: Long, status: Int): Int

    @Query("UPDATE messages SET body = :body WHERE id = :id AND is_mms = :isMMS")
    fun updateBody(id: Long, isMMS: Boolean, body: String): Int

    @Transaction
    fun delete(id: Long, isMMS: Boolean) {
        deleteFromMessages(id, isMMS)
        deleteFromRecycleBin(id, isMMS)
    }

    @Query("DELETE FROM messages WHERE id = :id AND is_mms = :isMMS")
    fun deleteFromMessages(id: Long, isMMS: Boolean)

    @Query("DELETE FROM recycle_bin_messages WHERE id = :id AND is_mms = :isMMS")
    fun deleteFromRecycleBin(id: Long, isMMS: Boolean)

    @Query("DELETE FROM messages WHERE id = :id AND is_scheduled = 1")
    fun deleteScheduledMessage(id: Long)

    @Transaction
    fun deleteThreadMessages(threadId: Long) {
        deleteThreadMessagesFromRecycleBin(threadId)
        deleteAllThreadMessages(threadId)
    }

    @Query("DELETE FROM messages WHERE thread_id = :threadId")
    fun deleteAllThreadMessages(threadId: Long)

    @Query(
        "DELETE FROM recycle_bin_messages WHERE EXISTS (" +
            "SELECT 1 FROM messages WHERE messages.id = recycle_bin_messages.id " +
            "AND messages.is_mms = recycle_bin_messages.is_mms AND messages.thread_id = :threadId" +
            ")"
    )
    fun deleteThreadMessagesFromRecycleBin(threadId: Long)

    /** Keeps mesh messages, whose thread ids are negative, and scheduled ones. Android has no copy of those. */
    @Query("DELETE FROM messages WHERE thread_id >= 0 AND is_scheduled = 0")
    fun deleteAllThatCanBeReloaded()
}
