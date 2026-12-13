@file:Suppress("MagicNumber")
package org.fossify.messages.databases

import android.content.Context
import android.provider.Telephony
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.fossify.messages.helpers.Converters
import org.fossify.messages.interfaces.AttachmentsDao
import org.fossify.messages.interfaces.ConversationsDao
import org.fossify.messages.interfaces.DraftsDao
import org.fossify.messages.interfaces.MessageCategoryCacheDao
import org.fossify.messages.interfaces.MessageAttachmentsDao
import org.fossify.messages.interfaces.MessageReactionsDao
import org.fossify.messages.interfaces.MessagesDao
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Draft
import org.fossify.messages.models.Message
import org.fossify.messages.models.MessageCategoryCache
import org.fossify.messages.models.MessageAttachment
import org.fossify.messages.models.MessageReaction
import org.fossify.messages.models.RecycleBinMessage

@Database(
    entities = [
        Conversation::class,
        Attachment::class,
        MessageAttachment::class,
        Message::class,
        RecycleBinMessage::class,
        Draft::class,
        MessageCategoryCache::class,
        MessageReaction::class
    ],
    version = 14
)
@TypeConverters(Converters::class)
abstract class MessagesDatabase : RoomDatabase() {

    abstract fun ConversationsDao(): ConversationsDao

    abstract fun AttachmentsDao(): AttachmentsDao

    abstract fun MessageAttachmentsDao(): MessageAttachmentsDao

    abstract fun MessagesDao(): MessagesDao

    abstract fun DraftsDao(): DraftsDao

    abstract fun MessageCategoryCacheDao(): MessageCategoryCacheDao

    abstract fun MessageReactionsDao(): MessageReactionsDao

