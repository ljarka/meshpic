package com.github.ljarka.meshpic.core.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** [senderId] and [packetId] are null for the owner's own messages, which are never duplicates. */
@Entity(
    tableName = "message",
    indices = [Index("channelId"), Index("senderId", "packetId", unique = true)],
)
internal data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val key: Long = 0,
    // Named before direct messages existed; kept to avoid rewriting the table.
    @ColumnInfo(name = "channelId") val conversationId: String,
    val senderId: String?,
    val senderName: String?,
    val packetId: Int?,
    val text: String,
    val timeEpochSeconds: Long,
    val status: String,
)

@Entity(tableName = "conversation")
internal data class ConversationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isDirect: Boolean,
    val isPrivate: Boolean,
    val isNearby: Boolean,
    val slot: Int,
    @ColumnInfo(defaultValue = "0") val lastReadKey: Long = 0,
)

internal data class ConversationRow(
    @Embedded val conversation: ConversationEntity,
    @Embedded(prefix = "m_") val last: MessageEntity?,
    val unread: Int,
)

@Dao
internal interface MessageDao {
    /** Newest first, in the order they reached the phone. */
    @Query("SELECT * FROM message WHERE channelId = :conversationId ORDER BY `key` DESC LIMIT :limit")
    fun newest(conversationId: String, limit: Int): Flow<List<MessageEntity>>

    @Query(
        """
        SELECT c.*,
            m.`key` AS m_key, m.channelId AS m_channelId, m.senderId AS m_senderId, m.senderName AS m_senderName,
            m.packetId AS m_packetId, m.text AS m_text, m.timeEpochSeconds AS m_timeEpochSeconds, m.status AS m_status,
            (SELECT COUNT(*) FROM message u
                WHERE u.channelId = c.id AND u.`key` > c.lastReadKey AND u.senderId IS NOT NULL) AS unread
        FROM conversation c
        LEFT JOIN message m ON m.`key` = (SELECT MAX(`key`) FROM message WHERE channelId = c.id)
        ORDER BY m.`key` IS NULL, m.`key` DESC, c.slot
        """,
    )
    fun conversations(): Flow<List<ConversationRow>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: MessageEntity): Long

    @Query("UPDATE message SET status = :status WHERE `key` = :key")
    suspend fun setStatus(key: Long, status: String)

    @Query("UPDATE message SET status = :to WHERE status = :from")
    suspend fun replaceStatus(from: String, to: String)

    @Query(
        "UPDATE conversation SET lastReadKey = " +
            "(SELECT COALESCE(MAX(`key`), 0) FROM message WHERE channelId = :id) WHERE id = :id",
    )
    suspend fun markRead(id: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(conversation: ConversationEntity): Long

    @Query(
        "UPDATE conversation SET name = :name, isPrivate = :isPrivate, isNearby = :isNearby, slot = :slot WHERE id = :id",
    )
    suspend fun update(id: String, name: String, isPrivate: Boolean, isNearby: Boolean, slot: Int)

    @Query(
        "DELETE FROM conversation WHERE isDirect = 0 AND id NOT IN (:present) " +
            "AND NOT EXISTS (SELECT 1 FROM message WHERE channelId = conversation.id)",
    )
    suspend fun deleteEmptyChannelsExcept(present: List<String>)

    @Transaction
    suspend fun save(conversation: ConversationEntity) {
        if (insert(conversation) == -1L) {
            with(conversation) { update(id, name, isPrivate, isNearby, slot) }
        }
    }

    @Transaction
    suspend fun saveChannels(channels: List<ConversationEntity>) {
        deleteEmptyChannelsExcept(channels.map { it.id })
        channels.forEach { save(it) }
    }
}

@Database(entities = [MessageEntity::class, ConversationEntity::class], version = 2)
internal abstract class MeshpicDatabase : RoomDatabase() {
    abstract fun messages(): MessageDao
}

/** Conversations get their own table, so they are listed without a radio too. */
internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `conversation` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                "`isDirect` INTEGER NOT NULL, `isPrivate` INTEGER NOT NULL, `isNearby` INTEGER NOT NULL, " +
                "`slot` INTEGER NOT NULL, `lastReadKey` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))",
        )
    }
}
