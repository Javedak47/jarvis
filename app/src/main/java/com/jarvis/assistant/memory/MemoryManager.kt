package com.jarvis.assistant.memory

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.util.Log

data class MemoryItem(
    val id: Long,
    val category: String,
    val key: String,
    val value: String,
    val confidence: Float,
    val createdAt: Long,
    val updatedAt: Long,
    val conversationId: String? = null
)

data class AliasItem(
    val id: Long,
    val trigger: String,
    val target: String,
    val type: String
)

data class CorrectionItem(
    val id: Long,
    val phrase: String,
    val action: String,
    val usageCount: Int
)

/**
 * Manages persistent local memories, user preferences, aliases, and learned corrections
 * without requiring model weight modifications or network connectivity.
 */
class MemoryManager(context: Context) {

    private val helper = JarvisDatabaseHelper(context.applicationContext)

    // In-memory cache for ultra-fast lookup (<1ms) on the voice execution path
    @Volatile private var cachedAliases = mutableMapOf<String, String>()
    @Volatile private var cachedCorrections = mutableMapOf<String, String>()

    init {
        refreshCache()
    }

    private fun refreshCache() {
        try {
            val aliases = mutableMapOf<String, String>()
            val corrections = mutableMapOf<String, String>()
            val db = helper.readableDatabase

            db.rawQuery("SELECT trigger_phrase, target_name FROM aliases", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val trigger = cursor.getString(0).lowercase().trim()
                    val target = cursor.getString(1).trim()
                    aliases[trigger] = target
                }
            }

            db.rawQuery("SELECT original_phrase, corrected_action FROM command_corrections", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val orig = cursor.getString(0).lowercase().trim()
                    val action = cursor.getString(1).trim()
                    corrections[orig] = action
                }
            }

