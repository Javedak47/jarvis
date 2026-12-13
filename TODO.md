# Jarvis — current execution backlog

This backlog follows `docs/IMPLEMENTATION_ROADMAP.md`. The product voice decision is fixed: keep only the Ultron-inspired profile; do not spend priority effort on alternate Kokoro/cloud voices.

## 1. Integration and verification

- [x] PRs #7–#12 integrated into the PR #6 aggregate branch; PR #5 closed as superseded.
- [x] PR #6 aggregate merged to master at `03b53bb9e092090b58c8eb3dacd31fa7cbe480fc`.
- [x] Exact-head aggregate CI Run #580 passed after PR #12 integration.
- [x] Post-merge master CI Run #581 passed: Debug APK, unit tests, lint and Android API 34 instrumentation.
- [ ] Review test/lint reports for remaining actionable warnings and record accepted platform/tooling warnings.
- [ ] Upgrade GitHub Actions to Node 24-compatible major versions; current CI logs warn that setup-java@v4 is deprecated and several actions still target Node 20.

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
- [ ] Validate the single Ultron-inspired Hindi voice on the actual device; exact movie timbre is not guaranteed by Android TTS styling.

## 4. P2 — advanced features

- [ ] Validate Phone Internet Search over Wi-Fi and mobile data; setting must remain off on fresh install.
- [ ] Validate search-then-AI analysis consent: Offline uses local model only; Auto/Online may send results to configured cloud/fallback models only after the second opt-in.
- [ ] Build scheduled routines/reminders with exact triggers, time-zone handling, reboot recovery, cancellation and duplicate-run protection.
- [ ] Finish searchable multi-chat transcripts and per-chat context isolation, retention, export and delete.
- [ ] Improve task recovery/progress reporting after process death and Accessibility interruption.

## 5. Release

- [ ] Verify release signing, APK contents/ABI and SHA-256.
- [ ] Record the MT2111 physical-device matrix; do not infer hardware PASS from emulator CI.
- [ ] Owner reviews the final artifact and evidence before production release.

## Out of current scope

- Alternate voice choices and Kokoro voice optimization. The product requirement is one Ultron-inspired voice profile; Android TTS styling is not an exact voice clone.
