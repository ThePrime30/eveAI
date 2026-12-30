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
    /** JSON list of the web sources an answer cites (eveAI version 2); null for older messages. */
    val sources: String? = null,
    /** Small JPEG thumbnail (Base64) of a photo the user sent (version 3); the full photo is never kept. */
    val image: String? = null,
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
    @Query("DELETE FROM messages") suspend fun deleteAllMessages()
    @Query("DELETE FROM conversations") suspend fun deleteAllConversations()
    @Transaction suspend fun deleteAll() { deleteAllMessages(); deleteAllConversations() }
}

/** Version 2 (eveAI version 2) adds the nullable `sources` column; chats from v1.x are kept. */
val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN sources TEXT")
    }
}

/** Version 3 adds the nullable `image` column (photo thumbnail). */
val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN image TEXT")
    }
}

@Database(entities = [Conversation::class, Message::class], version = 3, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): ChatDao
    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(ctx: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "eveai.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { inst = it }
        }
    }
}
