# Jarvis v0.2.0 — implementation roadmap

Base: merged PR #3 on `master`, merge commit `86c3ea997247be69cedb30ecd516e00bd3ecba3b`.
Working branch: `jarvis/v0.2.0`.
Version: `0.2.0` / versionCode `2`.

## Current status

- Feature inventory and future scope are now reconciled in `docs/FEATURE_AUDIT_V0.2.0.md` and `docs/MASTER_FUTURE_FEATURES.md`.
- Existing routines, memory/task history, provider profiles, local model runtime, and boot prompt behavior were found in source; do not re-implement them as if absent.
- Current user-facing v0.2.0 release is not ready. The CI run associated with the earlier source commit was cancelled before tests/lint completed; a later CI run is in progress on an earlier documentation commit. Verify CI on the exact release commit.
- No physical-device acceptance has been recorded. OnePlus 9RT MT2111 / Android 14 remains the primary device target, not a passed test.

## P0 — correctness and release safety

- [x] Reconcile current source inventory and future scope in the audit/future-scope documents.
- [ ] Verify post-merge master CI on merge commit `86c3ea997247be69cedb30ecd516e00bd3ecba3b`.
- [ ] Add service-boundary tests proving ordinary chat works when Accessibility is absent and phone-control reports a typed unavailable state rather than crashing. Existing `PhoneAgentAccessibilityGateTest` covers the PhoneAgent unavailable boundary only; it is not full service-level chat proof.
- [ ] Review and resolve or explicitly document actionable lint warnings from a completed exact-commit CI run.
- [ ] Validate release workflow/signing behavior; never call an unsigned debug APK a release build.
- [ ] Add regression coverage for runtime permission revocation, Accessibility service disconnect/reconnect and sensitive-action confirmation expiry/reuse. Existing action-confirmation tests cover single-use/mismatch behavior; expiry and service reconnect still need evidence.

## P1 — voice and device reliability

- [ ] Verify Hindi TTS and Android on-device Hindi recognition with and without the Hindi offline pack; show a clear push-to-talk/typed fallback.
- [ ] Evaluate bundled Hindi ASR feasibility; do not claim offline Hindi recognition until a model is bundled, licensed, integrity-pinned and tested.
- [ ] Test microphone foreground-service lifecycle, notification permission, screen lock, process death and restart.
- [ ] Test wake-word false positives/negatives, noisy-room behavior and battery cost.
- [ ] Test local model download, checksum verification, startup, repeated inference, low storage, memory and thermal behavior.

## P2 — consolidated future feature scope

- [ ] Persistent, searchable, multi-conversation chat transcripts with per-chat context isolation, retention controls, export and delete.
- [ ] First-party in-app web retrieval with source citations, timestamps and network/privacy controls.
- [ ] Scheduled reminders/routines. Existing saved routines are multi-step sequences, not a timed scheduler.
- [ ] Complete user-facing data export/delete workflow across every stored data class.
- [ ] Improve multi-step agent recovery and task progress visibility after process death.
- [ ] Optional integrations only with least-privilege access, secure token storage and clear disconnect controls.

## Device acceptance matrix

- [ ] OnePlus MT2111 / Android 14 (primary handset).
- [ ] Pixel or Motorola reference device.
- [ ] Samsung One UI device.
- [ ] Xiaomi/Redmi device.
- [ ] Oppo/Realme/Vivo family device.
- [ ] Representative Android API levels 26, 30, 33, 34 and current supported API in emulator/CI where available.

## Release gate

A release candidate requires green CI on the exact source commit, reviewed lint/security findings, a verified APK, release-signing validation, no critical privacy/sensitive-action defect, and recorded physical-device acceptance. Passing an emulator is not physical-device certification.

## Verified source findings

- `VoiceInput.kt` bundles English sherpa-onnx command ASR (`streaming-zipformer-en-kroko`), not Hindi.
- `CommandListener.kt` supports BCP-47 tags such as `hi-IN`; on-device Hindi requires Android 12+ and an installed on-device recognition service/language pack.
- `JarvisService.kt` routes Hindi/offline selections to the on-device recognizer path; this is source routing only, not proof a Hindi pack is installed.
- `SystemVoice.kt` checks TTS locale availability and reports an error if voice data is missing. Hindi TTS varies by device.
- `Voice.kt` uses Android system TTS for Hindi; bundled Kokoro voices are not Hindi.
- `VoiceInputLifecycleTest.kt` tests worker ownership, stop timeout, release preventing restart, and normal restart. These are deterministic worker-seam tests, not physical microphone tests.
- `VoiceInput.kt` checks `RECORD_AUDIO` before opening `AudioRecord`, reports missing permission, and has bounded retry behavior for transient mic failures.
- `JarvisService.onDestroy` releases VoiceInput, cancels Android speech recognition, and shuts down the speaker through guarded cleanup.
- `Routines.kt` and `RoutinesActivity.kt` implement saved multi-step routines with preview, edit, save, delete, run and partial-failure continuation.
- `MemoryStore.kt` implements SQLite notes, aliases, task history, replay steps, export and clear operations. This is not a persistent multi-chat transcript store.
- `BootReceiver.kt` notifies the user to reopen Jarvis after reboot; it does not bypass Android 14+ microphone foreground-service startup restrictions.

These are source/test inventory findings only. They do not establish device-level acceptance.
