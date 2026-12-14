package com.jarvis.assistant.service

import java.util.concurrent.Executor

/**
 * Dispatches non-UI service initialization without running it on the caller (main) thread.
 * The active check runs on the worker so teardown can safely cancel queued startup work.
 */
internal object ServiceStartupWork {
    fun schedule(executor: Executor, isActive: () -> Boolean, work: () -> Unit) {
        executor.execute {
            if (isActive()) work()
        }
    }
}
