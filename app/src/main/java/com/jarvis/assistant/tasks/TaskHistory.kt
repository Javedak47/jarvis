package com.jarvis.assistant.tasks

import android.content.Context
import android.util.Log
import com.jarvis.assistant.Settings
import com.jarvis.assistant.memory.MemoryStore
import java.util.concurrent.Executors

/** Queues history writes in execution order, including when a new service replaces an old one. */
class TaskHistory(context: Context) {
    private val store = MemoryStore.get(context)
    private val settings = Settings(context)
    private val rows = mutableMapOf<Int, Long>()

    /** Missing or malformed conversation scope fails closed: never write private history globally. */
    fun start(id: Int, title: String, forContext: Boolean, conversationId: String? = null) {
        val scope = conversationId?.trim()?.takeIf { it.isNotEmpty() && it.length <= 128 && it.none { ch -> ch.isISOControl() } }
            ?: return
        if (settings.rememberTasks) write {
            if (settings.rememberTasks) store.startTaskForConversation(title, forContext, scope)?.let { rows[id] = it }
        }
    }

    fun step(id: Int, label: String) = write {
        val row = rows[id] ?: return@write
        if (settings.rememberTasks) store.appendStep(row, label)
        else { rows.remove(id); store.delete(MemoryStore.Kind.TASK, row) }
    }

    fun finish(id: Int, state: String, detail: String? = null) = write {
        val row = rows.remove(id) ?: return@write
        // Preserve a short, sanitized failure reason so Task History is actionable, not just Failed.
        detail?.takeIf { it.isNotBlank() }?.let {
            if (settings.rememberTasks) store.appendStep(row, "Detail: ${it.take(140)}")
        }
        closeRow(row, state)
    }

    fun interruptAll() = write {
        rows.values.forEach { closeRow(it, "Interrupted") }
        rows.clear()
    }

    private fun closeRow(row: Long, state: String) {
        if (settings.rememberTasks) store.finishTask(row, state) else store.delete(MemoryStore.Kind.TASK, row)
    }

    private fun write(block: () -> Unit) {
        io.execute { runCatching(block).onFailure { Log.w("TaskHistory", "Could not record task history", it) } }
    }

    companion object {
        private val io = Executors.newSingleThreadExecutor { Thread(it, "jarvis-history") }
    }
}