package com.github.ljarka.meshpic.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** [senderId] and [packetId] are null for the owner's own messages, which are never duplicates. */
@Entity(
    tableName = "message",
    indices = [Index("channelId"), Index("senderId", "packetId", unique = true)],
)
internal data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val key: Long = 0,
    val channelId: String,
    val senderId: String?,
    val senderName: String?,
    val packetId: Int?,
    val text: String,
    val timeEpochSeconds: Long,
    val status: String,
)

@Dao
internal interface MessageDao {
    /** Newest first, in the order they reached the phone. */
    @Query("SELECT * FROM message WHERE channelId = :channelId ORDER BY `key` DESC LIMIT :limit")
    fun newest(channelId: String, limit: Int): Flow<List<MessageEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: MessageEntity): Long

    @Query("UPDATE message SET status = :status WHERE `key` = :key")
    suspend fun setStatus(key: Long, status: String)

    @Query("UPDATE message SET status = :to WHERE status = :from")
    suspend fun replaceStatus(from: String, to: String)
}

@Database(entities = [MessageEntity::class], version = 1)
internal abstract class MeshpicDatabase : RoomDatabase() {
    abstract fun messages(): MessageDao
}
