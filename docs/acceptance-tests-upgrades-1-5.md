# Jarvis upgrades 1–5: acceptance test plan

Status: audit/test specification only. This document does not claim that the five upgrades pass. Tests marked device-required need execution on a physical Android device; CI/emulator success is not a substitute.

## Evidence rules
- Record test name, build/commit SHA, Android API/device, permissions, steps, expected result, actual result, and log/report link.
- Mark PASS only when the expected result is observed. Mark BLOCKED when the required hardware, permission, model, or test seam is unavailable.
- Keep changes in a draft PR. Do not merge until required automated tests pass and device-required checks are explicitly reported.

## 1. Self-learning (user corrections and preferences)
- [ ] A taught phrase correction is persisted and applied to the next matching recognized phrase after app/service recreation.
- [ ] Re-teaching the same phrase replaces the prior meaning deterministically.
- [ ] Empty, whitespace-only, overlong, or unsafe input is rejected/sanitized without corrupting existing memory.
- [ ] A correction for one phrase does not rewrite unrelated phrases.
- [ ] Learning never silently executes a high-impact action; normal action confirmation remains in force.
- Evidence required: unit tests for persistence, replacement, normalization, isolation, and safety; Android instrumentation for persistence across process recreation.

## 2. Self-recovery (local runtime)
- [ ] Child process exits unexpectedly: supervisor restarts within the documented retry policy.
- [ ] Health endpoint hangs/fails: hung process is terminated and restart is bounded.
- [ ] Repeated failures reach FAILED/give-up state; no unbounded restart loop.
- [ ] A healthy response resets crash count.
- [ ] Detaching the final owner stops the child; idle stop releases socket/process resources.
- [ ] User-visible status/log identifies failure without exposing local API key.
- Evidence required: deterministic tests around RuntimePolicy; injectable process/health seams for supervisor tests; emulator/device run for actual child process, socket, and memory behavior.

## 3. Smart memory (context isolation)
- [ ] Facts/style preferences persist and are retrieved only for eligible prompts.
- [ ] Task history and replay steps remain associated with the correct task ID.
- [ ] A task marked not-for-context is never injected into a later model prompt.
- [ ] Two distinct conversation/contact contexts cannot read or mutate each other's private context.
- [ ] Interrupted tasks are marked Interrupted on next open and do not replay automatically.
- [ ] Database upgrade from each supported prior schema preserves existing notes/tasks.
- Evidence required: database tests with two independent context IDs, prompt-construction tests proving no cross-context leakage, migration tests from supported schema versions. If the app has no per-conversation key yet, mark isolation BLOCKED and implement it before claiming pass.

## 4. Advanced phone agent
- [ ] Supported low-risk command launches the intended app using package resolution.
- [ ] Multi-step task executes in order and verifies each step before proceeding.
- [ ] Missing accessibility permission produces a clear blocked result; no false success.
- [ ] Send/call/delete/purchase or other irreversible action requests explicit confirmation.
- [ ] Rejecting confirmation cancels the action and leaves external state unchanged.
- [ ] Timeout, app-not-found, stale UI, and accessibility disconnect fail safely with actionable feedback.
- Evidence required: unit tests with fake action executor; emulator instrumentation for app launch/navigation; physical-device validation for accessibility and real third-party app UI. Never claim all Android devices behave identically.

## 5. Voice intelligence (Hindi/Hinglish)
- [ ] Hindi, Hinglish, and English phrase corpus maps to intended normalized command.
- [ ] Wake phrase starts listening only when enabled and microphone permission is granted.
- [ ] Stop/Cancel immediately stops listening or cancels the active task.
- [ ] Recognition timeout/no-speech/permission denial gives a clear response and does not execute stale text.
- [ ] Spoken response and command execution remain linked to the same request ID.
- [ ] Noise/near-silence and common homophones do not trigger unintended high-impact actions.
- Evidence required: deterministic normalization/corpus tests; Android microphone instrumentation; physical-device microphone and speech-engine test on target device. Record language packs/engine and audio conditions.