            cachedAliases = aliases
            cachedCorrections = corrections
        } catch (e: Exception) {
            Log.e(TAG, "failed to refresh memory cache", e)
        }
    }

    fun savePreference(key: String, value: String) = saveItem("preference", key.trim(), value.trim(), null)
    fun saveFact(key: String, value: String) = saveItem("fact", key.trim(), value.trim(), null)

    fun savePreferenceForConversation(key: String, value: String, conversationId: String) {
        validConversationId(conversationId)?.let { saveItem("preference", key.trim(), value.trim(), it) }
    }

    fun saveFactForConversation(key: String, value: String, conversationId: String) {
        validConversationId(conversationId)?.let { saveItem("fact", key.trim(), value.trim(), it) }
    }

    private fun saveItem(category: String, key: String, value: String, conversationId: String?) {
        if (key.isBlank() || value.isBlank()) return
        try {
            val db = helper.writableDatabase
            val now = System.currentTimeMillis()
            val cv = ContentValues().apply {
                put("category", category); put("key_text", key); put("value_text", value)
                put("confidence", 1.0f); put("updated_at", now)
                if (conversationId != null) put("conversation_id", conversationId)
            }
            val where = if (conversationId == null) "category = ? AND LOWER(key_text) = ? AND conversation_id IS NULL"
                else "category = ? AND LOWER(key_text) = ? AND conversation_id = ?"
            val args = if (conversationId == null) arrayOf(category, key.lowercase())
                else arrayOf(category, key.lowercase(), conversationId)
            if (db.update("memories", cv, where, args) == 0) {
                cv.put("created_at", now)
                db.insert("memories", null, cv)
            }
        } catch (e: Exception) { Log.e(TAG, "saveItem failed", e) }
    }

    fun saveAlias(trigger: String, target: String, type: String = "app") {
        try {
            val cleanTrigger = trigger.lowercase().trim()
            val cleanTarget = target.trim()
            val db = helper.writableDatabase
            val cv = ContentValues().apply {
                put("trigger_phrase", cleanTrigger)
                put("target_name", cleanTarget)
                put("alias_type", type)
                put("created_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict("aliases", null, cv, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
            cachedAliases[cleanTrigger] = cleanTarget
        } catch (e: Exception) {
            Log.e(TAG, "saveAlias failed", e)
        }
    }

    fun saveCorrection(phrase: String, action: String) {
        try {
            val cleanPhrase = phrase.lowercase().trim()
            val cleanAction = action.trim()
            val db = helper.writableDatabase
            val now = System.currentTimeMillis()

            db.rawQuery("SELECT id, usage_count FROM command_corrections WHERE original_phrase = ?", arrayOf(cleanPhrase)).use { cursor ->
                if (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val count = cursor.getInt(1) + 1
                    val cv = ContentValues().apply {
                        put("corrected_action", cleanAction)
                        put("usage_count", count)
                        put("updated_at", now)
                    }
                    db.update("command_corrections", cv, "id = ?", arrayOf(id.toString()))
                } else {
                    val cv = ContentValues().apply {
                        put("original_phrase", cleanPhrase)
                        put("corrected_action", cleanAction)
                        put("usage_count", 1)
                        put("updated_at", now)
                    }
                    db.insert("command_corrections", null, cv)
                }
            }
            cachedCorrections[cleanPhrase] = cleanAction
        } catch (e: Exception) {
            Log.e(TAG, "saveCorrection failed", e)
        }
    }

    fun findAlias(trigger: String): String? {
        val q = trigger.lowercase().trim()
        return cachedAliases[q]
    }

    fun resolveAppAlias(name: String): String {
        val q = name.lowercase().trim()
        return cachedAliases[q] ?: name
    }

    fun findCorrection(phrase: String): String? {
        val q = phrase.lowercase().trim()
        return cachedCorrections[q]
    }

    fun getAllMemories(): List<MemoryItem> = queryMemories(null, null)

    fun getAllMemoriesForConversation(conversationId: String): List<MemoryItem> {
        val scope = validConversationId(conversationId) ?: return emptyList()
        return queryMemories("conversation_id = ?", arrayOf(scope))
    }

    private fun queryMemories(selection: String?, args: Array<String>?): List<MemoryItem> {
        val list = mutableListOf<MemoryItem>()
        try {
            val sql = "SELECT id, category, key_text, value_text, confidence, created_at, updated_at, conversation_id FROM memories" +
                (selection?.let { " WHERE $it" } ?: "") + " ORDER BY updated_at DESC"
            helper.readableDatabase.rawQuery(sql, args).use { cursor ->
                while (cursor.moveToNext()) list += MemoryItem(
                    id = cursor.getLong(0), category = cursor.getString(1), key = cursor.getString(2),
                    value = cursor.getString(3), confidence = cursor.getFloat(4), createdAt = cursor.getLong(5),
                    updatedAt = cursor.getLong(6), conversationId = cursor.getString(7)
                )
            }
        } catch (e: Exception) { Log.e(TAG, "queryMemories failed", e) }
        return list
    }

    fun getAllAliases(): List<AliasItem> {
        val list = mutableListOf<AliasItem>()
        try {
            val db = helper.readableDatabase
            db.rawQuery("SELECT id, trigger_phrase, target_name, alias_type FROM aliases ORDER BY trigger_phrase ASC", null).use { cursor ->
                while (cursor.moveToNext()) {
                    list += AliasItem(
                        id = cursor.getLong(0),
                        trigger = cursor.getString(1),
                        target = cursor.getString(2),
                        type = cursor.getString(3)
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "getAllAliases failed", e)
        }
        return list
    }



    fun getAllCorrections(): List<CorrectionItem> {
        val list = mutableListOf<CorrectionItem>()
        try {
            helper.readableDatabase.rawQuery(
                "SELECT id, original_phrase, corrected_action, usage_count FROM command_corrections ORDER BY updated_at DESC", null
            ).use { cursor ->
                while (cursor.moveToNext()) list += CorrectionItem(
                    id = cursor.getLong(0), phrase = cursor.getString(1),
                    action = cursor.getString(2), usageCount = cursor.getInt(3)
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "getAllCorrections failed", e)
        }
        return list
    }

    fun deleteMemory(id: Long): Boolean = try {
        helper.writableDatabase.delete("memories", "id = ?", arrayOf(id.toString())) > 0
    } catch (e: Exception) { false }

    fun deleteMemoryForConversation(id: Long, conversationId: String): Boolean {
        val scope = validConversationId(conversationId) ?: return false
        return try { helper.writableDatabase.delete("memories", "id = ? AND conversation_id = ?", arrayOf(id.toString(), scope)) > 0 }
        catch (e: Exception) { false }
    }

    fun forgetForConversation(query: String, conversationId: String): Int {
        val scope = validConversationId(conversationId) ?: return 0
        val clean = query.trim().lowercase()
        if (clean.length < 3) return 0
        return try {
            helper.writableDatabase.delete("memories",
                "conversation_id = ? AND (lower(key_text) LIKE ? OR lower(value_text) LIKE ?)",
                arrayOf(scope, "%$clean%", "%$clean%"))
        } catch (e: Exception) { 0 }
    }

    fun deleteAlias(trigger: String): Boolean {
        return try {
            val q = trigger.lowercase().trim()
            cachedAliases.remove(q)
            helper.writableDatabase.delete("aliases", "LOWER(trigger_phrase) = ?", arrayOf(q)) > 0
        } catch (e: Exception) {
            false
        }
    }

    fun clearAll() {
        try {
            val db = helper.writableDatabase
            db.execSQL("DELETE FROM memories")
            db.execSQL("DELETE FROM aliases")
            db.execSQL("DELETE FROM command_corrections")
            cachedAliases.clear()
            cachedCorrections.clear()
        } catch (e: Exception) {
            Log.e(TAG, "clearAll failed", e)
        }
    }

    /**
     * Builds a concise prompt context with stored preferences and facts
     * to inject into the LLM system prompt without overflowing the context.
     */
    /**
     * Durable memories are currently legacy/global rows with no conversation owner.
     * Never inject them into a model prompt until callers provide an explicit,
     * validated conversation scope and the database migration is complete.
     *
     * The records remain available in the Memories UI/export for user management.
     * App aliases and speech corrections continue through their separate global
     * command-vocabulary APIs and are not part of this prompt context.
     */
    fun getPromptContext(): String = ""

    fun getPromptContextForConversation(conversationId: String, toLocal: Boolean, shareWithCloud: Boolean): String {
        if (!toLocal && !shareWithCloud) return ""
        val items = getAllMemoriesForConversation(conversationId).take(10)
        if (items.isEmpty()) return ""
        return buildString {
            append("USER PREFERENCES & LEARNED FACTS:").append(10.toChar())
            items.forEach { append("- ").append(it.key).append(": ").append(it.value).append(10.toChar()) }
        }.trim()
    }

    private fun validConversationId(value: String?): String? {
        val scope = value?.trim()?.takeIf { it.isNotEmpty() && it.length <= 128 } ?: return null
        if (scope.any { it.isISOControl() }) return null
        return scope
    }

    companion object {
        private const val TAG = "MemoryManager"

        @Volatile private var instance: MemoryManager? = null

        fun get(context: Context): MemoryManager =
            instance ?: synchronized(this) {
                instance ?: MemoryManager(context.applicationContext).also { instance = it }
            }
    }
}
