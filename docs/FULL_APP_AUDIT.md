# Jarvis full application audit

Audit target: `Javedak47/jarvis`  
Branch: `jarvis/initial-audit-2026-12-12`  
Audited source commit: `b3146a1de722fc23ebd712b5b263f949965e7065`  
Target device: Android 14 / MT2111  
Status: **Source audit substantially complete; downloader hardening implemented on branch and CI verification pending; physical-device acceptance remains open.**

## Evidence rules

A feature is not marked complete merely because a class or screen exists. Completion requires source review, relevant automated tests/CI, and where hardware/Android services are involved, a real-device test. This audit does not authorize merging the draft PR into `master`.

## Feature inventory

| Area | Source evidence | Audit status | Remaining proof / work |
|---|---|---|---|
| Cloud AI providers | `Settings.kt`, `ModelEditActivity.kt`, `OpenAiCompatibleSession.kt` | Provider/profile configuration and encrypted key storage exist in code | Live endpoint, invalid-key, timeout, fallback and provider-specific tool-call tests |
| Local/on-device AI | `AiRouter.kt`, `EmbeddedRuntime`, runtime manager | Bundled local runtime/model path exists in code | Clean install, download, start, inference, storage, memory and thermal tests on MT2111 |
| AI mode routing | `AiRouter.kt`, `RoutePolicy`, `Connectivity` | Online/Offline/Auto routing exists in code; offline rejects cloud profiles | Network transition tests on device; confirm local-network TLS behavior |
| Internet search | `FastCommandRouter.handleWebSearch` launches Android `ACTION_WEB_SEARCH`; PhoneAgent can operate apps | **Partial** | No first-party in-app search/retrieval/source-citation pipeline found; implement if in-app sourced answers are a requirement |
| Phone-control agent | `PhoneAgent.kt`, `JarvisAccessibilityService.kt` | Screen-observe/action loop and cancellation/step limits exist in code | Accessibility onboarding, app coverage, Android 14 restrictions, service disconnect and recovery tests |
| Agent tool calling | `OpenAiCompatibleSession.kt`, `PhoneAgent.toolSpecs` | Tool schemas and iterative agent loop exist in code | Verify supported providers/models, malformed tool calls, retry/fallback and multi-step reliability |
| Sensitive actions | `PhoneAgent.kt`, `SensitiveActions.kt` | Confirmation gate exists for irreversible actions | Device test exact recipient, message text, send/call/pay/delete labels and confirmation bypass attempts |
| Memory / personalization | `MemoryManager.kt`, `MemoryStore.kt`, `MemoryActivity.kt` | Add/search/edit/delete/clear flows exist across the two stores; notes can be edited, aliases/tasks have separate behavior | **No memory export UI/API found**; review retention, duplicate stores, and user-visible explanation of what is shared with cloud |
| Memory DB isolation | `jarvis_learning.db` and `jarvis_memory.db` are separate; regression assertion added | Code fix and regression test present | CI pass on latest branch head |
| Hindi speech output | `SystemVoice.kt`; Hindi default and Android System TTS | Implemented in code | Confirm Hindi voice data installed and spoken output works on MT2111 without a cloud voice key |
| Speech recognition | `VoiceInput.kt` bundled streaming sherpa model is English; Android on-device recognizer path for Hindi | **Partial** | Offline Hindi depends on Android Hindi speech pack; no bundled sherpa Hindi acoustic model found |
| Wake word | sherpa-onnx keyword model and listener path | Implemented in code | False-positive/false-negative, battery and noisy-room tests on device |
| Voice model downloads | `ModelDownloader.kt` and `ModelDownloaderTest.kt` | HTTP Range resume, content-range/length checks, optional SHA-256 verification, staging install with old-model rollback; tests added for resume, checksum rejection and path traversal | CI verification pending. Trusted model SHA-256 values are not published/configured yet, so production archives are not currently checksum-pinned; obtain verified upstream hashes before enforcing them |
| Main LLM model download | `GgufDownloader.kt`, `GgufDownloaderTest.kt` | Resume, HTTPS redirect checks, size/header and optional SHA-256 verification in code | Test real interrupted downloads and ensure trusted checksum is supplied/available for chosen model |
| Routines | `Routines.kt`, `RoutinesActivity.kt`, `JarvisService` | Create/edit/delete, preview, immediate execution and continue-after-failed-step flow exist | **No scheduled/time-triggered routine scheduler found**. Device-test execution, stop, lock-screen and service lifecycle |
| Task tracking / cancellation | `TaskBoard.kt`, `TaskHistory`, replay and service cancellation code | In-code task state, history, replay and cancellation | Process death, Android killing foreground service, accessibility disconnect and exactly-once side-effect tests |
| Privacy/security | Manifest, `Settings.kt`, `PrivacyBoundaryTest.kt`, Keystore encryption | Backup disabled; runtime permission boundaries and sensitive action confirmation exist in code | Device-test permission revocation, key invalidation/reinstall, lock-screen privacy, notification exposure, screenshots opt-in and Android 14 mic foreground service |
| Boot behavior | `BootReceiver.kt`, manifest | Boot receiver posts a notification; does not start microphone foreground service directly | Test notification permission denied/granted, reboot and manual resume on MT2111 |
| CI/build | `.github/workflows/ci.yml` | Debug APK, ABI check, unit tests, lint and artifact/report upload gates are configured | Latest branch-head CI still running at audit snapshot; physical-device tests are not in CI |

