# Jarvis full application audit

Audit target: `Javedak47/jarvis`  
Audit date: 2026-12-12  
Branch reviewed: `jarvis/android-keystore-instrumentation`  
Reviewed source: PR #3 branch (current audit refresh)  
Target device: Android 14 / MT2111  
Status: **Source review refreshed on PR #3. The prior PR CI run #189 passed APK build, JVM unit tests and lint; Android API 34 instrumentation was still running at the last inspection. New downloader-integrity changes are now committed and require a fresh CI run. Real-device acceptance remains open.**

## Evidence rules

A feature is not complete merely because a class or screen exists. Completion requires source review, relevant automated tests/CI, and (for hardware, Android services, background execution, microphone, accessibility and local-model behavior) a recorded real-device test. Do not claim 100% reliability.

## Current CI evidence

- Master baseline Build #161 previously passed the Debug APK build, JVM unit tests and lint.
- PR #3 adds API 34 x86_64 Android Keystore instrumentation. Run #189 passed the build, unit-test and lint job; its Android instrumentation job had not yet completed when inspected. The latest source changes after #189 must be re-verified.
- The earlier emulator failure showed an unsupported `wipe-data` input and repeated `adb: device 'emulator-5554' not found`. The unsupported input has been removed; emulator startup is now configured for API 34 with Linux hardware acceleration disabled. This correction still requires a green CI run.

This is CI evidence only. It does not prove installation, microphone, wake-word, Hindi speech, accessibility, WhatsApp or local-model operation on MT2111.

## Feature inventory

| Area | Current source status | Remaining work / proof |
|---|---|---|
| Cloud AI providers | Provider/profile configuration and encrypted credential storage exist | Live valid/invalid key, timeout, provider-specific tool-call, malformed response and fallback tests |
| Local/on-device AI | Runtime and APK build passed in earlier master CI; MT2111 runtime execution remains unverified | Install on MT2111; download model; start runtime; first/repeated inference; storage, memory, thermal and process-recovery tests |
| AI mode routing | Online/Offline/Auto routing exists; offline policy excludes cloud endpoints | Device network-transition test; prove no cloud request in Offline mode |
| Internet search | Current command hands off to Android `ACTION_WEB_SEARCH` | First-party in-app retrieval/search with source citations is not present in reviewed implementation |
| Phone-control agent | Screen observation/action loop, cancellation and step budget exist | Accessibility enable/disable, app coverage, Android 14 restrictions, disconnect/recovery and device testing |
| Agent tool calling | Tool schemas and iterative agent loop exist | Verify provider/model compatibility, malformed tool calls, retry/fallback and multi-step reliability |
| Sensitive actions | Confirmation gate exists for irreversible actions | MT2111 tests for exact recipient/content and send/call/pay/delete confirmation; test bypass attempts |
| Memory / personalization | Add/search/edit/delete/clear flows exist across separate stores | Memory JSON export is implemented; verify export file contents, privacy notice, retention and cloud-sharing controls on device |
| Memory DB isolation | Learning and conversation memory use separate database names; regression test exists | Keep regression test green in CI and verify migration on upgrade |
| Hindi speech output | Hindi default and Android System TTS path exist | Install/check Hindi voice data and verify spoken output, interruption and background behavior on MT2111 |
| Speech recognition | English sherpa path plus Android on-device Hindi recognizer path | Offline Hindi depends on Android Hindi speech pack; no bundled sherpa Hindi acoustic model was found |
| Wake word | sherpa-onnx keyword model/listener path exists | Measure real-user false positives/false negatives, screen-off behavior, battery and noisy-room performance |
| Voice model downloads | Range resume, response validation, optional SHA-256, staged install and rollback logic exist | CI passed in #150; supply verified trusted archive hashes where available; test interrupted download and replacement on device |
| Main LLM model download | Resume, HTTPS redirect, size/header and optional SHA-256 checks exist; cached completed files now persist and re-check a SHA-256 marker | Fresh CI for same-length tampering regression test; test real interrupted downloads, low storage and trusted checksum for selected model |
| Routines | Create/edit/delete, preview, immediate execution and continue-after-failure exist | No scheduled/time-triggered scheduler was found; decide whether scheduled routines are required, then implement/test if approved |
| Task tracking/cancellation | Task state, history, replay and cancellation code exists | Process death, foreground-service kill, accessibility disconnect and exactly-once side-effect tests |
| Privacy/security | Backup disabled, permission boundaries, Keystore encryption and confirmation safeguards exist | Verify key invalidation/reinstall, backup/restore, permission revocation, lock-screen privacy, notification exposure and Android 14 mic restrictions |
| Boot behavior | Boot receiver posts notification; microphone is not silently started at boot | Test notification permission, reboot and explicit resume on MT2111 |
| CI/build | Build, ABI check, unit tests, lint and verified artifact gates exist | Build #150 passed; device acceptance is not part of CI |

## Confirmed gaps and risks

