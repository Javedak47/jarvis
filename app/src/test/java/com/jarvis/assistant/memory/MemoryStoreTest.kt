package com.jarvis.assistant.memory

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MemoryStoreTest {
    private lateinit var store: MemoryStore

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        store = MemoryStore.get(ctx)
        com.jarvis.assistant.Settings(ctx).rememberTasks = true
        store.clearAll()
        store.resolveSideEffectIntent()
    }

    @Test
    fun taughtAppNameIsFoundAgain() {
        assertNull(store.appAlias("yutub"))
        store.addAlias("YouTube", "com.google.android.youtube", "YouTube")
        assertEquals("com.google.android.youtube", store.appAlias("youtube"))
        // teaching the same phrase again replaces the old meaning
        store.addAlias("youtube", "com.other", "Other")
        assertEquals("com.other", store.appAlias("youtube"))
    }

    @Test
    fun notesAreSavedOnceAndFoundBySearch() {
        val id = store.addFact("My favourite colour is green", false)
        assertTrue(id > 0)
        assertEquals(id, store.addFact("my favourite colour is GREEN", false)) // same note, not duplicated
        assertEquals(1, store.all().count { it.kind == MemoryStore.Kind.FACT })
        assertEquals(listOf("My favourite colour is green"), store.search("what is my favourite colour").map { it.text })
        assertTrue(store.search("weather forecast").isEmpty())
    }

    @Test
    fun styleNotesAlwaysGoToThePrompt_otherNotesOnlyToLocalModels() {
        store.addFact("I prefer short answers", true)
        store.addFact("my wifi name is HomeNet", false)
        val local = store.promptContext("what is my wifi name", toLocal = true, shareWithCloud = false)
        assertTrue(local.contains("short answers"))
        assertTrue(local.contains("HomeNet"))
        val cloud = store.promptContext("what is my wifi name", toLocal = false, shareWithCloud = false)
        assertTrue(cloud.contains("short answers"))
        assertFalse(cloud.contains("HomeNet"))
        val sharedCloud = store.promptContext("what is my wifi name", toLocal = false, shareWithCloud = true)
        assertTrue(sharedCloud.contains("HomeNet"))
    }

    @Test
    fun conversationScopedFactsNeverCrossChatBoundaries() {
        val first = store.addFactForConversation("My project codename is Falcon", false, "chat-alpha")
        val second = store.addFactForConversation("My project codename is Falcon", false, "chat-beta")
        assertTrue(first > 0)
        assertTrue(second > 0)
        assertFalse(first == second)

        val alpha = store.promptContextForConversation(
            "what is my project codename", toLocal = true, shareWithCloud = false, conversationId = "chat-alpha"
        )
        val beta = store.promptContextForConversation(
            "what is my project codename", toLocal = true, shareWithCloud = false, conversationId = "chat-beta"
        )
        assertTrue(alpha.contains("Falcon"))
        assertTrue(beta.contains("Falcon"))
        assertTrue(store.promptContextForConversation(
            "what is my project codename", toLocal = true, shareWithCloud = false, conversationId = null
        ).isEmpty())
    }

    @Test
    fun scopedMemoryRequiresExplicitScopeAndHonorsCloudConsent() {
        assertEquals(-1L, store.addFactForConversation("Remember this private note", false, "  "))
        store.addFactForConversation("My private city is Indore", true, "chat-private")

        assertTrue(store.promptContextForConversation(
            "where do I live", toLocal = false, shareWithCloud = false, conversationId = "chat-private"
        ).isEmpty())

        val local = store.promptContextForConversation(
            "where do I live", toLocal = true, shareWithCloud = false, conversationId = "chat-private"
        )
        assertTrue(local.contains("Indore"))
        assertTrue(store.promptContextForConversation(
            "where do I live", toLocal = true, shareWithCloud = false, conversationId = "another-chat"
        ).isEmpty())
    }

    @Test
    fun scopedTaskHistoryIsIsolatedBetweenConversations() {
        store.addTaskForConversation("opened the private project dashboard", true, "chat-alpha")
        store.addTaskForConversation("opened the public maps app", true, "chat-beta")

        assertEquals(
            listOf("opened the private project dashboard"),
            store.relatedTasksForConversation("project dashboard", "chat-alpha")
        )
        assertTrue(store.relatedTasksForConversation("project dashboard", "chat-beta").isEmpty())
        assertTrue(store.relatedTasksForConversation("project dashboard", "").isEmpty())
    }

    @Test
    fun editingAndForgetting() {
        val id = store.addFact("my locker code is on the fridge", false)
        store.updateFact(id, "my locker code is in the drawer")
        assertEquals(listOf("my locker code is in the drawer"), store.search("locker code").map { it.text })
        assertEquals(1, store.forget("locker"))
        assertTrue(store.all().isEmpty())
        assertEquals(0, store.forget("locker"))
    }

    @Test
    fun forgettingAnAppNameRemovesTheAlias() {
        store.addAlias("yt", "com.google.android.youtube", "YouTube")
        assertEquals(1, store.forget("yt"))
        assertNull(store.appAlias("yt"))
    }

    @Test
    fun everythingCanBeDeleted() {
        store.addAlias("yt", "com.google.android.youtube", "YouTube")
        store.addFact("remember me", false)
        assertEquals(2, store.all().size)
        store.clearAll()
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun oldestPlainNotesAreDroppedBeyondTheLimit() {
        store.addFact("I prefer short answers", true)
        repeat(MemoryStore.MAX_FACTS + 5) { store.addFact("note number $it about topic", false) }
        val facts = store.all().filter { it.kind == MemoryStore.Kind.FACT }
        assertEquals(MemoryStore.MAX_FACTS, facts.size)
        assertTrue(facts.any { it.title == "I prefer short answers" })
    }

    @Test
    fun phraseCorrectionsAreStoredAndNeverMistakenForApps() {
        store.addPhraseCorrection("you too", "youtube")
        assertEquals(mapOf("you too" to "youtube"), store.phraseCorrections())
        assertNull(store.appAlias("you too")) // it is a text correction, not a package name
        store.addAlias("yt", "com.google.android.youtube", "YouTube")
        assertEquals(mapOf("you too" to "youtube"), store.phraseCorrections()) // app names are not corrections
        assertEquals(1, store.forget("you too"))
        assertTrue(store.phraseCorrections().isEmpty())
    }

    @Test
    fun replayPreservesOrderAndDoesNotAddStepsToModelContext() {
        val task = store.startTask("open maps", forContext = true)!!
        val second = store.startTask("increase volume", forContext = false)!!
        store.appendStep(task, "Opened Maps.")
        store.appendStep(second, "Changed volume.")
        store.appendStep(task, "Tapped the search button.")
        store.appendStep(task, "My password is sensitive.")
        store.finishTask(task, "Completed")
        store.finishTask(second, "Cancelled")
        store.appendStep(second, "Late callback")
        assertEquals(listOf("Received the command.", "Opened Maps.", "Tapped the search button.", "Completed"), store.steps(task))
        assertEquals(listOf("Received the command.", "Changed volume.", "Cancelled"), store.steps(second))
        assertTrue(store.history().first().detail.startsWith("Cancelled"))
        assertEquals(listOf("open maps"), store.relatedTasks("maps"))
        assertTrue(store.relatedTasks("volume").isEmpty())
        store.delete(MemoryStore.Kind.TASK, task)
        store.appendStep(task, "Late write")
        assertTrue(store.steps(task).isEmpty())
        store.clearHistory()
        assertTrue(store.steps(second).isEmpty())
    }

    @Test
    fun reopeningPreservesPartialStepsAndMarksAnUnfinishedTaskInterrupted() {
        val id = store.startTask("open settings", forContext = true)!!
        store.appendStep(id, "Opened Settings.")
        store.close()
        assertTrue(store.history().single().detail.startsWith("Interrupted"))
        assertEquals("Interrupted", store.steps(id).last())
        assertTrue(store.relatedTasks("settings").isEmpty())
    }

    @Test
    fun pruningAnOldTaskAlsoPrunesItsSteps() {
        val first = store.startTask("oldest request", false)!!
        store.appendStep(first, "First step.")
        repeat(MemoryStore.MAX_TASKS) { store.addTask("next request $it", true) }
        assertEquals(MemoryStore.MAX_TASKS, store.history().size)
        assertTrue(store.steps(first).isEmpty())
    }

    @Test
    fun disablingHistoryDiscardsNewCommandsAndTheirSteps() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val settings = com.jarvis.assistant.Settings(ctx)
        val history = com.jarvis.assistant.tasks.TaskHistory(ctx)
        settings.rememberTasks = false
        history.start(1, "private request", false, conversationId = "chat-test")
        history.step(1, "Private step.")
        history.finish(1, "Completed")
        settings.rememberTasks = true
        history.start(2, "next request", false, conversationId = "chat-test")
        history.finish(2, "Completed")
        val end = System.nanoTime() + 5_000_000_000L
        while (store.history().none { it.detail.startsWith("Completed") } && System.nanoTime() < end) Thread.sleep(10)
        assertEquals(listOf("next request"), store.history().map { it.title })
        assertEquals(listOf("Received the command.", "Completed"), store.steps(store.history().single().id))
    }

    @Test
    fun taskHistoryWriterKeepsTasksInTheirOriginatingConversation() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val settings = com.jarvis.assistant.Settings(ctx)
        settings.rememberTasks = true
        val history = com.jarvis.assistant.tasks.TaskHistory(ctx)
        history.start(101, "alpha private task", true, "chat-alpha")
        history.start(102, "beta private task", true, "chat-beta")
        history.finish(101, "Completed")
        history.finish(102, "Completed")
        val deadline = System.nanoTime() + 5_000_000_000L
        var alpha = emptyList<MemoryStore.Item>()
        var beta = emptyList<MemoryStore.Item>()
        while (System.nanoTime() < deadline) {
            alpha = store.allForConversation("chat-alpha").filter { it.kind == MemoryStore.Kind.TASK }
            beta = store.allForConversation("chat-beta").filter { it.kind == MemoryStore.Kind.TASK }
            if (alpha.isNotEmpty() && beta.isNotEmpty()) break
            Thread.sleep(10)
        }
        assertEquals(listOf("alpha private task"), alpha.map { it.title })
        assertEquals(listOf("beta private task"), beta.map { it.title })
        history.start(103, "missing scope must not persist", true)
        history.finish(103, "Completed")
        Thread.sleep(100)
        assertTrue(store.all().none { it.title == "missing scope must not persist" })
    }

    @Test
    fun conversationScopedExportExcludesOtherChatsAndLegacyPrivateRows() {
        store.addFactForConversation("alpha private fact", false, "chat-alpha")
        store.addFactForConversation("beta private fact", false, "chat-beta")
        store.addFact("legacy unscoped fact", false)
        val learned = MemoryManager(ApplicationProvider.getApplicationContext())
        learned.clearAll()
        learned.saveFactForConversation("alpha learned", "alpha secret", "chat-alpha")
        learned.saveFactForConversation("beta learned", "beta secret", "chat-beta")
        val exported = store.exportJson(learned, "chat-alpha")
        assertTrue(exported.contains("alpha private fact"))
        assertTrue(exported.contains("alpha secret"))
        assertFalse(exported.contains("beta private fact"))
        assertFalse(exported.contains("beta secret"))
        assertFalse(exported.contains("legacy unscoped fact"))
    }

    @Test
    fun migratesV3MemoryDatabaseWithoutAssigningLegacyRowsToAConversation() {
        android.database.sqlite.SQLiteDatabase.create(null).use { db ->
            db.execSQL("CREATE TABLE fact(id INTEGER PRIMARY KEY, text TEXT NOT NULL, style INTEGER NOT NULL DEFAULT 0, updated INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE task(id INTEGER PRIMARY KEY, text TEXT NOT NULL, ok INTEGER NOT NULL, updated INTEGER NOT NULL, state TEXT, for_context INTEGER NOT NULL DEFAULT 1)")
            db.execSQL("INSERT INTO fact VALUES (1, 'legacy note', 0, 10)")
            db.execSQL("INSERT INTO task VALUES (1, 'legacy task', 1, 11, 'Completed', 1)")
            store.onUpgrade(db, 3, 4)
            db.rawQuery("SELECT text, conversation_id FROM fact WHERE id = 1", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("legacy note", it.getString(0))
                assertNull(it.getString(1))
            }
            db.rawQuery("SELECT text, conversation_id FROM task WHERE id = 1", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("legacy task", it.getString(0))
                assertNull(it.getString(1))
            }
        }
    }

    @Test
    fun migratesTaskRowsThatPredateReplay() {
        android.database.sqlite.SQLiteDatabase.create(null).use { db ->
            db.execSQL("CREATE TABLE task(id INTEGER PRIMARY KEY, text TEXT NOT NULL, ok INTEGER NOT NULL, updated INTEGER NOT NULL)")
            db.execSQL("INSERT INTO task VALUES (1, 'open maps', 1, 23)")
            store.onUpgrade(db, 2, 3)
            db.rawQuery("SELECT text, ok, for_context FROM task", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("open maps", it.getString(0))
                assertEquals(1, it.getInt(1))
                assertEquals(1, it.getInt(2))
            }
            db.rawQuery("SELECT * FROM task_step", null).use { assertEquals(0, it.count) }
        }
    }

    @Test
    fun earlierTasksAreFoundAndCanBeDeleted() {
        store.addTask("search for pizza places near me", true)
        store.addTask("open chrome", false)
        store.addTask("my otp is 123456 please remember", true) // never stored
        assertEquals(listOf("search for pizza places near me"), store.relatedTasks("pizza recommendations"))
        assertEquals(listOf("open chrome (did not work)"), store.relatedTasks("chrome"))
        assertTrue(store.relatedTasks("otp").isEmpty())
        val tasks = store.all().filter { it.kind == MemoryStore.Kind.TASK }
        assertEquals(2, tasks.size)
        store.delete(MemoryStore.Kind.TASK, tasks.first().id)
        assertEquals(1, store.all().count { it.kind == MemoryStore.Kind.TASK })
        store.clearAll()
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun taskHistoryIsOnlyShownToLocalModelsUnlessCloudSharingIsOn() {
        store.addTask("order biryani from the usual place", true)
        assertTrue(store.promptContext("biryani", toLocal = true, shareWithCloud = false).contains("biryani"))
        assertTrue(store.promptContext("biryani", toLocal = false, shareWithCloud = false).isEmpty())
        assertTrue(store.promptContext("biryani", toLocal = false, shareWithCloud = true).contains("biryani"))
    }
    @Test
    fun exportIncludesBothMemoryDatabasesAndTaskSteps() {
        store.addAlias("yt", "com.google.android.youtube", "YouTube")
        store.addPhraseCorrection("you tube", "youtube")
        store.addFact("I prefer concise replies", true)
        val task = store.startTask("open maps", true)!!
        store.appendStep(task, "Opened Maps.")
        store.finishTask(task, "Completed")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val learned = MemoryManager(ctx)
        learned.clearAll()
        learned.savePreference("reply_style", "concise")
        learned.saveAlias("maps app", "Maps")
        learned.saveCorrection("open map", "launch Maps")
        val json = org.json.JSONObject(store.exportJson(learned))
        assertEquals(1, json.getInt("schemaVersion"))
        assertEquals(1, json.getJSONArray("learnedMemories").length())
        assertTrue(json.getJSONArray("learnedAliases").length() >= 1)
        assertEquals(1, json.getJSONArray("commandCorrections").length())
        assertEquals(2, json.getJSONArray("appAliasesAndPhraseCorrections").length())
        assertEquals(1, json.getJSONArray("notes").length())
        val tasks = json.getJSONArray("taskHistory")
        assertEquals(1, tasks.length())
        assertEquals("Opened Maps.", tasks.getJSONObject(0).getJSONArray("steps").getString(1))
    }

    @Test
    fun pruningOneConversationNeverDeletesAnotherConversationsFacts() {
        store.addFactForConversation("beta private lighthouse note", false, "chat-beta")
        repeat(MemoryStore.MAX_FACTS + 1) { index ->
            assertTrue(store.addFactForConversation("alpha private note number $index", false, "chat-alpha") > 0)
        }

        assertEquals(
            listOf("beta private lighthouse note"),
            store.searchForConversation("lighthouse", "chat-beta").map { it.text },
        )
        // Search is relevance-based (OR terms), so verify pruning by exact stored titles.
        val alphaTitles = store.allForConversation("chat-alpha").map { it.title }
        assertFalse(alphaTitles.contains("alpha private note number 0"))
        assertTrue(alphaTitles.contains("alpha private note number ${MemoryStore.MAX_FACTS}"))
    }

    @Test
    fun scopedUpdateDeleteAndForgetCannotTouchAnotherChatOrLegacyRows() {
        val alpha = store.addFactForConversation("alpha private address note", false, "chat-alpha")
        val beta = store.addFactForConversation("beta private address note", false, "chat-beta")
        store.addFact("legacy private address note", false)
        store.addTaskForConversation("alpha private address lookup task", true, "chat-alpha")
        store.addTaskForConversation("beta private address lookup task", true, "chat-beta")

        assertTrue(store.updateFactForConversation(alpha, "alpha private address updated note", "chat-alpha"))
        assertFalse(store.updateFactForConversation(beta, "wrongly updated", "chat-alpha"))
        assertFalse(store.deleteForConversation(MemoryStore.Kind.FACT, beta, "chat-alpha"))
        assertEquals(2, store.forgetForConversation("private address", "chat-alpha"))
        assertTrue(store.searchForConversation("updated", "chat-alpha").isEmpty())
        assertTrue(store.searchForConversation("beta private", "chat-beta").isNotEmpty())
        assertTrue(store.all().any { it.title == "legacy private address note" })
    }

    @Test
    fun conversationScopedForgetAndListNeverExposeOtherChats() {
        store.addFactForConversation("alpha private travel plan", false, "chat-alpha")
        store.addFactForConversation("beta private travel plan", false, "chat-beta")
        store.addAlias("yt", "com.google.android.youtube", "YouTube")

        val alphaItems = store.allForConversation("chat-alpha")
        assertTrue(alphaItems.any { it.title == "alpha private travel plan" })
        assertFalse(alphaItems.any { it.title == "beta private travel plan" })
        assertTrue(alphaItems.any { it.kind == MemoryStore.Kind.ALIAS })

        assertEquals(1, store.forgetForConversation("alpha private", "chat-alpha"))
        assertTrue(store.searchForConversation("alpha private", "chat-alpha").isEmpty())
        assertTrue(store.searchForConversation("beta private", "chat-beta").isNotEmpty())
        assertEquals(0, store.forgetForConversation("beta private", null))
    }

    @Test
    fun durableSideEffectGuardSurvivesReopenAndContainsNoTaskPayload() {
        val settings = com.jarvis.assistant.Settings(ApplicationProvider.getApplicationContext())
        settings.rememberTasks = false
        assertFalse(store.hasPendingSideEffectIntent())
        assertTrue(store.beginSideEffectIntent())

        store.close()
        assertTrue(store.hasPendingSideEffectIntent())
        store.clearAll()
        assertTrue("Clearing user memory must not erase an unresolved safety guard", store.hasPendingSideEffectIntent())

        val columns = mutableListOf<String>()
        store.readableDatabase.rawQuery("PRAGMA table_info(task_recovery_guard)", null).use { cursor ->
            while (cursor.moveToNext()) columns += cursor.getString(1)
        }
        assertEquals(listOf("id", "pending", "updated"), columns)
        assertTrue(store.resolveSideEffectIntent())
        assertFalse(store.hasPendingSideEffectIntent())
        settings.rememberTasks = true
    }

    @Test
    fun upgradesV4DatabaseWithMinimalRecoveryGuardTable() {
        android.database.sqlite.SQLiteDatabase.create(null).use { db ->
            store.onUpgrade(db, 4, 5)
            val columns = mutableListOf<String>()
            db.rawQuery("PRAGMA table_info(task_recovery_guard)", null).use { cursor ->
                while (cursor.moveToNext()) columns += cursor.getString(1)
            }
            assertEquals(listOf("id", "pending", "updated"), columns)
        }
    }

}
