# Jarvis v0.2.0 — implementation roadmap

Base: merged PR #3 on `master`, merge commit `86c3ea997247be69cedb30ecd516e00bd3ecba3b`.
Working branch: `jarvis/v0.2.0`.
Version: `0.2.0` / versionCode `2`.

## v0.2.0 goals

Ship a reliable, permission-respecting assistant across supported Android devices. Core chat must remain functional without Accessibility. Phone automation is optional and must honor Android/OEM security restrictions.

## P0 — correctness and release safety

- [ ] Reconcile the audit and compatibility docs with the merged source and current CI.
- [ ] Verify post-merge master CI on the merge commit.
- [ ] Add service-boundary tests proving ordinary chat works when Accessibility is absent and phone-control reports a typed unavailable state rather than crashing.
- [ ] Review and resolve or explicitly document actionable lint warnings.
- [ ] Validate release workflow/signing behavior; never call an unsigned debug APK a release build.
- [ ] Add regression coverage for permission revocation, service disconnect/reconnect and sensitive-action confirmation expiry/reuse.

## P1 — voice and device reliability

- [ ] Verify Hindi TTS and Android on-device Hindi recognition with and without the Hindi offline pack; show a clear push-to-talk/typed fallback.
- [ ] Evaluate bundled Hindi ASR feasibility; do not claim offline Hindi recognition until a model is bundled, licensed, integrity-pinned and tested.
- [ ] Test microphone foreground-service lifecycle, notification permission, screen lock, process death and restart.
- [ ] Test wake-word false positives/negatives, noisy-room behavior and battery cost.
- [ ] Test local model download, checksum verification, startup, repeated inference, low storage, memory and thermal behavior.

## P2 — requested capability expansion

- [ ] First-party in-app web retrieval with source citations and clear network/privacy controls.
- [ ] Scheduled routines with explicit opt-in, Android scheduling constraints, cancellation and duplicate-action prevention.
- [ ] Full conversation persistence/search only after defining retention, deletion, export and cloud-sharing controls.
- [ ] Improve multi-step agent recovery and task progress visibility.

## Device acceptance matrix

- [ ] OnePlus MT2111 / Android 14 (primary handset).
- [ ] Pixel or Motorola reference device.
- [ ] Samsung One UI device.
- [ ] Xiaomi/Redmi device.
- [ ] Oppo/Realme/Vivo family device.
- [ ] Representative Android API levels 26, 30, 33, 34 and current supported API in emulator/CI where available.

## Release gate

A release candidate requires green CI on the exact source commit, reviewed lint/security findings, a verified APK, release-signing validation, no critical privacy/sensitive-action defect, and recorded physical-device acceptance. Passing an emulator is not physical-device certification.

## Source inspection findings (verified on v0.2.0 branch)

- `VoiceInput.kt` defines the bundled sherpa-onnx command ASR model as English (`streaming-zipformer-en-kroko`). Do not describe that bundled ASR model as Hindi-capable.
- `CommandListener.kt` supports BCP-47 language tags such as `hi-IN`, and exposes both the general Android recognizer path and an explicit `listenOnDevice(language)` path. The latter requires Android 12+ and an installed on-device recognition service/language pack.
- `JarvisService.kt` routes Hindi/offline selections to the on-device recognizer path. This is a source-level routing check; it does not prove a Hindi pack is installed.
- `SystemVoice.kt` checks requested TTS locale availability and reports an explicit error if voice data is missing; physical Hindi TTS availability still varies by device.
- `Voice.kt` notes Kokoro's bundled voices are not Hindi voices and selects Android system TTS for Hindi.

## Microphone lifecycle source review (verified on v0.2.0 branch)

- `VoiceInputLifecycleTest.kt` already tests that a timed-out stop cannot start a second worker while the old worker remains alive, release prevents restart, and a normally stopped worker can restart. These are deterministic worker-seam tests, not physical microphone tests.
- `VoiceInput.kt` checks `RECORD_AUDIO` before opening `AudioRecord`; if permission is absent it reports `no_permission` and exits the mic loop. It reports blocked/failed microphone states and attempts bounded reconnects for transient failures.
- `JarvisService.kt` maps missing permission and Android-blocked microphone states to user-visible status messages. Its `onDestroy` path releases VoiceInput, cancels Android speech recognition, and shuts down the speaker through guarded cleanup.
- Not verified: runtime permission revocation on a real device, Android process death/restart, OEM battery restrictions, foreground-service behavior while screen-locked, or notification-permission edge cases. Keep the related P1 checklist open until those tests are performed.

These findings are code inspection and automated-test inventory only; they do not establish device-level acceptance.