1. **Hindi offline recognition is conditional.** It uses Android's on-device recognizer and requires a compatible Hindi offline speech pack. The bundled sherpa recognition model is English; do not describe bundled offline Hindi ASR as complete.
2. **In-app sourced web search is not implemented.** The current search path launches Android's search intent; no controlled retrieval and citation pipeline was found.
3. **Scheduled routines are not implemented in the reviewed routine path.** Existing routines can be created and run immediately; time-triggered execution remains pending.
4. **Real-device acceptance is mandatory** for Hindi TTS/ASR, wake word, accessibility, WhatsApp, microphone foreground service, local model performance, process recovery and privacy behavior.
5. **Android instrumentation coverage has now been added on PR #3** under `app/src/androidTest`; it exercises Android Keystore encryption/decryption and legacy plaintext reads. It still does not replace MT2111 acceptance.
6. **Memory export is implemented** in the current master commit; the older audit statement saying it was missing is stale and corrected here.
7. **Trusted model checksums:** downloader code supports SHA-256 validation, but trusted upstream archive hashes must be independently verified before pinning. Never invent or pin a hash copied from an untrusted response.
8. **Cached model integrity:** completed GGUF files now use a versioned size+SHA-256 marker and are re-hashed before cache reuse; legacy size-only markers are invalidated and cause a safe re-download.
9. **CI result identity matters:** inspect run number, branch, exact head SHA, conclusion and artifact; run numbers alone do not establish that the latest source passed.

## Automated test inventory

The repository contains JVM/Robolectric test coverage across AI routing, memory, routines, tasks, downloaders, voice, UI and privacy. PR #3 adds AndroidJUnit4 instrumentation coverage for the real Android Keystore; its emulator execution is pending. JVM/Robolectric tests cannot prove hardware-backed Keystore behavior.

Build #150 passed the repository CI job, including unit tests and lint. The test report artifact is available from the run above.

## MT2111 / Android 14 device acceptance checklist

- [ ] Fresh install and first-run onboarding; no mandatory paid API/voice key for Android System TTS.
- [ ] Install/download local model; verify size/checksum, startup, first answer, repeated answers and low-storage failure.
- [ ] Hindi TTS: offline voice data present, spoken Hindi answer, pause/stop and app background behavior.
- [ ] Hindi speech recognition: Android offline Hindi pack installed; airplane-mode command test; clear fallback if pack is absent; no network fallback in Offline mode.
- [ ] Wake word: screen on/off, noisy room, false activations, missed detections and battery use.
- [ ] Accessibility: enable/disable, open apps, tap/type/scroll/back/home and recover after service restart.
- [ ] Sensitive actions: review exact recipient/content and require confirmation before send/call/pay/delete.
- [ ] WhatsApp: verify selected chat/contact, draft text, user review and explicit final send confirmation.
- [ ] Microphone service: notification permission allowed/denied, background, screen lock, stop switch and Android 14 restrictions.
- [ ] AI modes: Online, Offline and Auto with Wi-Fi/mobile data on/off; prove Offline never calls cloud.
- [ ] Memory: save/search/edit/delete/forget/clear/export and verify cloud-sharing preference behavior.
- [ ] Routines/tasks: run, continue, stop, screen lock, process kill/restart and avoid duplicate irreversible actions.
- [ ] Security: API key persistence/encryption, permission revocation, lock-screen privacy and backup/restore behavior.
- [ ] Boot: reboot with setting on/off and notification permission denied/granted; no silent microphone start.
- [ ] Stability: thermal, battery, RAM pressure, long-running listening and recovery after Android kills the process.

## Priority plan

### P0 — release-critical
1. Install the #150 verified APK on MT2111 and complete first-run/permission checks.
2. Validate Hindi TTS, Hindi online/offline recognition, wake word and microphone lifecycle.
3. Validate Accessibility phone control and WhatsApp/sensitive-action confirmation.
4. Validate local model download/start/inference and Online/Offline/Auto routing.
5. Verify memory export, API credential encryption and privacy boundaries on device.

### P1 — reliability and security
1. Add Android instrumentation/device automation for critical flows where feasible.
2. Test process death, service restart, accessibility disconnect and duplicate-action prevention.
3. Test low storage, interrupted downloads, thermal/battery/RAM pressure.
4. Pin only independently verified model archive hashes.
5. Refresh stale limitations and setup documentation against the current source.

### P2 — advanced capabilities
1. Implement first-party web retrieval with source citations if in-app sourced answers are required.
2. Implement scheduled routines with explicit user consent, Android scheduling constraints and cancellation if scheduled execution is required.
3. Improve Hindi/Hinglish recognition robustness and evaluate a bundled Hindi acoustic model.
4. Expand multi-step agent recovery and task progress visibility.
5. Define conversation persistence only if the product should retain whole conversations; current memory design intentionally stores explicit notes/learned items rather than full chat logs.

## Release gate

A release candidate requires:
1. Debug build succeeds.
2. Unit tests pass.
3. Lint passes and remaining warnings are reviewed.
4. Verified APK artifact is uploaded by CI.
5. MT2111 passes the applicable device checklist with evidence.
6. No unresolved critical privacy or sensitive-action defect.
7. Owner reviews the verified APK and acceptance results before release.

**Current verdict:** CI Build #150 is successful and has a verified APK artifact. Jarvis is not yet device-accepted or release-certified; MT2111 testing and the listed P0 checks remain open.
