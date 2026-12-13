# Jarvis implementation roadmap

Status snapshot: 2026-12-14  
Target acceptance device: OnePlus 9RT (MT2111), Android 14.  
This file is the short execution index. The detailed product scope and acceptance evidence live in:
- [v0.2.0 implementation roadmap](JARVIS_V0.2.0_ROADMAP.md)
- [feature audit](FEATURE_AUDIT_V0.2.0.md)
- [device acceptance matrix](DEVICE_ACCEPTANCE_MATRIX.md)
- [full application audit](FULL_APP_AUDIT.md)

## Merge and verification order

The work is intentionally stacked. Do not retarget child PRs directly to master or merge them out of order.

| Order | PR | Branch | Base | Latest known state at snapshot |
|---|---:|---|---|---|
| 1 | #6 | `jarvis/v0.2.0` | `master` | CI passed; physical-device acceptance remains open |
| 2 | #7 | `jarvis/p0-accessibility-session-recovery` | PR #6 | CI passed |
| 3 | #8 | `jarvis/p0-api-diagnostics` | PR #7 | New CI run pending after diagnostics coverage update |
| 4 | #9 | `jarvis/p0-openai-model-migration` | PR #8 | Previous CI passed; rerun after parent changes required |
| 5 | #10 | `jarvis/p0-provider-model-refresh` | PR #9 | CI rerun pending after unreadable encrypted-key preservation fix |
| 6a | #11 | `jarvis/p1-ultron-single-voice` | PR #10 | Previous CI passed; revalidate after base updates |
| 6b | #12 | `jarvis/p2-phone-internet-search` | PR #10 | Build/unit/lint passed on earlier run; latest full CI pending after explicit opt-in changes |

All PRs are Draft/open/unmerged at this snapshot. PR #11 and #12 are siblings based on PR #10. Merge only after each exact head has green build, unit tests, lint and Android instrumentation, and only in dependency order. A passing child PR does not make its parent safe to merge.

## P0 — first usable, safe Jarvis

- [x] Android app foundation, voice command routing, phone action framework and on-device/cloud model selection exist in source.
- [x] Hindi/Hinglish recognition routing and Android System TTS path exist; Hindi offline recognition still depends on Android's installed on-device Hindi speech pack.
- [x] Sensitive-action confirmation and Accessibility disconnect safeguards have implementation/tests in the stacked PR chain.
- [x] Provider diagnostics and retired-model migration fixes are in PRs #8–#10.
- [ ] Complete OnePlus MT2111 acceptance for clean install, voice, Hindi/Hinglish, local AI, permissions, accessibility and WhatsApp.
- [ ] Verify offline routing and prove no AI/cloud request is made in AI Offline mode; separately test the explicit web-search opt-in.
- [ ] Complete exact-head CI for the whole stacked chain after the latest parent changes.

## P1 — reliability, privacy and one chosen voice

- [x] Credential storage uses Android Keystore-backed encryption; unreadable encrypted profile ciphertext is now preserved during unrelated profile migrations in the updated PR #10 base.
- [x] Screenshots/cloud-memory sharing default to opt-in; sensitive actions require confirmation safeguards.
- [x] PR #11 keeps one Ultron-inspired voice profile and Roman-script Hinglish replies.
- [ ] Verify credential restart/upgrade/key invalidation, backup exclusion, lock-screen privacy, notification denial and permission revocation on MT2111.
- [ ] Verify microphone foreground-service lifecycle, wake-word false positives, background/OxygenOS battery behavior and recovery after process death.
- [ ] Validate actual Hindi voice output. Android System TTS pitch/rate can style delivery but cannot guarantee an exact movie voice timbre.
- [ ] Review actionable lint/security warnings from the final exact-head CI run.

## P2 — advanced capabilities (do not confuse with completed P0)

- [x] PR #12 adds direct phone-network search retrieval without an AI provider key.
- [x] Direct in-app retrieval now requires a separate explicit Phone Internet Search setting, off by default. Browser handoff remains the fallback when the setting is off.
- [ ] Finish PR #12 exact-head emulator instrumentation and test Wi-Fi/mobile data behavior on MT2111.
- [x] PR #12 adds optional search-then-AI analysis behind a second explicit opt-in. AI Offline mode uses only the on-phone model; Auto/Online may send snippets to the selected cloud provider after the Settings disclosure. MT2111 routing tests remain pending.
- [ ] Implement scheduled/time-triggered routines with duplicate-run prevention, cancellation and execution history. Existing saved routines are not a scheduler.
- [ ] Complete searchable multi-chat history and prove context isolation, retention, export and deletion. Existing memory/task history is not automatically a complete chat archive.
- [ ] Improve multi-step agent recovery and progress reporting after app/process interruption.

## Release gate — all required

1. Exact release commit has green Debug APK build, unit tests, lint and Android emulator instrumentation.
2. Actionable lint/security findings are reviewed and recorded.
3. Release signing and upgrade path are verified; a debug APK is not a production release.
4. OnePlus 9RT / MT2111 Android 14 release-blocking device tests are recorded as PASS. BLOCKED and NOT RUN are not PASS.
5. No unresolved critical privacy or sensitive-action defect remains.
6. APK artifact identity and SHA-256 are recorded; the owner reviews the artifact and evidence before production release.

A CI/emulator pass is not physical-device acceptance. No universal 100% compatibility claim is made for all Android OEMs.
