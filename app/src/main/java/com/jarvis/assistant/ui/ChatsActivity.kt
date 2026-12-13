package com.jarvis.assistant.ui

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.jarvis.assistant.memory.ChatStore
import java.text.DateFormat
import java.util.Date

/** Lists locally saved conversations and lets the user switch, inspect, or delete one. */
class ChatsActivity : AppCompatActivity() {
    private lateinit var store: ChatStore
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ChatStore.get(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            setBackgroundColor(getColor(com.jarvis.assistant.R.color.background))
        }
        val title = TextView(this).apply {
            text = "Your chats"
            textSize = 26f
            setTextColor(getColor(com.jarvis.assistant.R.color.text))
            setPadding(0, 0, 0, dp(8))
        }
        root.addView(title)
        root.addView(TextView(this).apply {
            text = "Conversations are saved privately on this device. Choose one to continue it."
            textSize = 14f
            setTextColor(getColor(com.jarvis.assistant.R.color.text_dim))
            setPadding(0, 0, 0, dp(14))
        })
        root.addView(Button(this).apply {
            text = "+ New chat"
            setOnClickListener {
                store.createConversation()
                Toast.makeText(this@ChatsActivity, "New chat created", Toast.LENGTH_SHORT).show()
                render()
            }
        })
        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        render()
    }

    private fun render() {
        list.removeAllViews()
        val active = store.activeConversationId()
        val chats = store.conversations()
        if (chats.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "No conversations yet. Create a new chat to get started."
                setTextColor(getColor(com.jarvis.assistant.R.color.text_dim))
                setPadding(0, dp(20), 0, dp(20))
            })
            return
        }
        chats.forEach { chat ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                setBackgroundResource(com.jarvis.assistant.R.drawable.bg_command)
                isClickable = true
                isFocusable = true
            }
            card.addView(TextView(this).apply {
                text = (if (chat.id == active) "●  " else "") + chat.title
                textSize = 16f
                setTextColor(getColor(com.jarvis.assistant.R.color.text))
            })
            card.addView(TextView(this).apply {
                text = chat.preview.ifBlank { "No messages yet" }.take(120)
                textSize = 13f
                setTextColor(getColor(com.jarvis.assistant.R.color.text_dim))
                setPadding(0, dp(5), 0, dp(4))
            })
            card.addView(TextView(this).apply {
                val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(chat.updatedAt))
                text = "${chat.messageCount} messages · $date · Tap to continue · Long press for options"
                textSize = 11f
                setTextColor(getColor(com.jarvis.assistant.R.color.text_dim))
            })
            card.setOnClickListener {
                if (store.setActiveConversation(chat.id)) {
                    Toast.makeText(this, "Chat selected", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
            card.setOnLongClickListener {
                showOptions(chat.id, chat.title)
                true
            }
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        }
    }

    private fun showOptions(id: Long, title: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(arrayOf("View transcript", "Continue this chat", "Delete chat")) { _, which ->
                when (which) {
                    0 -> showTranscript(id, title)
                    1 -> {
                        store.setActiveConversation(id)
                        finish()
                    }
                    2 -> AlertDialog.Builder(this)
                        .setTitle("Delete this chat?")
                        .setMessage("Its saved messages will be deleted from this device.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete") { _, _ -> store.deleteConversation(id); render() }
                        .show()
                }
            }.show()
    }

    private fun showTranscript(id: Long, title: String) {
        val transcript = store.messages(id).joinToString("\n\n") { message ->
            (if (message.role == "user") "You" else "Jarvis") + ":\n" + message.text
        }.ifBlank { "No messages in this chat yet." }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(transcript)
            .setPositiveButton("Close", null)
            .setNeutralButton("Continue") { _, _ -> store.setActiveConversation(id); finish() }
            .show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
