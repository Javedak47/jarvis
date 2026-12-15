package com.jarvis.assistant.memory

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Private, on-device conversation archive. This database is intentionally separate from MemoryStore:
 * each helper owns its own file and schema version. No transcript is sent to a provider by this class.
 */
class ChatStore private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    data class Conversation(
        val id: Long,
        val title: String,
        val updatedAt: Long,
        val preview: String,
        val messageCount: Int,
    )

    data class Message(
        val id: Long,
        val conversationId: Long,
        val role: String,
        val text: String,
        val createdAt: Long,
    )

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE conversations (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                conversation_id INTEGER NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
                role TEXT NOT NULL CHECK(role IN ('user','assistant')),
                body TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX messages_by_conversation ON messages(conversation_id, id)")
        db.execSQL("CREATE INDEX conversations_recent ON conversations(updated_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future schema changes must be additive; never discard user transcripts during upgrades.
    }

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    @Synchronized
    fun createConversation(title: String = "New chat"): Long {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("title", cleanTitle(title))
            put("created_at", now)
            put("updated_at", now)
        }
        return writableDatabase.insertOrThrow("conversations", null, values).also(::setActiveConversation)
    }

    @Synchronized
    fun activeConversationId(): Long {
        val saved = state.getLong(KEY_ACTIVE, -1L)
        if (saved > 0 && conversationExists(saved)) return saved
        return conversations().firstOrNull()?.id ?: createConversation("Jarvis")
    }

    @Synchronized
    fun setActiveConversation(id: Long): Boolean {
        if (!conversationExists(id)) return false
        state.edit().putLong(KEY_ACTIVE, id).apply()
        return true
    }

    @Synchronized
    fun addExchange(conversationId: Long, userText: String, assistantText: String) {
        if (userText.isBlank() || assistantText.isBlank() || !conversationExists(conversationId)) return
        val now = System.currentTimeMillis()
        writableDatabase.beginTransaction()
        try {
            insertMessage(conversationId, "user", userText, now)
            insertMessage(conversationId, "assistant", assistantText, now + 1)
            val currentTitle = writableDatabase.rawQuery(
                "SELECT title FROM conversations WHERE id = ?", arrayOf(conversationId.toString())
            ).use { if (it.moveToFirst()) it.getString(0) else "New chat" }
            val title = if (currentTitle == "New chat" || currentTitle == "Jarvis") cleanTitle(userText) else currentTitle
            val values = ContentValues().apply { put("title", title); put("updated_at", now + 1) }
            writableDatabase.update("conversations", values, "id = ?", arrayOf(conversationId.toString()))
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    @Synchronized
    fun recentExchanges(conversationId: Long, limit: Int = 6): List<Pair<String, String>> {
        if (!conversationExists(conversationId)) return emptyList()
        val messages = readableDatabase.rawQuery(
            "SELECT role, body FROM messages WHERE conversation_id = ? ORDER BY id DESC LIMIT ?",
            arrayOf(conversationId.toString(), (limit.coerceIn(1, 20) * 2).toString())
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(c.getString(0) to c.getString(1))
            }
        }.asReversed()
        val exchanges = ArrayList<Pair<String, String>>()
        var pendingUser: String? = null
        messages.forEach { (role, body) ->
            if (role == "user") pendingUser = body
            else if (role == "assistant" && pendingUser != null) {
                exchanges += pendingUser!! to body
                pendingUser = null
            }
        }
        return exchanges.takeLast(limit.coerceIn(1, 20))
    }

    @Synchronized
    fun conversations(): List<Conversation> = readableDatabase.rawQuery(
        """SELECT c.id, c.title, c.updated_at,
            COALESCE((SELECT body FROM messages WHERE conversation_id = c.id ORDER BY id DESC LIMIT 1),''),
            (SELECT COUNT(*) FROM messages WHERE conversation_id = c.id)
            FROM conversations c ORDER BY c.updated_at DESC, c.id DESC""".trimIndent(), null
    ).use { c ->
        buildList {
            while (c.moveToNext()) add(Conversation(c.getLong(0), c.getString(1), c.getLong(2), c.getString(3), c.getInt(4)))
        }
    }

    @Synchronized
    fun messages(conversationId: Long): List<Message> = readableDatabase.rawQuery(
        "SELECT id, conversation_id, role, body, created_at FROM messages WHERE conversation_id = ? ORDER BY id",
        arrayOf(conversationId.toString())
    ).use { c ->
        buildList {
            while (c.moveToNext()) add(Message(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getLong(4)))
        }
    }

    @Synchronized
    fun deleteConversation(id: Long): Boolean {
        if (!conversationExists(id)) return false
        writableDatabase.delete("conversations", "id = ?", arrayOf(id.toString()))
        if (state.getLong(KEY_ACTIVE, -1L) == id) {
            val next = conversations().firstOrNull()?.id
            if (next != null) setActiveConversation(next)
            else createConversation("Jarvis")
        }
        return true
    }

    /** Searches every conversation using a parameterized, case-insensitive substring query. */
    @Synchronized
    fun searchMessages(keyword: String, limit: Int = 200): List<Message> {
        val query = keyword.trim()
        if (query.isEmpty()) return emptyList()
        return readableDatabase.rawQuery(
            """SELECT m.id, m.conversation_id, m.role, m.body, m.created_at
               FROM messages m JOIN conversations c ON c.id = m.conversation_id
               WHERE m.body LIKE ? ESCAPE '\\'
               ORDER BY c.updated_at DESC, m.id DESC LIMIT ?""".trimIndent(),
            arrayOf("%" + query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%",
                limit.coerceIn(1, 1000).toString())
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(Message(
                    cursor.getLong(0), cursor.getLong(1), cursor.getString(2),
                    cursor.getString(3), cursor.getLong(4)
                ))
            }
        }
    }

    /** Plain-text export stays on-device until the caller explicitly shares or copies it. */
    @Synchronized
    fun exportConversation(conversationId: Long): String? {
        val conversation = conversations().firstOrNull { it.id == conversationId } ?: return null
        val transcript = messages(conversationId).joinToString("\n\n") { message ->
            (if (message.role == "user") "You" else "Jarvis") + ":\n" + message.text
        }
        return buildString {
            append(conversation.title).append('\n')
            append("=".repeat(conversation.title.length.coerceAtLeast(1))).append("\n\n")
            append(transcript)
        }
    }

    /** Removes every conversation and transcript in one transaction, then starts a clean Jarvis chat. */
    @Synchronized
    fun deleteAllConversations(): Int {
        val count = readableDatabase.rawQuery("SELECT COUNT(*) FROM conversations", null).use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete("messages", null, null)
            writableDatabase.delete("conversations", null, null)
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
        state.edit().remove(KEY_ACTIVE).commit()
        createConversation("Jarvis")
        return count
    }

    private fun insertMessage(conversationId: Long, role: String, text: String, time: Long) {
        val values = ContentValues().apply {
            put("conversation_id", conversationId)
            put("role", role)
            put("body", text.take(MAX_MESSAGE_CHARS))
            put("created_at", time)
        }
        writableDatabase.insertOrThrow("messages", null, values)
    }

    private fun conversationExists(id: Long): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM conversations WHERE id = ? LIMIT 1", arrayOf(id.toString())).use { it.moveToFirst() }

    private val state get() = contextPrefs
    private val contextPrefs get() = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val appContext = context.applicationContext

    private fun cleanTitle(text: String): String {
        val oneLine = text.replace(Regex("\\s+"), " ").trim()
        return oneLine.take(MAX_TITLE_CHARS).ifBlank { "New chat" }
    }

    companion object {
        const val DATABASE_NAME = "jarvis_chats.db"
        private const val DATABASE_VERSION = 1
        private const val PREFS = "jarvis_chat_state"
        private const val KEY_ACTIVE = "active_conversation_id"
        private const val MAX_TITLE_CHARS = 48
        private const val MAX_MESSAGE_CHARS = 12_000

        @Volatile private var instance: ChatStore? = null
        fun get(context: Context): ChatStore =
            instance ?: synchronized(this) { instance ?: ChatStore(context).also { instance = it } }
    }
}
