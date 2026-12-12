# GitHub audit snapshot — 2026-12-12

Repository: `Javedak47/jarvis`  
Audit branch: `jarvis/android-keystore-instrumentation`  
Reviewed head: `70b2903570d8b09d1fc81c7906549db1ffc856d5`  
Base: `master` at `50bb32690ba769b294c4e848237d9d769ca2dc97`  
Target: Android 14 / MT2111  
Status: **Static audit findings recorded; fixes not yet applied from this report. CI instrumentation and device acceptance remain pending.**

## 1. Repository and PR state

- Branches visible: `master`, `jarvis/android-keystore-instrumentation`, `jarvis/stability-hardening-followup`, `jarvis/full-audit-pending-fixes`, `jarvis/initial-audit-2026-12-12`, `jarvis/p0-release-hardening`.
- PR #1 and #2 are merged. PR #3 is open/unmerged (33 commits, 22 files at the audit snapshot). PR #4 is closed/unmerged. PR #5 is draft/open and based on an older PR #3 head (`44f2fe2`), not the current PR #3 head.
- The branches API reports `protected: false` for the listed branches. A direct branch-protection detail read was denied to the connected GitHub integration (403), so required-check settings could not be independently enumerated.
- Repository metadata reports GitHub Issues disabled. Keep this report and fix tracking in repository docs/PR review until issue tracking is enabled by an administrator.
- Current PR #3 has no formal review comments/reviewers recorded in the fetched PR metadata.

## 2. CI evidence (do not conflate runs)

- Run #218, push event, head `70b2903`: build job failed at unit tests; 320 tests were reported, 34 failed with Robolectric/Maven artifact fetch errors rooted at `MavenArtifactFetcher.java:129` / `IOException`. This is a dependency-fetch/environment failure pattern, not proof of 34 application regressions.
- Run #219, pull-request event, same head `70b2903`: debug APK build, ABI check, unit-test task and lint task completed successfully. Android API 34 x86_64 instrumentation was still running at this audit checkpoint.
- Run #209 on earlier head `28383d4` had build/unit/lint success but instrumentation was later cancelled. Run #210 and #211 on intermediate commits were cancelled by newer commits.
- PR #5 Run #205 failed one test: `TurnOffTest.aModelLoadFinishingAfterTurnOffDoesNotListenAgain` at `TurnOffTest.kt:67`. Do not merge PR #5 or port its voice lifecycle changes wholesale until this regression is resolved.
- The earlier audit document `docs/FULL_APP_AUDIT.md` still describes head `28383d4` and Run #209 as the current checkpoint. It is stale relative to head `70b2903`.

## 3. Confirmed engineering findings

### P1 — sensitive-action authorization

**A1. Approval is not reset at the start of a new agent task.**  
`PhoneAgent` owns an `ActionConfirmation` instance for its lifetime. `run()` does not invalidate it before beginning a new task. If a task ends after an `ask_user` approval but before the corresponding action consumes it, the next task can inherit that pending approval. Add an unconditional reset at the task boundary and tests for cancellation/early exit/new-task replay.

**A2. Approval is not bound to the exact target or payload.**  
`ActionConfirmation.Grant` stores only action kind and screen fingerprint. It does not bind the recipient, phone number, message content, element identity, or gesture coordinates/direction. A same-kind action on a matching screen can consume the approval. Bind consent to a canonical action descriptor and revalidate it at execution.

**A3. Element and coordinate taps classify labels from a cached screen snapshot.**  
`PhoneAgent` obtains an element label through `labelOf()`; `tap_point` uses `labelAt()`. Both read the prior snapshot. The element tap then calls the accessibility service with `confirmed = true`, so a changed control can be acted on without the service independently rejecting its current sensitive label. Coordinate taps likewise do not refresh/revalidate the hit target immediately before dispatch. Re-read the live screen/target and enforce confirmation inside the accessibility action boundary.

**A4. Horizontal scroll fallback can dispatch a swipe without gesture confirmation.**  
`JarvisAccessibilityService.scroll()` falls back to a raw swipe when no scrollable node handles the request. The `PhoneAgent` `scroll` tool does not consume a GESTURE confirmation. In apps where horizontal swipes archive, delete, or otherwise mutate an item, this is a sensitive-action bypass. Restrict scroll to actual scrollable containers or route fallback gestures through the same confirmation gate.

### P1 — offline privacy policy

