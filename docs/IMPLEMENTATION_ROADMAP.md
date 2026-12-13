# Jarvis implementation roadmap

Status snapshot: 2026-12-14  
Target acceptance device: OnePlus 9RT (MT2111), Android 14.  
This file is the execution index. Detailed scope and evidence live in:
- [v0.2.0 implementation roadmap](JARVIS_V0.2.0_ROADMAP.md)
- [feature audit](FEATURE_AUDIT_V0.2.0.md)
- [device acceptance matrix](DEVICE_ACCEPTANCE_MATRIX.md)
- [full application audit](FULL_APP_AUDIT.md)

## Current integration state

- PR #6 (`jarvis/v0.2.0`) is the single aggregate PR against `master`.
- PRs #7–#12 have been merged into the PR #6 aggregate branch in dependency order. They are integrated into the aggregate branch, not yet into `master`.
- PR #5, the old divergent voice-stability draft, is closed as superseded. Its safe recognizer/voice lifecycle, KVM, Maven mirror, microphone-permission and GGUF integrity improvements are already present in the aggregate branch. Its test that cleared the shared production preferences namespace was intentionally not copied; the current instrumentation tests use isolated UUID-named preferences.
- Final exact-head CI for the aggregate branch after PR #12 integration is required before PR #6 can merge to `master`.
- CI/emulator success does not prove behavior on the physical MT2111 device.

## P0 — first usable, safe Jarvis

- [x] Android app foundation, voice command routing, phone action framework and on-device/cloud model selection.
- [x] Hindi/Hinglish recognition routing and Android System TTS path. Offline Hindi recognition still depends on Android's installed Hindi speech pack.
- [x] Accessibility disconnect/session recovery and sensitive-action confirmation safeguards.
- [x] Provider diagnostics, retired-model migration, encrypted-credential preservation and documented Groq model replacements.
- [ ] Complete OnePlus MT2111 acceptance for clean install, voice, Hindi/Hinglish, local AI, permissions, Accessibility and WhatsApp.
- [ ] Verify AI Offline never silently calls a cloud AI endpoint.

## P1 — reliability, privacy and one chosen voice

- [x] Android Keystore-backed credential encryption; unreadable encrypted credentials survive unrelated profile migrations.
- [x] Screenshots and cloud-memory sharing default to opt-in; sensitive actions require confirmation safeguards.
- [x] PR #11 single Ultron-inspired voice profile and natural Roman-script Hinglish replies; alternate voice choices removed.
- [x] Voice recognizer/model load and release lifecycle hardening is integrated.
- [ ] Verify credential restart/upgrade/key invalidation, backup exclusion, lock-screen privacy, notification denial and permission revocation on MT2111.
- [ ] Verify microphone foreground-service lifecycle, wake-word false positives, background/OxygenOS battery behavior and recovery after process death.
- [ ] Validate actual Hindi voice output. Android System TTS pitch/rate can style delivery but cannot guarantee an exact movie voice timbre.

## P2 — advanced capabilities

- [x] Phone Internet Search uses the phone's Wi-Fi/mobile data without an AI provider key; its direct in-app setting is OFF by default.
- [x] Optional search-then-AI analysis has a second explicit opt-in, OFF by default. AI Offline uses the local model; Auto/Online may send snippets to configured cloud models and enabled fallbacks, as disclosed in Settings. If analysis fails, retrieved sources remain visible.
- [ ] Complete MT2111 Wi-Fi/mobile-data and local/cloud analysis routing tests for D-18/D-19.
- [ ] Implement scheduled/time-triggered routines with time-zone handling, reboot recovery, cancellation, duplicate-run prevention and execution history. Current routines support create/edit/delete/preview/immediate execution, not scheduling.
- [ ] Improve multi-step agent recovery and progress reporting after app/process interruption.
- [ ] Complete searchable multi-chat history/context isolation and verify retention, export and deletion.

## Release gate — all required

1. Exact aggregate release commit has green Debug APK build, unit tests, lint and Android emulator instrumentation.
2. Actionable lint/security findings are reviewed and recorded.
3. Release signing and upgrade path are verified; a debug APK is not a production release.
4. OnePlus 9RT / MT2111 Android 14 release-blocking device tests are recorded as PASS. BLOCKED and NOT RUN are not PASS.
5. No unresolved critical privacy or sensitive-action defect remains.
6. APK artifact identity and SHA-256 are recorded; the owner reviews the artifact and evidence before production release.

A CI/emulator pass is not physical-device acceptance. No universal 100% compatibility claim is made for all Android OEMs.