## Release gate
All five sections need automated tests passing. Device-required items must be either PASS with evidence or explicitly BLOCKED with reason; no blanket “complete” status while any critical item is blocked. Keep master unchanged until review and acceptance evidence are complete.


## Existing test coverage found on master (audit update)

These tests already exist and should be retained/extended rather than duplicated:
- Self-learning: `MemoryStoreTest` covers phrase corrections, taught app aliases, replacement, and forgetting. Missing proof: process-recreation persistence for corrections and end-to-end correction-to-command execution.
- Self-recovery: `RuntimeConfigTest` covers supervisor decision policy, backoff, and give-up threshold. Missing proof: actual child process crash/hang/restart/cleanup; current policy tests alone do not exercise `EmbeddedRuntime` supervision.
- Smart memory: `ChatStoreInstrumentedTest` verifies two conversation histories stay separate. `MemoryStoreTest` covers task history and excludes task steps from prompt context. Missing proof: memory facts/preferences scoped to conversation/contact identity; current `MemoryStore` facts appear globally stored rather than keyed by conversation.
- Phone agent: `ActionConfirmationTest`, `SensitiveActionsTest`, and `SensitiveActionsInstrumentedTest` cover action-bound, expiring, one-shot consent policy. Missing proof: real external-app actions, accessibility disconnects, and end-to-end cancellation on device.
- Voice: `CleanTranscriptTest` covers wake-word cleanup and stop phrases; `SpeechRecognitionPolicyTest` covers Hindi route selection. Missing proof: Hindi/Hinglish transcript corpus accuracy and real microphone/ASR execution. Route selection is not proof of recognition quality.

## Audit verdict
Existing unit/instrumentation tests provide useful foundations, but no source reviewed so far proves all five acceptance gates pass. Highest-priority gap is conversation/contact-scoped memory: chat histories are separated, but durable memory facts/preferences are not demonstrated as scoped to those conversations. Treat this as a blocker for the strict no-cross-contact-leakage requirement until implemented and tested.


## Memory isolation implementation notes (source inspection)

Inspected on `master`:
- `ChatStore` persists each transcript under `messages.conversation_id` and exposes `activeConversationId()` / `recentExchanges(conversationId)`.
- `MemoryStore.fact` has only `id,text,style,updated`; no conversation/contact owner column.
- `MemoryStore.promptContext(task,toLocal,shareWithCloud)` queries global style facts, facts, and task history; it accepts no conversation ID.
- `AiRouter.memoryContext(task,profile)` calls that global prompt-context API and also accepts no conversation ID.
- `MemoryManager.memories`, aliases, and command corrections are also globally keyed; `getPromptContext()` reads the global learned-memory list.

### Safe implementation sequence (do not skip)
1. Trace the UI/request pipeline that selects the active conversation and passes the router/model gate; propagate an explicit stable conversation ID to prompt construction. Do not infer a conversation from contact display name.
2. Add nullable `conversation_id` ownership to facts/preferences and task history, with additive SQLite migrations. Keep existing rows as `GLOBAL` only if the user explicitly opts to preserve them globally; otherwise quarantine legacy rows from conversation prompts until the user assigns scope. Never copy legacy private facts into every conversation.
3. Make every read/write/delete/export operation scope-aware. Define separate APIs for intentional global preferences versus conversation-private facts.
4. Add database tests with two conversations containing deliberately overlapping query terms; assert exact isolation for facts, style preferences, task history, edits, forgetting, export, and prompt context.
5. Add router prompt tests proving only the selected conversation ID is passed to memory lookup. Test no active/invalid conversation ID fails closed to safe global-only context.
6. Add migration tests from the current schema and verify old notes remain visible/manageable without leaking into any conversation by default.

### Request-to-memory call-chain trace (master audit)

