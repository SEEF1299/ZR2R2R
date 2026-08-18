package com.yourorg.aiagent.data

import androidx.room.*

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "tool_log")
data class ToolLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val toolName: String,
    val argsJson: String,
    val approved: Boolean,
    val result: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface MessageDao {
    @Insert suspend fun insert(m: MessageEntity): Long
    @Query("SELECT * FROM messages ORDER BY id ASC")
    suspend fun all(): List<MessageEntity>
    @Query("SELECT * FROM messages ORDER BY id DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<MessageEntity>
    @Query("DELETE FROM messages") suspend fun clear()
}

@Dao
interface NoteDao {
    @Insert suspend fun insert(n: NoteEntity): Long
    @Query("SELECT * FROM notes WHERE title LIKE :q OR content LIKE :q")
    suspend fun search(q: String): List<NoteEntity>
    @Query("SELECT * FROM notes ORDER BY id DESC") suspend fun all(): List<NoteEntity>
}

@Dao
interface ToolLogDao {
    @Insert suspend fun insert(t: ToolLogEntity): Long
    @Query("SELECT * FROM tool_log ORDER BY id DESC LIMIT 50") suspend fun recent(): List<ToolLogEntity>
}

@Database(entities = [MessageEntity::class, NoteEntity::class, ToolLogEntity::class], version = 1)
abstract class AgentDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
    abstract fun noteDao(): NoteDao
    abstract fun toolLogDao(): ToolLogDao

    companion object {
        @Volatile private var INSTANCE: AgentDatabase? = null
        fun get(context: android.content.Context): AgentDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: androidx.room.Room.databaseBuilder(
                    context.applicationContext, AgentDatabase::class.java, "agent.db"
                ).build().also { INSTANCE = it }
            }
    }
}