**A5. Connectivity uncertainty is treated as online.**  
`Connectivity.isOnline()` returns `true` when ConnectivityManager is unavailable or throws `SecurityException` / `RuntimeException`. In AUTO mode this can put cloud candidates into the route when network state is unknown. For the strict local-only offline guarantee, represent UNKNOWN separately and fail closed to local-only until validated internet connectivity is established. Add tests for null service and exceptions.

### P2 — build and runtime reliability

**A6. ABI verification does not require the mandatory ARM64 local runtime.**  
`scripts/build-llama-android.sh` states ARM64 is mandatory, but `scripts/check-apk-abis.py` only adds `libllama_server.so` to the required list if the file already exists. A missing ARM64 runtime can therefore evade the APK checker when the build is skipped due to a cache hit. Make ARM64 presence mandatory and verify the packaged binary in every debug/release artifact.

**A7. Voice lifecycle hardening is not in the current P3 head.**  
The P5 follow-up contains stale-recognizer callback and serialized model-load changes, but its CI failed `TurnOffTest.aModelLoadFinishingAfterTurnOffDoesNotListenAgain`. The current P3 branch still has the earlier `VoiceInput` / `CommandListener` lifecycle implementation. Isolate the voice fixes, correct the regression, and add callback-after-cancel / concurrent-load / release-during-load tests before integration.

## 4. Repository governance and audit quality

**G1. Branch protection is not enabled according to the branches listing.**  
All listed branches reported `protected: false`. This permits direct pushes to master and does not establish a required green-CI/review gate. Configure master protection and require the build/unit/lint and Android instrumentation checks before merge. The connected integration could not read the detailed protection endpoint (403), so an administrator must verify the final settings.

**G2. No CodeQL or Dependabot configuration was found in the reviewed repository tree.**  
The only workflow files found were `.github/workflows/ci.yml` and `.github/workflows/release.yml`; no CodeQL workflow or `.github/dependabot.yml` was present. Add automated static security analysis and dependency update/security alerts, or document the chosen alternative.

**G3. The full-app audit document is stale.**  
Update `docs/FULL_APP_AUDIT.md` after the findings are fixed and tie every status to the exact head SHA, CI run ID, artifact and device evidence.

## 5. Validation gaps (not code defects)

- Current branch has 96 main Kotlin source files, 61 JVM test files and only one Android instrumentation test file. Instrumentation currently focuses on Keystore/preferences migration; it is not broad Android feature coverage.
- Run #219 Android API 34 emulator instrumentation had not completed at this checkpoint.
- The MT2111 Android 14 device checklist remains unverified: microphone foreground service, Hindi/English speech, wake word, Accessibility, WhatsApp, offline transitions, local-model performance, notification/boot behavior and privacy.
- Passing emulator CI is not device acceptance. Do not claim 100% completion until device evidence is recorded.

## 6. Product capability gaps documented in source audit

These are scope/feature gaps, not regressions in the current P3 patch:
1. Offline Hindi recognition depends on the Android on-device speech service and an installed Hindi offline pack; the bundled sherpa ASR model is English.
2. The current web-search path launches Android `ACTION_WEB_SEARCH`; a first-party in-app retrieval pipeline with source citations was not found.
3. Routine creation and immediate execution exist; scheduled/time-triggered routine execution was not found.

## 7. Already corrected in current PR #3 head

- The Keystore instrumentation tests now use UUID-named isolated preferences and clean them in `finally`; they no longer clear the production `jarvis` preferences namespace.
- GGUF resume validation now checks malformed/overflowing Content-Range values, unsolicited 206 responses, Content-Length consistency, actual received byte counts, SHA-256 format and completed-file integrity.
- Run #219's debug build, unit-test task and lint task passed; instrumentation remains pending.

## 8. Fix order

1. A1–A4: close the sensitive-action confirmation boundary and add adversarial tests.
2. A5: fail-closed network-state routing tests and implementation.
3. A6: enforce ARM64 runtime presence in APK verification.
4. A7: isolate and repair voice lifecycle changes; do not import failing PR #5 wholesale.
5. G1–G3: establish repository gates and keep the audit document current.
6. Complete API 34 instrumentation, then execute the MT2111 device checklist.

No PR is approved or merged by this audit. PR #3 remains open until all required checks pass and the owner explicitly authorizes merge.


## 9. Follow-up fixes committed after the initial audit

The following changes are on the current P3 audit branch. The latest head at this update is `b9a3f1904bcd7fb22499e4a589c4f8e7115ec1cf`; CI runs #258 and #259 are still in progress and are not counted as passing.

