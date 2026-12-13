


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


### Next upgrade: conversation-scoped durable memory contract (implementation gate)

The source trace confirms that the conversation ID is already captured for transcript persistence, but it is not part of the model-memory API. The next production change must introduce one immutable request context and pass it through every model prompt path.

#### Required request-context flow

- Capture the selected conversation ID exactly once when a model task is accepted, alongside its task ID. Store it in the task's request record; never look up the active conversation again from a worker thread.
- Pass that same context through the normal CHAT call chain (JarvisService → ModelGate → AiRouter → MemoryStore and MemoryManager) and the PHONE call chain (JarvisService → PhoneAgent.run → contextNotes → ModelGate).
- Make private-memory prompt APIs require a valid scope. A missing scope must return no private memory and must never silently fall back to global reads.
- Keep command vocabulary (app aliases and speech phrase corrections) in an explicitly global namespace. Keep private facts, style notes, preferences, and task outcomes scoped to a conversation by default. Any intentionally global preference needs a separate, explicit API and UI action.
- Carry scope through Remember, Forget, list, edit, delete, export, task-history reads/writes, FTS lookup, and clear operations. A scoped clear must never clear another conversation's rows.

#### Migration and legacy-data policy

- Use additive, versioned SQLite migrations in both jarvis_memory.db and jarvis_learning.db.
- Add nullable ownership/scope columns and indexes without dropping or rewriting user data.
- Existing unscoped facts/preferences/task outcomes are legacy-unassigned. Keep them visible in a clearly labelled legacy-management/export view, but exclude them from all model prompts until the user explicitly assigns or converts them.
- Do not copy legacy rows into every conversation and do not assume the currently active conversation owns old data.
- Preserve global aliases/corrections as global command vocabulary; migration must not accidentally classify these as private facts.

#### Mandatory regression matrix before production merge

| Area | Setup/action | Required assertion |
|---|---|---|
| Request capture | Start task in chat A, switch UI to chat B before model call completes | All reads/writes for that task remain scoped to A |
| Chat isolation | Save distinct facts in A and B; query matching terms from each | A never receives B's fact and B never receives A's |
| Style isolation | Save different reply-style notes in A and B | Each prompt receives only its own style notes |
| Task isolation | Complete similar tasks in A and B | Related-task context never crosses scopes |
| Forget | Forget a phrase in A that also exists in B | Only A's matching rows are removed |
| Edit/delete | Edit and delete an item in A | B's item remains unchanged |
| Export/list | Export/list A, then export/list B | Each output contains only its scope plus separately labelled global vocabulary/legacy data |
| Missing scope | Invoke private-memory prompt API without a valid scope | No private or legacy memory is returned |
| Legacy migration | Upgrade a populated v3 database | All rows remain manageable; no legacy row enters prompts |
| Process recreation | Save in A, kill/recreate process, reopen A and B | A's memory persists only in A |
| PHONE prompt | Run PhoneAgent task in A with a matching fact only in B | Phone-agent prompt does not contain B's fact |
| Global vocabulary | Teach an app alias/correction, then switch conversations | Alias/correction remains available as global command vocabulary only |

#### Acceptance evidence required

- Unit tests for scope validation and request-context immutability.
- Instrumented SQLite migration tests against populated pre-migration databases for both helpers.
- Instrumented CRUD/FTS/export tests across at least two conversation IDs.
- Router/prompt tests proving both CHAT and PHONE paths pass the same captured scope.
- CI build, unit tests, lint, and Android instrumentation green on the exact PR head SHA.
- Manual physical-device checks on the target Android 14 handset for switching chats during a running request, restart persistence, scoped Forget, and PHONE-agent isolation.

**Merge gate:** do not merge this privacy upgrade on the basis of compilation or emulator success alone. All mandatory assertions above need recorded evidence. Until then, keep the PR draft and do not describe durable memory as contact-isolated.
