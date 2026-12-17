# Jarvis APK Architecture & Module-by-Module Implementation Plan

**Status:** Architecture proposal — documentation only; no production code moved or behavior changed.  
**Audit baseline:** `master` at `f980aa3be1dd8f480976aa2eb1de33aa621b3491` (2026-12-17).  
**Primary acceptance device:** OnePlus 9RT (MT2111), Android 14.  
**Scope:** Evolve the existing native Kotlin Android app in this repository. This is not a rewrite or a second app.

## 1. Executive recommendation

Jarvis already has a meaningful package-level architecture inside a **single Gradle application module**. The source tree contains approximately 210 Kotlin files across voice, AI routing, agent execution, accessibility, memory, runtime/model downloads, contacts, routines, tasks, service, UI and supporting packages. The correct next step is **not** to split everything into Gradle modules at once.

Adopt a staged modular-monolith strategy:

1. Preserve the current `:app` module and all public behavior while documenting dependency boundaries.
2. Strengthen contract and integration tests around the existing seams.
3. Extract low-risk, Android-independent policy and domain code first.
4. Extract Android-facing feature modules only after their dependency direction is proven by tests.
5. Keep the application module as the composition root: manifest, activities, foreground service wiring, dependency construction and app startup.
6. Gate every extraction on build, unit, instrumentation, APK ABI, privacy and device acceptance evidence.

This reduces circular-dependency risk and avoids a large refactor that could break the working microphone, wake-word, Accessibility or phone-action lifecycle.

## 2. Current repository baseline

### Build and packaging

- Gradle includes only `:app` today; there are no existing feature/library Gradle modules.
- Android namespace and application ID: `com.jarvis.assistant`.
- compileSdk 35, minSdk 26, targetSdk 35.
- Java/Kotlin bytecode target 17; CI uses JDK 21.
- ABI APK splits currently target `arm64-v8a`, `armeabi-v7a` and `x86_64`; universal APK generation is disabled.
- Release builds are minified and resource-shrunk. Signing is supplied by the release workflow; unsigned local release builds are not installable as production releases.
- The manifest declares microphone foreground service, notifications, boot, contacts/calling, network, exact-alarm and optional Termux integration. Accessibility service is a separately user-enabled Android capability.

### Existing source package inventory

| Existing package | Current responsibility | Proposed architectural owner |
|---|---|---|
| `ui/` | Activities, fragments, views, onboarding, models/settings screens | `:app` initially; later `:feature:home`, `:feature:settings`, `:feature:models` only if worthwhile |
| `service/` | Foreground service, startup/cleanup, task dispatch, boot receiver | `:app` composition/lifecycle boundary; extract service contracts only after stable |
| `voice/` | AudioRecord, wake phrase, ASR policy, Hindi model, TTS, speech chunking | `:feature:voice` |
| `ai/` | AI mode, provider routing, connectivity, local server health/warm-up | `:feature:ai-routing` and `:feature:models` |
| `agent/` | LLM sessions, PhoneAgent, sensitive-action gate, task recovery | `:feature:agent` plus security policy |
| `router/` | Fast command parsing/execution, multi-step routing, search/read helpers | `:feature:commands` and `:feature:device-actions` |
| `accessibility/` | Android AccessibilityService and screen reading | `:platform:accessibility` |
| `memory/` | SQLite stores, chat history, memory manager, filters | `:feature:memory` / `:core:data` |
| `runtime/` | Embedded model process, GGUF download, runtime config/socket | `:feature:local-runtime` |
| `contacts/` | Contact matching/resolution and permission activity | `:platform:contacts` |
| `routines/` | Routine persistence and scheduling policy | `:feature:routines` |
| `tasks/` | Task board/history/control | `:core:tasks` |
| `apps/` | App action abstractions and app-specific actions | `:feature:device-actions` |
| `persona/` | Persona and reply-language policy | `:core:conversation` |
| `share/` | Shared text and message planning | `:feature:sharing` |
| root app classes | Settings, secrets, crash reporting and app bootstrap | `:core:settings`, `:core:security`, `:app` |