- `PhoneAgent.run()` invalidates pending consent and clears the action handover log at each new task boundary; a regression test covers approval invalidation.
- `Connectivity.isOnline()` fails closed when ConnectivityManager is missing, the active network/capabilities are unavailable, or Android throws. Network capability tests use the Android `NetworkCapabilities.Builder` API.
- APK ABI validation requires `libllama_server.so` for `arm64-v8a`.
- Accessibility element and coordinate taps re-check the action kind at dispatch. Confirmed taps, coordinate taps, long-presses and custom swipes now re-read the screen immediately before dispatch and reject a changed screen fingerprint.
- The screen fingerprint now hashes full live accessibility-node text, descriptions, hints, view IDs, bounds and action flags in addition to the screen summary, so text truncated in the model-facing screen list is still included in the consent comparison.
- Long-press and custom swipe require explicit one-shot gesture confirmation; horizontal swipe fallback is blocked.
- Unit coverage was added for task-boundary invalidation, offline network-state behavior, mismatched action kinds and horizontal-scroll fallback.

**Important residual limitation:** consent is now bound to a full live screen fingerprint and action kind, but it is not yet bound to a canonical selected target descriptor (for example, a specific recipient/message send-button ID or exact gesture path). A same-screen alternate target could still be selected after approval. This remains an open P1 item and must be closed before claiming the sensitive-action boundary is complete. Device validation on the MT2111 Android 14 phone also remains outstanding.

Runs #252 and #253 failed at the Kotlin test compile stage because the initial test used `addCapability` directly on `NetworkCapabilities`; that was corrected using `NetworkCapabilities.Builder`. Those runs are historical failures, not passing evidence. Runs #254–#257 were cancelled by subsequent branch updates. Do not count cancelled runs as passing.


## 10. Verified CI checkpoint — 2026-12-12 (refresh)

- Reviewed code head: `2efdee86839f7fb4a85f90552d0c444bc0a765f0` on `jarvis/android-keystore-instrumentation`.
- CI Run #265 (`48959222611`), push and pull-request verification for that exact head: **build job passed** and **android-instrumentation job passed**. The job steps confirm Debug APK build, unit tests, lint, artifact/report upload, and Android API 34 x86_64 Keystore instrumentation all completed successfully.
- The connectivity unit test was changed to exercise the pure validated-network predicate without relying on `NetworkCapabilities.Builder`, resolving the prior test compilation issue.
- This is repository CI/emulator evidence only. It does not constitute MT2111 device acceptance, native model performance validation, Hindi offline speech validation, or full Accessibility/WhatsApp end-to-end validation.
- PR #5 follow-up: code head `a9065499d65840ad2e4c8a0a414b52a8b4001a8a` adds a further VoiceInput native-model release-race fix. CI Run #266 (`48961702354`) was in progress at the time of this refresh; its result is not yet counted. The earlier Run #262 instrumentation job was cancelled when a newer commit superseded it.
- PR #5 still diverges from the current PR #3 branch: it is based on common ancestor `44f2fe2274b280aeb1f4a28deec5fde93bc29999`, while current PR #3 is 31 commits ahead of the PR #5 base. The follow-up must be rebased/ported and revalidated before integration; do not merge it as-is.
- PR #3 and PR #5 remain open/unmerged. MT2111 device acceptance remains pending.


## 11. Sensitive-action target binding and CI rate-limit follow-up — 2026-12-12

- Added a stable descriptor for a sensitive UI control and its clickable ancestor. Approval for SEND/CALL/PAYMENT/DELETE/SHARE/POST now requires the same screen fingerprint **and** the same target-control descriptor at consumption time.
- Approval is granted only if the current screen exposes exactly one matching sensitive control of that kind. If zero or multiple matching controls are visible, the grant is not created; this is fail-closed and may require the user to complete the action manually.
- Coordinate taps derive the descriptor from the smallest observed element under the requested point. Element taps derive it from the selected element and clickable ancestor.
- Added a unit regression asserting that a second control of the same kind on an otherwise unchanged screen cannot reuse approval.
- Custom swipe/long-press gesture consent remains screen-bound and one-shot, but is not yet bound to an exact gesture path. Treat that as an open hardening item.
- PR #5 CI Run #266 failed at unit tests: 306 tests, 106 failures. The downloaded test report identifies the common cause as Robolectric failing to fetch `org.robolectric:android-all-instrumented:15-robolectric-12650502-i7` because Maven Central returned HTTP 429. This is an infrastructure/dependency-fetch failure, not evidence that all 106 application assertions independently regressed.
- Updated the Robolectric runtime artifact repository to Google's Maven Central mirror: `https://maven-central.storage-download.googleapis.com/maven2`. This mitigation is pending a fresh CI run; do not mark the failure resolved until the rerun passes.
- Latest PR #3 source changes are not yet verified by a fresh CI run. Do not merge PR #3 or #5 until the new target-binding tests and full CI pass.