    companion object {
        private var db: MessagesDatabase? = null

        fun getInstance(context: Context): MessagesDatabase {
            if (db == null) {
                synchronized(MessagesDatabase::class) {
                    if (db == null) {
                        db = Room.databaseBuilder(
                            context = context.applicationContext,
                            klass = MessagesDatabase::class.java,
                            name = "conversations.db"
                        )
                            .addMigrations(MIGRATION_1_2)
                            .addMigrations(MIGRATION_2_3)
                            .addMigrations(MIGRATION_3_4)
                            .addMigrations(MIGRATION_4_5)
                            .addMigrations(MIGRATION_5_6)
                            .addMigrations(MIGRATION_6_7)
                            .addMigrations(MIGRATION_7_8)
                            .addMigrations(MIGRATION_8_9)
                            .addMigrations(MIGRATION_9_10)
                            .addMigrations(MIGRATION_10_11)
                            .addMigrations(MIGRATION_11_12)
                            .addMigrations(MIGRATION_12_13)
                            .addMigrations(createMigration13To14(context.applicationContext))
                            .build()
                    }
                }
            }
            return db!!
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("CREATE TABLE IF NOT EXISTS `messages` (`id` INTEGER PRIMARY KEY NOT NULL, `body` TEXT NOT NULL, `type` INTEGER NOT NULL, `participants` TEXT NOT NULL, `date` INTEGER NOT NULL, `read` INTEGER NOT NULL, `thread_id` INTEGER NOT NULL, `is_mms` INTEGER NOT NULL, `attachment` TEXT, `sender_name` TEXT NOT NULL, `sender_photo_uri` TEXT NOT NULL, `subscription_id` INTEGER NOT NULL)")

                    execSQL("CREATE TABLE IF NOT EXISTS `message_attachments` (`id` INTEGER PRIMARY KEY NOT NULL, `text` TEXT NOT NULL, `attachments` TEXT NOT NULL)")

                    execSQL("CREATE TABLE IF NOT EXISTS `attachments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT, `message_id` INTEGER NOT NULL, `uri_string` TEXT NOT NULL, `mimetype` TEXT NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `filename` TEXT NOT NULL)")
                    execSQL("CREATE UNIQUE INDEX `index_attachments_message_id` ON `attachments` (`message_id`)")
                }
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("CREATE TABLE conversations_new (`thread_id` INTEGER NOT NULL PRIMARY KEY, `snippet` TEXT NOT NULL, `date` INTEGER NOT NULL, `read` INTEGER NOT NULL, `title` TEXT NOT NULL, `photo_uri` TEXT NOT NULL, `is_group_conversation` INTEGER NOT NULL, `phone_number` TEXT NOT NULL)")

                    execSQL(
                        "INSERT OR IGNORE INTO conversations_new (thread_id, snippet, date, read, title, photo_uri, is_group_conversation, phone_number) " +
                                "SELECT thread_id, snippet, date, read, title, photo_uri, is_group_conversation, phone_number FROM conversations"
                    )

                    execSQL("DROP TABLE conversations")

                    execSQL("ALTER TABLE conversations_new RENAME TO conversations")

                    execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_conversations_id` ON `conversations` (`thread_id`)")
                }
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("ALTER TABLE messages ADD COLUMN status INTEGER NOT NULL DEFAULT -1")
                }
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("ALTER TABLE messages ADD COLUMN is_scheduled INTEGER NOT NULL DEFAULT 0")
                    execSQL("ALTER TABLE conversations ADD COLUMN is_scheduled INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("ALTER TABLE conversations ADD COLUMN uses_custom_title INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("ALTER TABLE messages ADD COLUMN sender_phone_number TEXT NOT NULL DEFAULT ''")
                }
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("ALTER TABLE conversations ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
                    execSQL("CREATE TABLE IF NOT EXISTS `recycle_bin_messages` (`id` INTEGER NOT NULL PRIMARY KEY, `deleted_ts` INTEGER NOT NULL)")
                    execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_recycle_bin_messages_id` ON `recycle_bin_messages` (`id`)")
                }
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("CREATE TABLE IF NOT EXISTS `drafts` (`thread_id` INTEGER NOT NULL PRIMARY KEY, `body` TEXT NOT NULL, `date` INTEGER NOT NULL)")
                }
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.apply {
                    execSQL("ALTER TABLE conversations ADD COLUMN unread_count INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `message_category_cache` (" +
                        "`thread_id` INTEGER NOT NULL, " +
                        "`category` INTEGER NOT NULL, " +
                        "`is_blocked` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`thread_id`)" +
                        ")"
                )
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `message_reactions` (" +
                        "`message_id` INTEGER NOT NULL, " +
                        "`thread_id` INTEGER NOT NULL, " +
                        "`sender` TEXT NOT NULL, " +
                        "`emoji` TEXT NOT NULL, " +
                        "`is_mine` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`message_id`, `sender`)" +
                        ")"
                )
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_messages_thread_id_date` " +
                        "ON `messages` (`thread_id`, `date`)"
                )
            }
        }

        /** Texts and MMS are numbered separately, so a message is only identified by its id together with is_mms. */
        internal fun createMigration13To14(context: Context) = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = "`id`, `body`, `type`, `status`, `participants`, `date`, `read`, `thread_id`, `is_mms`, " +
                    "`attachment`, `sender_phone_number`, `sender_name`, `sender_photo_uri`, `subscription_id`, `is_scheduled`"
                db.apply {
                    // An entry did not say whether it meant the text or the MMS with that id. Entries that do not
                    // fit a stored message are dropped: a deleted message that comes back does less harm than
                    // another one that disappears.
                    execSQL(
                        "CREATE TABLE `recycle_bin_messages_new` (`id` INTEGER NOT NULL, `is_mms` INTEGER NOT NULL, " +
                            "`deleted_ts` INTEGER NOT NULL, PRIMARY KEY(`id`, `is_mms`))"
                    )
                    execSQL(
                        "INSERT INTO `recycle_bin_messages_new` (`id`, `is_mms`, `deleted_ts`) " +
                            "SELECT r.`id`, m.`is_mms`, r.`deleted_ts` FROM `recycle_bin_messages` r " +
                            "INNER JOIN `messages` m ON m.`id` = r.`id` " +
                            "WHERE m.`id` < 0 OR m.`date` <= r.`deleted_ts` / 1000"
                    )
                    // When an MMS had been deleted, opening the conversation of the text with that id replaced the stored MMS.
                    val textIds = ArrayList<Long>()
                    query("SELECT `id` FROM `recycle_bin_messages_new` WHERE `is_mms` = 0 AND `id` > 0").use { cursor ->
                        while (cursor.moveToNext()) {
                            textIds.add(cursor.getLong(0))
                        }
                    }
                    findMmsIds(context, textIds).forEach {
                        execSQL("DELETE FROM `recycle_bin_messages_new` WHERE `is_mms` = 0 AND `id` = $it")
                    }
                    execSQL("DROP TABLE `recycle_bin_messages`")
                    execSQL("ALTER TABLE `recycle_bin_messages_new` RENAME TO `recycle_bin_messages`")

                    execSQL(
                        "CREATE TABLE `messages_new` (`id` INTEGER NOT NULL, `body` TEXT NOT NULL, " +
                            "`type` INTEGER NOT NULL, `status` INTEGER NOT NULL, `participants` TEXT NOT NULL, " +
                            "`date` INTEGER NOT NULL, `read` INTEGER NOT NULL, `thread_id` INTEGER NOT NULL, " +
                            "`is_mms` INTEGER NOT NULL, `attachment` TEXT, `sender_phone_number` TEXT NOT NULL, " +
                            "`sender_name` TEXT NOT NULL, `sender_photo_uri` TEXT NOT NULL, " +
                            "`subscription_id` INTEGER NOT NULL, `is_scheduled` INTEGER NOT NULL, " +
                            "PRIMARY KEY(`id`, `is_mms`))"
                    )
                    execSQL("INSERT INTO `messages_new` ($columns) SELECT $columns FROM `messages`")
                    execSQL("DROP TABLE `messages`")
                    execSQL("ALTER TABLE `messages_new` RENAME TO `messages`")
                    execSQL("CREATE INDEX IF NOT EXISTS `index_messages_thread_id_date` ON `messages` (`thread_id`, `date`)")
                }
            }
        }

        /** @return those of the [ids] that an MMS in Android's message list has */
        private fun findMmsIds(context: Context, ids: List<Long>): List<Long> {
            return try {
                ids.chunked(MAX_IDS_PER_QUERY).flatMap { chunk ->
                    val selection = "${Telephony.Mms._ID} IN (${chunk.joinToString()})"
                    context.contentResolver.query(
                        Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms._ID), selection, null, null
                    )?.use { cursor ->
                        List(cursor.count) {
                            cursor.moveToNext()
                            cursor.getLong(0)
                        }
                    }.orEmpty()
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        private const val MAX_IDS_PER_QUERY = 500
    }
}