This table is a target ownership map, not a statement that these Gradle modules already exist.

## 3. Target architecture

### 3.1 Proposed Gradle module map (incremental)

| Module | Owns | Must not depend on |
|---|---|---|
| `:app` | Manifest, application bootstrap, navigation, activities, foreground service composition, dependency wiring | Feature implementation internals where a public interface is available |
| `:core:common` | Result/error types, clock, dispatch abstractions, IDs, small pure utilities | Android UI, network providers, database implementations |
| `:core:conversation` | Language selection, persona/reply policy and conversation contracts | Android UI and concrete provider SDKs |
| `:core:tasks` | Task state, cancellation and recovery policies | Activities, Android views, provider clients |
| `:core:security` | Sensitive-action policy, confirmation tokens/contracts, privacy rules | UI widgets and model-provider implementations |
| `:core:data` | Repository interfaces, migrations and persistence adapters | UI and service lifecycle |
| `:feature:voice` | Wake-word, audio capture, recognition routing, TTS and voice session contracts | UI implementation and phone-action implementation |
| `:feature:ai-routing` | Online/Offline/Auto policy, provider selection, fallback/circuit-breaker policy | UI and direct Android view APIs |
| `:feature:models` | Provider profiles, encrypted credentials integration, model catalog/download/verification | Voice UI and app navigation |
| `:feature:local-runtime` | Embedded/Termux runtime lifecycle, health, socket and GGUF lifecycle | UI |
| `:feature:agent` | Chat/agent loop, tool schemas, PhoneAgent orchestration | UI widgets; must use action interfaces |
| `:feature:commands` | Fast command parsing, language lexicon, intent routing | Concrete Android service instances |
| `:feature:device-actions` | Action interfaces and verified execution adapters | LLM provider internals |
| `:platform:accessibility` | AccessibilityService, screen reader, Android-specific action bridge | Agent policy internals |
| `:platform:contacts` | Android contacts resolver and permission flow | Agent and UI internals |
| `:feature:memory` | User memory, chat history, labels, retention/export/deletion | Voice and provider SDK internals |
| `:feature:routines` | Routine domain, scheduling, reboot recovery and execution history | UI widgets |
| `:feature:sharing` | Shared-text ingestion and message-plan review | Provider credentials |

Do not create every module in one PR. Begin with the first safe extraction only after dependency graph and tests identify a real benefit. A module may remain a package if a Gradle boundary adds no isolation or build value.

### 3.2 Dependency direction

Use a one-way dependency rule:

- `:app` depends on feature and platform modules to assemble the product.
- Feature modules depend on core contracts.
- Platform modules implement interfaces defined by core or feature API modules.
- Core modules never depend on feature modules, Android UI, or concrete providers.
- Agent orchestration requests actions through an action interface; it must not instantiate AccessibilityService or UI classes.
- Voice recognition reports a normalized transcript plus language/confidence metadata; command routing does not own microphone resources.
- UI observes state and submits intents; it does not own long-running microphone, model-server or action threads.

Avoid dependency cycles. If two proposed modules need each other, move the shared contract downward or keep them together until the boundary is clear.

## 4. Runtime data flow

1. **Capture:** `JarvisService` owns foreground microphone lifecycle and notification. Voice module owns AudioRecord/wake-word/recognizer/TTS resources and exposes a lifecycle-safe session API.
2. **Understand:** Normalize transcript, detected language and confidence. Support Hindi, English and code-switching without assuming that a particular ASR engine supports all three.
3. **Route:** Fast deterministic command path first; otherwise classify chat versus device-agent work.
4. **Policy:** Resolve AI mode before provider selection. Offline mode must never silently call a cloud LLM, cloud voice, online speech recognizer or network search.
5. **Execute:** Agent emits typed action requests. Device-action adapter validates target and permissions, checks Accessibility connection, executes, and verifies observable outcome.
6. **Confirm:** Irreversible actions require fresh, target-bound confirmation. A confirmation must not be reusable for a different recipient, message, amount or operation.
7. **Respond:** Reply-language policy selects Hindi/English/Hinglish style; TTS reports completion/failure. Never announce an action succeeded unless the adapter verified it.
8. **Persist:** Memory/chat repositories enforce isolation, retention, export and deletion rules. Cloud sharing remains explicit and disclosed.

