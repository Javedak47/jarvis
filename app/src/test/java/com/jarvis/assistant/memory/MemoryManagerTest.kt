package com.jarvis.assistant.memory

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MemoryManagerTest {

    private lateinit var memory: MemoryManager

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        memory = MemoryManager.get(context)
        memory.clearAll()
    }

    @Test
    fun learningAndConversationMemoryUseDifferentDatabaseFiles() {
        assertNotEquals(JarvisDatabaseHelper.DATABASE_NAME, MemoryStore.DATABASE_NAME)
    }


    @Test
    fun bothPrivateMemoryDatabasesHaveConversationOwnershipColumns() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val learningDb = JarvisDatabaseHelper(context).writableDatabase
        val learningColumns = learningDb.rawQuery("PRAGMA table_info(memories)", null).use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
        }
        assertTrue(learningColumns.contains("conversation_id"))

        val memoryDb = MemoryStore.get(context).writableDatabase
        fun columns(table: String): Set<String> =
            memoryDb.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
            }
        assertTrue(columns("fact").contains("conversation_id"))
        assertTrue(columns("task").contains("conversation_id"))
    }

    @Test
    fun migratesLegacyLearnedMemoriesAsUnscopedRows() {
        android.database.sqlite.SQLiteDatabase.create(null).use { db ->
            db.execSQL("CREATE TABLE memories(id INTEGER PRIMARY KEY, category TEXT NOT NULL, key_text TEXT NOT NULL, value_text TEXT NOT NULL, confidence REAL DEFAULT 1.0, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
            db.execSQL("INSERT INTO memories VALUES (1, 'fact', 'old_key', 'old_value', 1.0, 10, 11)")
            JarvisDatabaseHelper(ApplicationProvider.getApplicationContext()).onUpgrade(db, 1, 2)
            db.rawQuery("SELECT key_text, value_text, conversation_id FROM memories WHERE id = 1", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("old_key", it.getString(0))
                assertEquals("old_value", it.getString(1))
                assertNull(it.getString(2))
            }
        }
    }

    @Test
    fun savesAndResolvesAliases() {
        memory.saveAlias("yt", "YouTube")
        memory.saveAlias("insta", "Instagram")

        assertEquals("YouTube", memory.resolveAppAlias("yt"))
        assertEquals("Instagram", memory.resolveAppAlias("insta"))
        assertEquals("Chrome", memory.resolveAppAlias("Chrome"))
    }

    @Test
    fun savesAndRetrievesPreferences() {
        memory.savePreference("brevity", "prefers concise bullet answers")
        memory.saveFact("car", "Tesla Model 3")

        val all = memory.getAllMemories()
        assertEquals(2, all.size)

        // Legacy rows have no conversation owner. They remain manageable but must
        // not be injected into any model prompt until scoped-memory migration exists.
        assertTrue(memory.getPromptContext().isEmpty())
        assertEquals(2, memory.getAllMemories().size)
    }

    @Test
    fun learnedMemoriesAreIsolatedAndForgetIsConversationScoped() {
        memory.saveFactForConversation("project", "Falcon", "chat-alpha")
        memory.saveFactForConversation("project", "Falcon", "chat-beta")
        memory.savePreferenceForConversation("reply_style", "concise", "chat-alpha")
        memory.saveFactForConversation("invalid", "must not save", "  ")
        assertEquals(2, memory.getAllMemoriesForConversation("chat-alpha").size)
        assertEquals(1, memory.getAllMemoriesForConversation("chat-beta").size)
        assertTrue(memory.getAllMemoriesForConversation("chat-alpha").none { it.value == "must not save" })
        val alpha = memory.getAllMemoriesForConversation("chat-alpha").first { it.key == "project" }
        assertTrue(!memory.deleteMemoryForConversation(alpha.id, "chat-beta"))
        assertEquals(1, memory.forgetForConversation("Falcon", "chat-alpha"))
        assertTrue(memory.getAllMemoriesForConversation("chat-alpha").none { it.value == "Falcon" })
        assertEquals(1, memory.getAllMemoriesForConversation("chat-beta").size)
    }

    @Test
    fun savesAndRetrievesCorrections() {
        memory.saveCorrection("launch yt", "open YouTube")
        val action = memory.findCorrection("launch yt")
        assertEquals("open YouTube", action)
    }
}
