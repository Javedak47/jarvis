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
