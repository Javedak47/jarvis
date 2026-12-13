


### Durable-memory writer and management trace (master audit)

The writer audit now identifies these distinct storage paths:

- **Conversation-capable notes/facts:** `FastActionExecutor.handleMemory()` handles explicit `MemoryIntent.Remember` by calling `MemoryStore.addFact(text, style)`; `MemoryIntent.Forget` calls `MemoryStore.forget(what)`; `ListAll` calls `MemoryStore.all()`. None of these calls currently carries a conversation ID.
- **Global command learning:** `FastActionExecutor.teach()` / `learnAlias()` write app aliases through `MemoryStore.addAlias()`; phrase corrections use `addPhraseCorrection()`. These are command-vocabulary features and should remain explicitly global unless product requirements say otherwise. They must not be conflated with private contact facts.
- **Durable preference/fact manager:** `MemoryManager.savePreference()` and `saveFact()` funnel into `saveItem()` and the global `memories` table. `getPromptContext()` reads `getAllMemories()` without a scope argument. Management APIs include `deleteMemory(id)` and `clearAll()`; aliases/corrections have separate global tables and management methods.
- **Task history:** `MemoryStore.addTask()` writes task outcomes through `insertTask()`; `relatedTasks()` and `promptContext()` can retrieve task context. This path currently has no conversation owner parameter.
- **Export/forget/clear:** `MemoryStore.forget()`, `delete(kind,id)`, `clearHistory()`, `exportJson()`, and `clearAll()` are additional read/write surfaces. A future scope migration must ensure that per-conversation deletion/export cannot silently affect another context and that legacy rows remain manageable.

### Writer classification and implementation constraints

1. Keep app aliases and speech phrase corrections in a clearly named global command-vocabulary scope; these are not automatically private chat facts.
2. Treat explicit remembered facts, style preferences, and task outcomes as private by default unless the user deliberately chooses a global preference.
3. Add an explicit scope parameter to every fact/task writer and every prompt reader. Do not derive ownership from the currently active chat inside a delayed worker; pass the request's captured immutable ID.
4. Update UI/list/delete/forget/export APIs to expose and enforce the same scope. Global clear must require a deliberate global action and must not be used as a substitute for scoped deletion.
5. Audit `MemoryManager` separately from `MemoryStore`: changing only `MemoryStore.fact` would leave the independent `jarvis_learning.db` prompt path globally readable.
6. Add regression tests for explicit Remember → prompt retrieval, Forget → no retrieval, scope-specific list/export/delete, global alias persistence, and two-chat isolation. Include both databases and both CHAT/PHONE prompt entry points.

**Audit result:** writer and management call sites are now enumerated at the API level. This remains an audit finding, not a production fix; no claim is made that existing global records are safe for contact-private use.