## 5. Module-by-module implementation sequence

### Phase 0 — Freeze and map (documentation + tests only)

- Record the exact master SHA and inventory current classes, Android entry points, manifest components, native libraries, Gradle dependencies and workflows.
- Build a package dependency map; identify cycles and classes with mixed UI/service/data responsibilities.
- Mark each class as domain, Android adapter, orchestration, persistence, UI or native-runtime boundary.
- Record existing public signatures and behavior contracts before moving code.
- Produce a baseline CI artifact and capture test counts, lint warnings and ABI contents.

**Exit:** reviewed inventory, no code movement, baseline checks reproducible.

### Phase 1 — Stabilize contracts in the existing app module

- Add/strengthen tests for voice start/stop/restart, wake-word ownership, recognizer release, TTS interruption and service teardown.
- Add policy tests proving Offline mode never selects cloud endpoints.
- Add tests for action verification, Accessibility unavailable/revoked, cancellation and duplicate side-effect recovery.
- Add database migration, memory isolation, export/deletion and credential invalidation tests.
- Add explicit interfaces around audio session, model runtime, action execution, memory repositories and task state only where current coupling makes tests difficult.

**Exit:** contracts pass without changing user-visible behavior; no untested mass move.

### Phase 2 — First low-risk Gradle extractions

Recommended candidates, in order, only if the dependency scan confirms no Android dependency:

1. `:core:tasks` — pure task/cancellation/recovery policy.
2. `:core:conversation` — language and persona policy.
3. `:core:common` — shared value/result types that have more than one real consumer.

Move one boundary per PR. Keep package names stable where possible; avoid public API churn. Add module-level unit tests and keep existing app tests.

**Exit:** app build and tests remain green; module has no upward dependency.

### Phase 3 — Feature boundaries

Extract in dependency order, not by folder name:

1. `:feature:ai-routing` — pure route policy first; Android connectivity and provider clients remain adapters.
2. `:feature:voice` — after audio/recognizer/TTS lifecycle contracts are stable; preserve wake-word model, audio source, threading and foreground-service rules.
3. `:feature:device-actions` and `:platform:accessibility` — only after action contracts and sensitive-action tests are complete.
4. `:feature:memory` and `:core:data` — only with schema ownership and migration compatibility documented.
5. `:feature:models` and `:feature:local-runtime` — preserve native ABI packaging, downloader verification, local-only binding and runtime recovery.
6. `:feature:agent`, `:feature:routines`, `:feature:sharing` — after their dependencies are one-way.

**Exit:** each module has explicit API/implementation boundary, tests, dependency constraints and owner.

### Phase 4 — Product capabilities and known gaps

Treat these as separate feature deliveries, not side effects of the architecture refactor:

- Hindi offline ASR: currently dependent on Android's on-device recognizer and an installed Hindi offline speech pack unless a verified bundled Hindi acoustic model is added. Do not label bundled Hindi offline ASR complete without one.
- Scheduled routines: add timezone-aware scheduling, reboot recovery, duplicate-run prevention, cancellation and history; current routine support includes immediate execution, not a complete scheduled scheduler.
- In-app sourced search: distinguish Android `ACTION_WEB_SEARCH` handoff from a first-party retrieval/citation pipeline.
- Universal app control: define supported action capabilities and truthful unsupported-state reporting; Accessibility cannot guarantee arbitrary app UI control.
- Local/cloud AI: provide visible routing diagnostics and prove Offline mode has no network AI calls.
- Hindi/English/Hinglish response: acceptance includes Devanagari Hindi, Roman Hinglish and mid-sentence code-switching.

### Phase 5 — Release and compatibility hardening

