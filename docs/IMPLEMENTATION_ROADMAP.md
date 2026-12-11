# Jarvis implementation roadmap

Target: Android 14 / MT2111.  
Baseline source: `master` at `cf0dcb89bd776eff3ca344903e692bfc42911c47`.  
Latest verified CI: Build #150 — success, including native runtime build, Debug APK, unit tests, lint and verified APK upload.

A code change is not marked complete until its relevant tests pass. Hardware and Android-service behavior additionally requires recorded MT2111 evidence.

## P0 — first usable, no-key Hindi build

| Work | Code status | Remaining proof |
|---|---|---|
| Hindi reply and speech-language defaults | Implemented | MT2111 conversation test |
| Android System TTS default; no cloud voice key required | Implemented | Hindi voice-data and spoken-output test |
| Cloud voice fields shown only for selected cloud voice | Implemented in Settings | Device walkthrough |
| On-device AI without OpenAI/Claude/Gemini credentials on supported ABI | Implemented | Download, start and inference on MT2111 |
| Offline mode excludes cloud endpoints | Implemented | Airplane-mode/network-transition test; inspect requests |
| Hindi/Hinglish online recognition | Android speech recognition path | Device test |
| Hindi/Hinglish offline recognition | Android on-device recognizer path; requires Hindi offline pack | Airplane-mode test; no bundled sherpa Hindi model |
| Phone actions and sensitive-action confirmation | Safeguards implemented | Accessibility/WhatsApp/call confirmation test matrix |
| Memory JSON export | Implemented in current master | Export file inspection and privacy walkthrough on device |

## P1 — reliability and privacy

- [x] Separate learning and conversation memory database files; regression test added.
- [x] Add consent-based local memory JSON export covering both memory stores and task steps.
- [x] Harden voice model downloads with Range resume, response validation, optional SHA-256, staged replacement and rollback.
- [x] Add Android Keystore-backed encryption for saved AI and voice credentials.
- [x] Default screen sharing to off and require explicit opt-in.
- [x] Avoid starting microphone foreground service silently from boot/background callbacks.
- [ ] Verify credential encryption across app restart, backup/restore and key invalidation.
- [ ] Verify memory and screenshot sharing remain opt-in on a clean install and upgraded install.
- [ ] Verify lock-screen privacy, notification permission denial, microphone revocation and Android 14 foreground-service restrictions.
- [ ] Verify cancellation, retries, app switching and recovery after Accessibility disconnect.
- [ ] Review high-risk lint warnings and record intentional platform-policy warnings.
- [ ] Verify low-storage handling, trusted checksum configuration and Wi-Fi/mobile-data policy on MT2111.
- [ ] Test thermal, battery, memory pressure and long-running microphone sessions on MT2111.
- [ ] Add instrumentation tests for the highest-risk Android service and permission flows where practical.

## P2 — advanced capabilities

- [ ] First-party in-app web retrieval/search with source citations; current search launches Android `ACTION_WEB_SEARCH`.
- [ ] Scheduled/time-triggered routines; current routines support create/edit/delete/preview/immediate execution, not scheduling.
- [ ] Evaluate and, if justified by device benchmarks, integrate a bundled Hindi offline ASR model.
- [ ] Expand multi-step agent recovery, provider tool-call compatibility and task progress visibility.
- [ ] Improve mixed Hindi/English entity matching and accessibility labels.
- [ ] Define whole-conversation persistence/search as a separate product decision; current memory is not a complete chat archive.
- [ ] Add a regression test for each reproduced device issue before closing it.

## Current verified CI

Build #150: https://github.com/Javedak47/jarvis/actions/runs/48884295375  
Head SHA: `cf0dcb89bd776eff3ca344903e692bfc42911c47`  
Result: native runtime build, Debug APK, unit tests, lint and verified APK upload all succeeded.

CI success is not device acceptance.

## Release gate

A release candidate requires:
1. Android debug build succeeds.
2. All unit tests pass.
3. Lint passes; remaining warnings are reviewed and recorded.
4. Verified APK artifact is uploaded only by the verified CI job.
5. Target MT2111 passes the relevant checklist in `DEVICE_VALIDATION.md`.
6. No unresolved critical privacy or sensitive-action defect.
7. The owner reviews the verified APK and results before release.
