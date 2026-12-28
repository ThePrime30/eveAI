package com.eveai.app.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "conversations")
data class Conversation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val provider: String,
    val model: String,
    val systemPrompt: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "messages", indices = [Index("convId")])
data class Message(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val convId: Long,
    val role: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC") fun conversations(): Flow<List<Conversation>>
    @Query("SELECT * FROM conversations WHERE id = :id") suspend fun conversation(id: Long): Conversation?
    @Query("SELECT * FROM messages WHERE convId = :id ORDER BY id") fun messages(id: Long): Flow<List<Message>>
    @Query("SELECT * FROM messages WHERE convId = :id ORDER BY id") suspend fun messagesNow(id: Long): List<Message>
    @Insert suspend fun insertConversation(c: Conversation): Long
    @Insert suspend fun insertMessage(m: Message): Long
    @Update suspend fun updateConversation(c: Conversation)
    @Query("UPDATE conversations SET title = :title WHERE id = :id") suspend fun rename(id: Long, title: String)
    @Query("UPDATE conversations SET updatedAt = :t WHERE id = :id") suspend fun touch(id: Long, t: Long = System.currentTimeMillis())
    @Query("DELETE FROM messages WHERE convId = :id") suspend fun deleteMessages(id: Long)
    @Query("DELETE FROM conversations WHERE id = :id") suspend fun deleteConversationRow(id: Long)
    @Transaction suspend fun deleteConversation(id: Long) { deleteMessages(id); deleteConversationRow(id) }
}

@Database(entities = [Conversation::class, Message::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): ChatDao
    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(ctx: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "eveai.db").build().also { inst = it }
        }
    }
}
