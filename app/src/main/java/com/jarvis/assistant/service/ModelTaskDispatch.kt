package com.jarvis.assistant.service

import com.jarvis.assistant.tasks.TaskType

/**
 * Keeps the model-task execution boundary explicit and independently testable:
 * CHAT must never invoke the phone runner; PHONE must never invoke the chat runner.
 */
internal object ModelTaskDispatch {
    fun <T> run(type: TaskType, phone: () -> T, chat: () -> T): T =
        if (type == TaskType.PHONE) phone() else chat()
}