## 12. Latest queued verification — 2026-12-12

- PR #3 latest head: `0162fd35c651f430255cffc5b75c5c11ab2969fb`. CI Run #299 (`48962268560`) is in progress. It includes the exact-control approval changes, new regression tests, and the Google Maven Central mirror setting.
- PR #5 latest head: `abaca1f9a111b921cc7a083a192ea6f30d945a1b`. CI Run #295 (`48962215609`) is in progress and includes the same Robolectric mirror mitigation. The prior Run #266 failure was specifically HTTP 429 while fetching Robolectric's Android 15 instrumented framework artifact.
- PR #3 currently reports mergeable=true against master, but remains open/unmerged pending Run #299 and security review.
- PR #5 currently reports mergeable=false and remains based on the old PR #3 ancestor. It is 9 commits ahead and 49 commits behind the current PR #3 branch; no merge or automatic conflict resolution attempted.
- The exact-control binding is implemented for element and coordinate taps. Gesture approvals are still one-shot/screen-bound, not exact-path-bound. MT2111 hardware acceptance remains pending.


## 13. Latest source checkpoint — 2026-12-12

- Reviewed source before this documentation refresh: PR #3 head `efcc0ea11cc5ea28fbea52279cb2b311a64873b5`; PR #3 is open, unmerged, 89 commits / 29 changed files, and reports mergeable=true. No merge was performed.
- CI for that exact source head: pull-request Run #300 (ID `48969433934`) and push Run #299 (ID `48969431199`) were queued/running at the time of inspection. The pull-request build job had started; **no green result is claimed**.
- Previous Run #314 build job passed Debug APK, unit tests, lint and verified APK upload, but its API 34 instrumentation job was cancelled after subsequent pushes. Run #315 was cancelled. These are not a complete green run for the latest source.
- Gesture approval gap has been changed to fail closed: generic `"gesture"` grants are rejected. When sensitive-action confirmation is enabled, custom swipe and long-press are blocked and the model is instructed to ask the person to perform the gesture manually. Exact gesture parameter binding remains future work; do not claim gestures are consent-authorized.
- VoiceInput lifecycle changes now prevent overlapping microphone workers after a timed-out stop, defer native recognizer/model release until the audio worker exits, and invoke model-load callbacks outside the lifecycle lock with exception logging. These changes await current-head CI and MT2111 device validation.
- Documentation has been refreshed in `docs/FULL_APP_AUDIT.md`; historical entries above are retained for traceability and are superseded by this checkpoint where they conflict.
- PR #5 remains a divergent Draft follow-up and must not be merged as-is. Neither PR #3 nor PR #5 has been merged. MT2111 acceptance, Hindi offline ASR pack validation, local-model performance, accessibility/WhatsApp end-to-end checks and Android 14 background/microphone tests remain open.


## Run #335 verification — 2026-12-12

- Exact PR #3 head: `8b190655b316cb11e7be89ece042ae8b3c01ac14`.
- Workflow Run #335 (ID `48973577994`) is fully green: Build job passed (Debug APK + ABI verification + unit tests + lint); API 34 x86_64 Android instrumentation job passed.
- Instrumentation log: 4 tests completed, 0 skipped, 0 failed. Coverage is Android Keystore credential encryption/decryption and settings migration/corrupt-credential behavior, not microphone or VoiceInput runtime behavior.
- The single-command emulator readiness wait is now validated by this successful run; no repeat of the prior emulator-offline/shell-loop failure occurred.
- PR #3 is open, unmerged, and reported mergeable=true (95 commits, 29 changed files). No merge was performed.
- PR #5 remains Draft and non-mergeable; it is not safe to merge as-is.
- Residual validation: add dedicated VoiceInput lifecycle/concurrency tests where feasible and complete MT2111 Android 14 physical-device acceptance before any release claim. Device checks include Hindi/English speech, wake word, microphone restart, offline no-cloud behavior, Accessibility/WhatsApp confirmation, local model performance and background/process-death recovery.