The request path is now traced through the service:
1. `JarvisService.runModelTask(task,id,type,...)` captures `chatStore.activeConversationId()` once and stores it in `chatForTask[id]`. It loads `earlier` exchanges using that same chat ID.
2. `runChatTask(task, earlier, id,...)` receives the selected transcript history and calls `aiRouter.plan(...)`.
3. Before sending the prompt, `runChatTask` calls `aiRouter.memoryContext(task, profile)` at the model-attempt boundary.
4. `ModelGate.memoryContext(task, profile)` and `AiRouter.memoryContext(task, profile)` accept no conversation ID. The latter calls `MemoryStore.promptContext(task, toLocal, shareWithCloud)`.
5. `MemoryStore.promptContext` reads global style facts, matching facts, and related task history. The `fact` and `task` schemas have no conversation owner. Thus the pinned transcript ID is not propagated into durable-memory lookup.
6. The reply is associated with the originally captured chat ID through `chatForTask[id]` when persisted. This protects transcript placement but does not scope the memory block sent to the model.

Confirmed boundary: transcript isolation is present; durable-memory isolation is not. The risk is that a prompt for one selected chat can include matching notes/task history created while using another chat. This is not proof that every private fact leaks on every request; it is proof that the current query path has no conversation-level filter.

### Safe implementation sequence (revised)
1. Add a request context carrying the immutable conversation ID from `runModelTask` through `runChatTask`, `ModelGate.memoryContext`, and `AiRouter.memoryContext`. Do not read the active chat again midway through a request.
2. Make the memory prompt API require an explicit scope. A missing/invalid conversation ID must fail closed; no implicit fallback to all private facts.
3. Add additive schema migrations for conversation ownership on facts and task history. Preserve legacy rows for management/export, but quarantine them from conversation prompts until the user explicitly assigns global or conversation scope.
4. Audit `MemoryManager` learned memories, aliases, and corrections separately. Keep truly global command vocabulary/preferences explicitly global only when they are not private conversation facts; otherwise scope them too.
5. Make add/update/delete/forget/export and FTS lookup obey the same scope rules. Keep intentional global style preferences in a separately named global API.
6. Add two-conversation database and router tests for facts, style, task history, edits, forgetting, export, overlapping search terms, missing IDs, and process recreation. Add migration tests from each supported schema.
7. Run unit tests, API 34 instrumentation, then physical-device tests. Until then, mark strict no-cross-conversation leakage BLOCKED.

### Current implementation decision
No production code is changed by this audit-document update. The service call chain is now traced, but a safe production fix still needs coordinated changes across the request context, ModelGate, AiRouter, MemoryStore, MemoryManager, migrations, and tests. Do not apply a schema-only patch or claim privacy is fixed until all prompt reads are scope-filtered and tests prove it.


### Additional phone-agent prompt path trace (master audit)

A second prompt-construction path was inspected after the chat-only trace:
- `JarvisService.runModelTask` captures the selected `chatId` and pins it in `chatForTask[id]`.
- For `TaskType.PHONE`, the worker constructs `PhoneAgent(settings, hostFor(id), aiRouter)` and calls `PhoneAgent.run(task, earlier)`. The transcript list is passed, but the immutable conversation ID is not.
- `PhoneAgent.contextNotes(task, profile)` calls `gate.memoryContext(task, profile)` without a conversation ID, just like the chat path.
- Therefore both CHAT and PHONE model prompts currently reach the same unscoped durable-memory API. A fix limited to `runChatTask` would leave the phone-agent prompt path exposed.

### Implementation boundary checklist (before production patch)
- [ ] Carry a typed request context (including immutable conversation ID) into both CHAT and PHONE model paths.
- [ ] Pass the same request context into every `ModelGate.memoryContext` call; prohibit re-reading active conversation during an in-flight request.
- [ ] Enumerate all durable-memory writers: `MemoryIntent` handling / `FastActionExecutor`, `MemoryManager.savePreference/saveFact`, and task-history recording. Decide which records are intentionally global and which are conversation-private.
- [ ] Keep global app aliases/command vocabulary separate from private facts; do not accidentally scope core command-learning data to a chat.
- [ ] Add tests for both chat and phone prompt paths, plus memory write/edit/forget/export paths.

This additional trace confirms that the privacy fix must cover both model entry paths. No production implementation or privacy pass is claimed by this audit update.
