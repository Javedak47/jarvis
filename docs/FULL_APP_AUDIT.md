# Jarvis full application audit

Audit target: `Javedak47/jarvis`  
Branch: `jarvis/initial-audit-2026-12-12`  
Baseline commit: `e4efdcaab45327f35c5270d3558a5fd806a69b87`  
Target device: Android 14 / MT2111  
Status: **In progress — source review only; device validation not yet performed.**

## Evidence rules

A feature is not marked complete merely because a class or screen exists. Completion requires source review, relevant automated tests/CI, and where hardware/Android services are involved, a real-device test. This audit does not authorize merging the draft PR into `master`.

## Initial feature inventory

| Area | Source evidence | Initial status | Remaining proof / work |
|---|---|---|---|
| Cloud AI providers | `Settings.kt`, `ModelEditActivity.kt`, `OpenAiCompatibleSession.kt` | Implemented in code | Verify each configured provider/key/model against live endpoints and device |
| Local/on-device AI | `AiRouter.kt`, `EmbeddedRuntime`, model runtime code | Implemented in code | Clean install, download, start, inference, memory/thermal testing on MT2111 |
| AI mode routing | `AiRouter.kt`, `RoutePolicy`, `Connectivity` | Implemented in code | Verify Online/Offline/Auto behavior on real network changes |
| Internet search | `FastCommandRouter.handleWebSearch` launches Android `ACTION_WEB_SEARCH`; PhoneAgent can operate apps | Partial | No verified first-party in-app web search/retrieval/citation pipeline found in reviewed sources |
| Phone-control agent | `PhoneAgent.kt`, `JarvisAccessibilityService.kt` | Implemented in code | Accessibility enablement, app coverage, Android 14 behavior and recovery tests |
| Agent tool calling | `OpenAiCompatibleSession.kt`, `PhoneAgent.toolSpecs` | Implemented in code | Test tool-call reliability across providers/models and multi-step tasks |
| Sensitive action confirmation | `PhoneAgent.kt`, `SensitiveActions.kt` | Implemented in code | Verify real UI labels and recipient/text confirmation across apps |
| Memory / personalization | `MemoryManager.kt`, `MemoryStore.kt`, `MemoryActivity.kt` | Implemented in code | Verify user flows; add/verify export and edit coverage and retention controls |
| Memory database isolation | Separate `jarvis_learning.db` and `jarvis_memory.db` plus regression test | Code fix present | CI #118 pending at audit time |
| Hindi speech output | `SystemVoice.kt` uses Android TTS; Hindi is default | Implemented in code | Verify Hindi voice data and playback on MT2111 |
| Speech recognition | `VoiceInput.kt` has bundled streaming English model; Android on-device Hindi recognizer path exists | Partial | Bundled sherpa model is English-only; Hindi offline depends on installed Android Hindi pack |
| Wake word | sherpa-onnx keyword model in `VoiceInput.kt` | Implemented in code | Verify detection/false alarms in real environments |
| Voice model downloads | `ModelDownloader.kt` downloads and safely stages archives | Partial | No SHA-256/resume verification seen in reviewed downloader; compare official artifact integrity and add tests |
| Main LLM model download | `GgufDownloader.kt` supports resume, size/header and optional SHA-256 verification | Implemented in code | Verify server checksum availability and real interrupted-download behavior |
| Routines | `Routines.kt`, `RoutinesActivity.kt` | Implemented in code | Review trigger/scheduler execution and permissions; device validation |
| Task tracking / cancellation | `TaskBoard.kt`, task history/replay code | Implemented in code | Recovery after process death/service disconnect needs device tests |
| Privacy/security | `Settings.kt`, `PrivacyBoundaryTest.kt`, manifest and service code | Partial | Backup/key invalidation, lock screen, permission revocation and Android 14 checks |
| CI/build | GitHub Actions workflow | In progress | Build #118 APK build succeeded; unit tests/lint were still running at audit snapshot |

## Confirmed gaps from reviewed source

1. Web search is currently an Android search-intent handoff, not a verified in-app search-and-retrieval engine.
2. The bundled sherpa speech model is English. Hindi offline recognition currently depends on Android's installed on-device Hindi speech pack; no bundled sherpa Hindi model was found in the reviewed sources.
3. `ModelDownloader.kt` does not show the same explicit resume + SHA-256 integrity workflow present in `GgufDownloader.kt`; this is a reliability gap to address after checking official model metadata.
4. Memory export was not found in the reviewed `MemoryActivity.kt` / `MemoryStore.kt` UI and APIs; per-item deletion and clear-all/history actions do exist. Full edit coverage and retention policy need review.
5. Device-level acceptance is still outstanding. CI success alone cannot prove Android 14 microphone, TTS, accessibility, Hindi recognition or phone-control behavior.

## CI snapshot

Workflow run #118: https://github.com/Javedak47/jarvis/actions/runs/48876809844  
At the audit snapshot: debug APK build step succeeded; unit tests and lint were running. No pass claim is made until the run completes successfully.

## Next audit passes

- Finish source inventory for all app modules, settings, permissions, routines, task lifecycle, and provider configuration.
- Inspect tests and workflow acceptance gates; record test coverage and warnings.
- Verify all downloaders and security boundaries; add regression tests for confirmed defects.
- Produce a device checklist for MT2111 / Android 14.
- Update this report with verified statuses and exact evidence before proposing implementation changes.
