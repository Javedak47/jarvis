package com.jarvis.assistant.memory

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.jarvis.assistant.R
import com.jarvis.assistant.ui.padForSystemBars
import java.util.concurrent.Executors
import android.net.Uri

/**
 * Memory manager. Without a conversation extra this is explicitly device-wide;
 * with one, private facts and task history are limited to that conversation.
 */
class MemoryActivity : AppCompatActivity() {
    private val historyOnly by lazy { intent.getBooleanExtra(EXTRA_HISTORY, false) }
    private val conversationId by lazy {
        if (intent.hasExtra(EXTRA_CONVERSATION_ID)) intent.getLongExtra(EXTRA_CONVERSATION_ID, -1L)
            .takeIf { it > 0L }?.toString() else null
    }
    private val scoped get() = conversationId != null
    private lateinit var store: MemoryStore
    private lateinit var list: ListView
    private lateinit var empty: TextView
    private var items: List<MemoryStore.Item> = emptyList()
    private val io = Executors.newSingleThreadExecutor()
    private val exportDocument = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) writeExport(uri)
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = items[position].id
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val item = items[position]
            val row = (convertView as? LinearLayout) ?: LinearLayout(this@MemoryActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(4), dp(12), dp(4), dp(12))
                addView(TextView(context).apply { setTextColor(color(R.color.text)); textSize = 16f })
                addView(TextView(context).apply { setTextColor(color(R.color.text_dim)); textSize = 12f })
            }
            (row.getChildAt(0) as TextView).text = MemoryLabels.title(this@MemoryActivity, item)
            (row.getChildAt(1) as TextView).text = MemoryLabels.detail(this@MemoryActivity, item)
            return row
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = MemoryStore.get(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.bg))
            setPadding(dp(18), dp(24), dp(18), dp(12))
        }
        root.addView(TextView(this).apply {
            text = when {
                historyOnly -> getString(R.string.task_history)
                scoped -> "Memories in this conversation"
                else -> getString(R.string.memories) + " · This device"
            }
            textSize = 28f
            setTextColor(color(R.color.text))
        })
        root.addView(TextView(this).apply {
            text = when {
                scoped -> "Only notes and task history owned by this chat are shown. App aliases are shared across Jarvis."
                historyOnly -> getString(R.string.history_intro)
                else -> "Device-wide manager: notes from all conversations are shown together. Changes and deletion here affect this device."
            }
            textSize = 13f
            setTextColor(color(R.color.text_dim))
            setPadding(0, dp(6), 0, dp(12))
        })
        empty = TextView(this).apply {
            text = getString(if (historyOnly) R.string.history_empty else R.string.memories_empty)
            setTextColor(color(R.color.text_dim))
            visibility = View.GONE
        }
        root.addView(empty)
        list = ListView(this).apply {
            adapter = this@MemoryActivity.adapter
            divider = null
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(list)
        root.addView(TextView(this).apply {
            text = getString(R.string.export_memories) + if (scoped) " · This conversation" else " · Entire device"
            setTextColor(color(R.color.text))
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { confirmExport() }
        })
        root.addView(TextView(this).apply {
            text = getString(if (historyOnly) R.string.clear_history else R.string.delete_everything) +
                if (scoped) " · This conversation" else " · Entire device"
            setTextColor(color(R.color.danger))
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { confirmClear() }
        })
        setContentView(root)
        root.padForSystemBars()
        list.setOnItemClickListener { _, _, position, _ -> edit(items[position]) }
        list.setOnItemLongClickListener { _, _, position, _ -> confirmDelete(items[position]); true }
    }

    override fun onResume() { super.onResume(); refresh() }
    override fun onDestroy() { io.shutdown(); super.onDestroy() }

    private fun refresh() {
        if (isFinishing || isDestroyed) return
        io.execute {
            val result = runCatching {
                when {
                    scoped -> store.allForConversation(conversationId).filter {
                        if (historyOnly) it.kind == MemoryStore.Kind.TASK else true
                    }
                    historyOnly -> store.history()
                    else -> store.all()
                }
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val loaded = result.getOrElse {
                    Toast.makeText(this, R.string.load_failed, Toast.LENGTH_SHORT).show()
                    return@runOnUiThread
                }
                items = loaded
                adapter.notifyDataSetChanged()
                empty.visibility = if (loaded.isEmpty()) View.VISIBLE else View.GONE
            }
        }
    }

    private fun edit(item: MemoryStore.Item) {
        if (item.kind == MemoryStore.Kind.TASK) {
            TaskReplayDialog.forTask(item).show(supportFragmentManager, "task-replay")
            return
        }
        if (item.kind != MemoryStore.Kind.FACT) {
            if (scoped) Toast.makeText(this, "App aliases are shared device-wide.", Toast.LENGTH_SHORT).show()
            else confirmDelete(item)
            return
        }
        val input = EditText(this).apply { setText(item.title); setSelection(text.length) }
        AlertDialog.Builder(this).setTitle(R.string.edit_note).setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                val text = input.text.toString()
                updateStore {
                    if (scoped) store.updateFactForConversation(item.id, text, conversationId!!)
                    else store.updateFact(item.id, text)
                }
            }.setNegativeButton(R.string.cancel, null).show()
    }

    private fun confirmDelete(item: MemoryStore.Item) {
        if (scoped && item.kind == MemoryStore.Kind.ALIAS) {
            Toast.makeText(this, "App aliases are shared device-wide.", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.delete_memory, MemoryLabels.title(this, item)))
            .setPositiveButton(R.string.delete) { _, _ ->
                updateStore {
                    if (scoped) store.deleteForConversation(item.kind, item.id, conversationId!!)
                    else store.delete(item.kind, item.id)
                }
            }.setNegativeButton(R.string.cancel, null).show()
    }

    private fun confirmExport() {
        AlertDialog.Builder(this).setTitle(R.string.export_memories)
            .setMessage(if (scoped) "Export only memories and task history owned by this conversation. Shared app aliases and other chats are excluded." else getString(R.string.export_memories_warning))
            .setPositiveButton(R.string.continue_export) { _, _ -> exportDocument.launch("jarvis-memory-export.json") }
            .setNegativeButton(R.string.cancel, null).show()
    }

    private fun writeExport(uri: Uri) {
        io.execute {
            val result = runCatching {
                val json = store.exportJson(MemoryManager(this), conversationId)
                contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(json) }
                    ?: error("Could not open selected export destination")
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                Toast.makeText(this, if (result.isSuccess) R.string.export_success else R.string.export_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun confirmClear() {
        val message = when {
            scoped -> "Delete all notes and task history belonging only to this conversation? Shared app aliases and other chats will remain."
            historyOnly -> getString(R.string.confirm_clear_history)
            else -> getString(R.string.confirm_clear_all)
        }
        AlertDialog.Builder(this).setMessage(message)
            .setPositiveButton(R.string.delete) { _, _ ->
                updateStore {
                    if (scoped) {
                        store.allForConversation(conversationId).filter { it.kind != MemoryStore.Kind.ALIAS }
                            .forEach { store.deleteForConversation(it.kind, it.id, conversationId!!) }
                    } else if (historyOnly) store.clearHistory() else store.clearAll()
                }
            }.setNegativeButton(R.string.cancel, null).show()
    }

    private fun updateStore(change: () -> Unit) {
        io.execute {
            val result = runCatching(change)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (result.isSuccess) refresh()
                else Toast.makeText(this, R.string.update_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        const val EXTRA_HISTORY = "task_history"
        const val EXTRA_CONVERSATION_ID = "conversation_id"
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun color(id: Int) = ContextCompat.getColor(this, id)
}