## Confirmed gaps / risks

1. Web search currently hands off to Android's search intent. It is not a verified in-app retrieval system and does not provide controlled source citations.
2. Bundled sherpa speech recognition is English. Offline Hindi recognition relies on the Android on-device Hindi speech pack.
3. Voice `ModelDownloader` has now been updated to resume HTTP Range downloads, validate response range/length, optionally verify a trusted SHA-256, and retain/restore the previous installation on swap failure. Trusted archive hashes still need to be sourced and pinned; CI verification of this patch is pending.
4. Memory export was not found. Notes are editable; aliases and task history have different UI behavior. Retention/export controls need a product decision and implementation.
5. Routines are user-created multi-step sequences that can be run immediately by command; no scheduled trigger/worker/alarm path was found in the reviewed routine implementation.
6. Real-device acceptance is still mandatory for Hindi voice, wake word, accessibility phone control, microphone foreground service, local LLM performance and recovery after process death.
7. CI workflow uses `push` and `pull_request` triggers and `cancel-in-progress: true`. A newer push cancels an older run on the same ref. The same commit can also have separate push and PR runs, so run number alone is not a pass/fail verdict; inspect the exact head SHA and job/artifact result.

## Automated test inventory

- 59 JVM/Robolectric test source files were found under `app/src/test/java`.
- No `app/src/androidTest` instrumentation test files were found.
- Coverage includes AI routing, provider transports, memory, routines, downloader behavior, sensitive actions, boot startup policy, task board/replay, Hindi reply language, voice and UI flow.
- Unit tests do not substitute for actual MT2111 hardware and Android service validation.

## Build #118 exact result

Run #118: https://github.com/Javedak47/jarvis/actions/runs/48876809844  
Head SHA: `e4efdcaab45327f35c5270d3558a5fd806a69b87`  
Final run conclusion: **cancelled**. Its job steps show Debug APK build **success**, Unit tests and Lint **success**, verified Debug APK upload **success**, and test/lint report upload **success**. The diagnostic APK step was skipped as expected. Therefore the visible cancellation is not a compile/test failure, but #118 is not a formally successful completed run. It was superseded by later branch activity.

## Latest branch-head CI at audit update

Branch head: `b3146a1de722fc23ebd712b5b263f949965e7065`  
- Run #120: https://github.com/Javedak47/jarvis/actions/runs/48877940153 — in progress at last check; debug APK build step running.
- Run #121: https://github.com/Javedak47/jarvis/actions/runs/48877950658 — in progress at last check; debug APK build step running.
- Both runs target the same head SHA and no artifact was available at the last check. Do not install or describe an APK from these runs as verified until upload completes.

## MT2111 / Android 14 device acceptance checklist

- [ ] Fresh install and first-run onboarding; no mandatory paid API/voice key for Android System TTS.
- [ ] Install/download local model; verify checksum/size, startup, first answer, repeated answers and low-storage failure.
- [ ] Hindi TTS: offline voice data present, spoken Hindi answer, pause/stop and app background behavior.
- [ ] Hindi speech recognition: Android offline Hindi pack installed; airplane-mode command test; clear fallback message if pack absent.
- [ ] Wake word: screen on/off behavior, noisy room, false activations and battery use.
- [ ] Accessibility: enable/disable, open apps, tap/type/scroll/back/home and recover after service restart.
- [ ] Sensitive actions: review exact recipient/content and require confirmation before send/call/pay/delete.
- [ ] Microphone service: notification permission allowed/denied, app background, screen lock, stop switch and Android 14 restrictions.
- [ ] AI modes: Online, Offline and Auto with Wi-Fi/mobile data on/off; confirm offline never calls cloud.
- [ ] Memory: save/search/edit/delete/forget/clear and confirm cloud-sharing preference behavior.
- [ ] Routines/tasks: run, continue, stop, screen lock, process kill/restart and avoid duplicate irreversible actions.
- [ ] Boot: reboot with setting on/off and notification permission denied/granted; no silent mic start.

## Audit conclusion and priority order

The project already contains substantial working code for AI routing, local/cloud model profiles, phone control, memory, routines, voice and privacy boundaries. It is not yet evidence-based to call the app fully ready or 100% accurate.

Recommended implementation order:
1. Pin verified upstream voice-model SHA-256 values when available, then complete CI and MT2111 interrupted-download validation.
2. Add a deliberate memory export/retention experience, with local-only default and explicit sharing.
3. Decide and implement scheduled routines only if scheduled execution is part of the required feature set.
4. Implement first-party web search/retrieval with source citations if in-app researched answers are required.
5. Complete MT2111 physical-device acceptance and address failures before merging/releasing.

The draft PR remains unmerged; `master` is unchanged by this audit.
