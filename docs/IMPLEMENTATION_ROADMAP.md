# Jarvis implementation roadmap

This is the working acceptance plan for the Android 14 / MT2111 target. A code change is not marked complete until CI passes and the target phone test is recorded.

## P0 — first usable, no-key Hindi build

| Work | Code status | Remaining proof |
|---|---|---|
| Hindi reply and speech-language defaults | Implemented | CI + device |
| Android System TTS is the default; no cloud voice key required | Implemented | CI + Hindi voice-data test on MT2111 |
| Cloud voice API fields appear only for a selected cloud voice | Implemented in Settings UI | Device walkthrough |
| On-device model can be used without adding OpenAI/Claude/Gemini credentials | Implemented in routing and onboarding for supported ABI | CI + first model download and inference |
| Offline mode excludes cloud endpoints and permits local endpoints only | Implemented | Unit tests + local server device test |
| Hindi/Hinglish recognition online | Uses Android speech recognition when available | Device test; depends on installed Android recognition service |
| Hindi/Hinglish recognition fully offline | Android on-device recognizer path implemented; requires the phone Hindi offline pack | Verify on MT2111 with network disabled. A bundled sherpa Hindi model is still not included; evaluate and integrate IndicConformer if system-pack coverage is insufficient |
| Phone actions and sensitive-action confirmation | Implemented safeguards | Full Accessibility/WhatsApp/call test matrix |
| No-key first-run flow | Onboarding no longer requires a cloud model when the bundled runtime is supported | Verify no provider key prompt on clean install |

## P1 — reliability and privacy

- [x] Separate the legacy learned-memory database from the conversation-memory database; the previous shared SQLite filename had incompatible schemas and version numbers. A regression test now asserts that both stores use distinct files. CI verification is pending.
- [ ] Verify all credentials remain encrypted across app restart, backup/restore, and key invalidation.
- [ ] Verify screenshot sharing remains opt-in and memory sharing with Cloud remains opt-in.
- [ ] Verify lock-screen behavior, notification permission denial, microphone revocation, and Android 14 foreground-service restrictions.
- [ ] Verify cancellation, retries, app switching, and recovery after an accessibility service disconnect.
- [ ] Resolve high-risk lint warnings; document any intentionally retained platform-policy warnings.
- [x] Add HTTP Range resume, Content-Range and content-length validation, optional SHA-256 verification, and rollback-safe staged replacement to voice model downloads; add regression tests. CI verification pending; trusted voice archive hashes still need to be pinned when upstream publishes/verifies them.\n- [ ] Verify insufficient-storage handling, checksum pinning, and Wi-Fi/mobile-data policy on MT2111.
- [ ] Test thermal, battery, memory pressure, and long-running microphone sessions on MT2111.

## P2 — advanced capabilities

- [ ] Improve long-term memory controls (inspect, edit, export, delete) and retention limits.
- [ ] Expand multi-step agent recovery and task progress visibility.
- [ ] Add permission-scoped notification actions and user-approved routines.
- [ ] Improve Hindi/Hinglish command examples, mixed-language entity matching, and accessibility labels.
- [ ] Add a regression test for each real-device issue before closing it.

## Release gate

A release candidate requires:
1. Android debug build succeeds.
2. All unit tests pass.
3. Lint passes; remaining warnings are reviewed and recorded.
4. APK artifact is uploaded only by the verified CI job.
5. The target MT2111 device passes the relevant checklist in `DEVICE_VALIDATION.md`.
6. The PR remains unmerged until the owner reviews the verified APK and results.
