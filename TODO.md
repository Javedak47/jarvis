# Jarvis — current execution backlog

This backlog follows `docs/IMPLEMENTATION_ROADMAP.md`. The product voice decision is fixed: keep only the Ultron-inspired profile; do not spend priority effort on alternate Kokoro/cloud voices.

## 1. Final aggregate verification

- [ ] Run final exact-head CI on PR #6 aggregate branch after PR #12 integration: Debug APK, unit tests, lint and Android API 34 instrumentation.
- [ ] Review the test reports and actionable lint/security warnings from that exact head.
- [x] PRs #7–#12 integrated into PR #6 aggregate branch; PR #5 closed as superseded.
- [ ] Merge PR #6 to master only after the aggregate CI is green.

## 2. P0 — OnePlus 9RT / Android 14 acceptance

- [ ] Clean install and upgrade; confirm onboarding and no mandatory paid API/voice key for local TTS.
- [ ] Hindi/Hinglish speech recognition online and offline; record whether Android's Hindi offline pack is installed.
- [ ] Hindi TTS spoken output, interruption, audio focus and screen-off behavior.
- [ ] Local model download, checksum, startup, first/repeated inference, storage, memory and thermal behavior.
- [ ] AI Online/Auto/Offline transitions; verify Offline never silently calls cloud AI.
- [ ] Accessibility connect/disconnect/reconnect, harmless navigation, typing and WhatsApp test account.
- [ ] Sensitive send/call/delete/payment actions require fresh confirmation for the exact recipient/target/content.
- [ ] Microphone permission, notification denial, Android 14 foreground-service behavior, force-stop and reboot recovery.

## 3. P1 — privacy and reliability

- [ ] Credential encryption across restart, upgrade, backup/restore and Keystore invalidation.
- [ ] Confirm screenshots and cloud memory sharing stay off unless explicitly enabled.
- [ ] Lock-screen privacy, notification exposure, permission revocation and Accessibility disconnect recovery.
- [ ] Wake-word false positives/false negatives and battery use on MT2111.
- [ ] Review actionable lint/security findings and record accepted platform-policy warnings.
- [ ] Validate the single Ultron-inspired Hindi voice on the actual device; exact movie timbre is not guaranteed by Android TTS styling.

## 4. P2 — advanced features

- [ ] Validate Phone Internet Search over Wi-Fi and mobile data; setting must remain off on fresh install.
- [ ] Validate search-then-AI analysis consent: Offline uses local model only; Auto/Online may send results to configured cloud/fallback models only after the second opt-in.
- [ ] Build scheduled routines/reminders with exact triggers, time-zone handling, reboot recovery, cancellation and duplicate-run protection.
- [ ] Finish searchable multi-chat transcripts and per-chat context isolation, retention, export and delete.
- [ ] Improve task recovery/progress reporting after process death and Accessibility interruption.

## 5. Release

- [ ] Green CI on exact aggregate release SHA: build, unit tests, lint and Android instrumentation.
- [ ] Verify release signing, APK contents/ABI and SHA-256.
- [ ] Record the MT2111 physical-device matrix; do not infer hardware PASS from emulator CI.
- [ ] Owner reviews the final artifact and evidence before production release.

## Out of current scope

- Alternate voice choices and Kokoro voice optimization. The product requirement is one Ultron-inspired voice profile; Android TTS styling is not an exact voice clone.
