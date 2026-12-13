package org.fossify.messages.models

import androidx.room.ColumnInfo
import androidx.room.Entity

@Entity(
    tableName = "recycle_bin_messages",
    primaryKeys = ["id", "is_mms"]
)
data class RecycleBinMessage(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "is_mms") val isMMS: Boolean,
    @ColumnInfo(name = "deleted_ts") var deletedTS: Long
)
