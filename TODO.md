# Jarvis — current execution backlog

This backlog follows `docs/IMPLEMENTATION_ROADMAP.md`. The single-voice product decision is fixed: keep only the Ultron-inspired profile; do not spend priority effort on alternate Kokoro/cloud voices.

## 1. Close the stacked PR verification chain

- [ ] PR #6 → #7 → #8 → #9 → #10 in dependency order; do not merge around a failed parent.
- [ ] PR #8: complete fresh CI after adding actionable HTTP 429, provider 5xx and timeout guidance/tests.
- [ ] PR #10: complete fresh Android instrumentation after preserving unreadable encrypted credentials during unrelated profile migrations.
- [ ] PR #11: rerun exact-head CI after PR #10 base synchronization; confirm the single voice and Hinglish requirements remain intact.
- [ ] PR #12: finish exact-head Android instrumentation after the explicit Phone Internet Search opt-in and Settings UI changes.
- [ ] Keep PR #11 and #12 as sibling follow-ups to PR #10; merge neither before their base chain is accepted.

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

## 4. P2 — advanced features

- [ ] Validate Phone Internet Search over Wi-Fi and mobile data; setting must remain off on fresh install.
- [ ] Validate the optional search-then-AI-analysis flow on MT2111: Offline must use the local model only; Auto/Online cloud transfer must match the explicit Settings opt-in and disclosure.
- [ ] Build scheduled routines/reminders with exact triggers, cancellation and duplicate-run protection.
- [ ] Finish searchable multi-chat transcripts and per-chat context isolation, retention, export and delete.
- [ ] Improve task recovery/progress reporting after process death and Accessibility interruption.

## 5. Release

- [ ] Green CI on exact release SHA: build, unit tests, lint and Android instrumentation.
- [ ] Verify release signing, APK contents/ABI and SHA-256.
- [ ] Record the MT2111 physical-device matrix; do not infer hardware PASS from emulator CI.
- [ ] Owner reviews the final artifact and evidence before production release.

## Out of current scope

- Alternate voice choices and Kokoro voice optimization. The product requirement is one Ultron-inspired voice profile; Android TTS styling is not an exact voice clone.
