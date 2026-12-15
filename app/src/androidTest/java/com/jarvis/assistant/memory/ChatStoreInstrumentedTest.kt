package com.jarvis.assistant.memory

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChatStoreInstrumentedTest {
    @Test
    fun conversationsPersistAndNeverMixTheirHistories() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(ChatStore.DATABASE_NAME)
        context.getSharedPreferences("jarvis_chat_state", Context.MODE_PRIVATE).edit().clear().commit()

        val store = ChatStore.get(context)
        val first = store.createConversation("First")
        store.addExchange(first, "Remember this first chat", "First reply")

        val second = store.createConversation("Second")
        store.addExchange(second, "Keep this separate", "Second reply")

        assertEquals(listOf("Keep this separate" to "Second reply"), store.recentExchanges(second))
        assertEquals(listOf("Remember this first chat" to "First reply"), store.recentExchanges(first))

        assertTrue(store.setActiveConversation(first))
        assertEquals(first, store.activeConversationId())
        assertEquals("Remember this first chat", store.messages(first).first().text)

        store.deleteConversation(first)
        assertNotEquals(first, store.activeConversationId())
        assertTrue(store.recentExchanges(second).contains("Keep this separate" to "Second reply"))
    }
    @Test
    fun globalSearchExportAndClearAllAreSafe() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(ChatStore.DATABASE_NAME)
        context.getSharedPreferences("jarvis_chat_state", Context.MODE_PRIVATE).edit().clear().commit()
        val store = ChatStore.get(context)
        val first = store.createConversation("Project notes")
        store.addExchange(first, "Find the thermal policy", "Thermal policy is saved locally")
        val second = store.createConversation("Travel")
        store.addExchange(second, "Book a train", "No booking was made")

        assertEquals(2, store.searchMessages("thermal").size.coerceAtMost(2))
        assertTrue(store.exportConversation(first)?.contains("Thermal policy is saved locally") == true)
        assertTrue(store.deleteAllConversations() >= 2)
        assertTrue(store.conversations().all { it.messageCount == 0 })
        assertTrue(store.searchMessages("thermal").isEmpty())
    }

}
