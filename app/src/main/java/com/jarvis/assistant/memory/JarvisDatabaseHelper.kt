package com.jarvis.assistant.memory

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * SQLite database helper for persistent JARVIS learned preferences,
 * app aliases, and command corrections.
 *
 * Keep this database separate from MemoryStore: both helpers have independent
 * schemas and version numbers, so sharing one SQLite file causes upgrade and
 * downgrade conflicts when both features are opened in the same process.
 */
class JarvisDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS memories (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                category TEXT NOT NULL,
                key_text TEXT NOT NULL,
                value_text TEXT NOT NULL,
                conversation_id TEXT,
                confidence REAL DEFAULT 1.0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            );
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS aliases (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                trigger_phrase TEXT UNIQUE NOT NULL,
                target_name TEXT NOT NULL,
                alias_type TEXT NOT NULL DEFAULT 'app',
                created_at INTEGER NOT NULL
            );
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS command_corrections (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                original_phrase TEXT UNIQUE NOT NULL,
                corrected_action TEXT NOT NULL,
                usage_count INTEGER DEFAULT 1,
                updated_at INTEGER NOT NULL
            );
            """.trimIndent()
        )

        // Prepopulate standard Indian English / common aliases.
        db.execSQL("INSERT OR IGNORE INTO aliases (trigger_phrase, target_name, alias_type, created_at) VALUES ('yt', 'YouTube', 'app', ${System.currentTimeMillis()});")
        db.execSQL("INSERT OR IGNORE INTO aliases (trigger_phrase, target_name, alias_type, created_at) VALUES ('insta', 'Instagram', 'app', ${System.currentTimeMillis()});")
        db.execSQL("INSERT OR IGNORE INTO aliases (trigger_phrase, target_name, alias_type, created_at) VALUES ('fb', 'Facebook', 'app', ${System.currentTimeMillis()});")
        db.execSQL("INSERT OR IGNORE INTO aliases (trigger_phrase, target_name, alias_type, created_at) VALUES ('wp', 'WhatsApp', 'app', ${System.currentTimeMillis()});")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // Existing learned facts/preferences remain unscoped and are never auto-shared.
            db.execSQL("ALTER TABLE memories ADD COLUMN conversation_id TEXT")
            db.execSQL("CREATE INDEX IF NOT EXISTS memories_conversation_updated ON memories(conversation_id, updated_at DESC)")
        }
    }

    companion object {
        const val DATABASE_NAME = "jarvis_learning.db"
        const val DATABASE_VERSION = 2
    }
}