- Keep ABI APK split and native-library verification for all supported ABIs.
- Verify minified signed release APK, signer SHA-256, debuggable=false, upgrade signature continuity and artifact SHA-256.
- Keep secrets out of source, logs and artifacts.
- Test clean install, upgrade, backup/restore policy, permission revocation and key invalidation.
- Run physical-device acceptance on MT2111 Android 14; then representative Pixel, Samsung, Xiaomi/Redmi, Oppo/Realme and Vivo devices before making OEM compatibility claims.

## 6. Non-negotiable compatibility contracts

- Preserve package/application ID `com.jarvis.assistant` and supported minSdk unless a separately reviewed migration says otherwise.
- Do not remove or silently change voice wake phrase, microphone lifecycle, language routing, TTS interruption, Accessibility opt-in, action verification or confirmation behavior.
- Android permissions and Accessibility must remain explicit user-controlled grants. Do not promise that setup can bypass Android/OEM consent or background-execution restrictions.
- Do not silently switch Offline mode to a cloud service.
- Do not claim that every Android phone can be controlled identically.
- Do not report an action as complete until Android state or target UI confirms it.
- Avoid breaking SQLite schemas, preferences, encrypted credential formats, model paths, Termux integration or release signing identity.
- Keep existing public signatures until callers and tests have migrated in a separately reviewed change.

## 7. Verification and release gates

| Gate | Required evidence | Blocks release? |
|---|---|---|
| Source review | Dependency graph, API diff, manifest diff, permissions and privacy review | Yes |
| Build | Debug and minified release assemble on exact commit | Yes |
| Unit tests | All JVM/Robolectric tests, with failures and flaky retries recorded | Yes |
| Android instrumentation | API 34+ emulator tests, including Keystore and service behavior where supported | Yes |
| APK integrity | All ABI APKs contain required native libraries; signer identity and debuggable state verified | Yes |
| Offline privacy | Network-disabled test and request-level assertion that no cloud AI/voice path is called | Yes |
| Device acceptance | MT2111 results recorded for D-01 through D-17, plus D-18/D-19 when applicable | Yes |
| Broader compatibility | Exact model/OS/build and results for each OEM tested | Required before broad compatibility claims |

A CI or emulator pass is not proof of physical microphone, wake-word, Hindi ASR/TTS, Accessibility, WhatsApp, battery or local-model behavior.

### Device evidence record

For every physical run, record commit SHA, APK version, APK SHA-256, device model/code, Android version/full build, test date, test IDs, PASS/FAIL/BLOCKED/NOT RUN, reproduction steps, logs and user-visible setup prerequisites. NOT RUN and BLOCKED are not PASS.

## 8. Risks and mitigations

| Risk | Mitigation |
|---|---|
| Gradle module split introduces cycles | Extract pure leaf modules first; enforce dependency direction in CI |
| Voice regressions due to lifecycle moves | Keep service as lifecycle owner; contract tests before and after each move |
| Accessibility behavior changes | Keep Android adapter separate; instrumentation + physical acceptance |
| Offline privacy regression | Route-policy unit tests plus network/request-level tests |
| Native runtime missing from APK | Preserve ABI packaging check on every build/release |
| Data loss during storage extraction | Keep DB filenames/schema/version stable; migration and upgrade tests |
| Release signature mismatch | Pin and verify expected signer SHA; never rotate signing identity casually |
| Scope expands into feature rewrite | Architecture PRs move one boundary only; feature gaps tracked separately |

## 9. First implementation backlog (not yet authorized for code changes)

1. Create a generated package/import dependency report and classify high-coupling files.
2. Add a dependency-boundary test/check that prevents core packages from importing UI, service and provider implementations.
3. Extract the pure task/cancellation policy into `:core:tasks` only if the report confirms it has no Android imports and no cycle.
4. Add the Offline-mode no-cloud regression test at the routing boundary.
5. Re-audit service/voice lifecycle and sensitive action gates before any Android-facing extraction.
6. Reconcile the open security hardening PR separately; it is not part of this architecture proposal.

## 10. Approval boundary

This proposal changes documentation only. No Kotlin source, Gradle module, manifest, permission, APK behavior or release configuration is changed by this plan. After review/approval, implement one small PR at a time, with tests and exact CI/device evidence. Do not merge a structural refactor merely because it compiles.
