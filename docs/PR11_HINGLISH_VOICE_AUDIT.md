# Jarvis whole-app audit — Hinglish and single-voice update

Audit date: 2026-12-14
Repository: `Javedak47/jarvis`
Review branch: `jarvis/p1-ultron-single-voice`
Pull request: #11
Audit basis: recursive Git tree, current PR diff, current voice/persona/settings/service code, test inventory, Android manifest/build configuration, and the existing full-app and v0.2.0 feature audits.

## Repository inventory

- 312 tracked files in the reviewed tree.
- 104 production Kotlin source files.
- 72 JVM/Robolectric test files.
- Android instrumentation tests are present, but they do not cover every phone-control, microphone, voice or OEM-specific path.
- Existing audit documents were reviewed; some carry older branch/run status and must not be treated as current verification for this PR.

## Changes made in this PR

1. Updated `ReplyLanguageTest` to test the current product requirement: both language settings request natural Roman-script Hinglish and never English-only or formal Hindi-only output. The previous assertion still expected the old English-only/Hindi-Devanagari behavior and caused the latest unit-test failure.
2. Updated Jarvis greetings and short acknowledgements to Hinglish so the first wake greeting and progress acknowledgements do not contradict the chat reply-language rule.
3. Removed the English/Hindi reply-language selector from Assistant settings and fixed the reply language to Hinglish (Hindi + English input understanding remains the intended behavior).
4. Removed an unconditional Kokoro warm-up from Settings because the selected profile is Android System TTS; this avoids loading an unused English voice engine just by opening Settings.
5. Kept a single selectable Ultron-inspired voice profile. Android System TTS remains the Hindi-capable local speech path.

## Important technical limitation

The Android system TTS pitch/rate adjustments can make delivery lower and slower, but they cannot reproduce the exact Ultron movie voice or guarantee the same timbre on every phone. Hindi voice availability and pronunciation depend on the installed Android TTS engine and language data. The OnePlus 9RT must be tested in person before voice quality is accepted.

## Whole-app findings that remain open

| Area | Current source evidence | Remaining validation / work |
|---|---|---|
| Hinglish replies | Shared reply-language instruction is added to chat and PhoneAgent context; settings now keep Hindi/Hinglish mode | Test representative Hindi, Roman Hinglish, mixed English terms, names, URLs and long answers on the actual phone |
| Greeting / acknowledgements | Persona strings now use Hinglish | Confirm spoken output and pronunciation on OnePlus 9RT |
| Voice | One selectable profile; Android TTS Hindi locale, lower pitch and slower rate | Exact Ultron timbre is not guaranteed; physical-device acceptance required |
| AI providers | Multiple providers and encrypted credential storage exist | Provider-owned API keys may incur separate charges; test valid/invalid keys, limits, timeouts and fallback |
| Offline Hindi recognition | Android on-device Hindi recognizer path exists | Requires a compatible Hindi offline speech pack; no bundled Hindi ASR model is claimed |
| Internet search | Current search command hands off to Android search intent | First-party in-app web retrieval with source citations is not implemented |
| Phone control | Accessibility-based observe/action loop and sensitive-action confirmation exist | OnePlus 9RT testing of screen reading, typing, WhatsApp and target-bound approvals is not run |
| Memory / chat | Explicit memory, task history and export exist | Persistent searchable multi-conversation chat transcripts with isolated per-chat context are not implemented |
| Routines | Saved routine steps can be previewed and run | Time-triggered scheduled routines and duplicate-run recovery remain open |
| Privacy / security | Screenshots default off, encrypted credentials, backup exclusions and sensitive-action checks exist | Device checks for permission revocation, key persistence, lock-screen privacy and data deletion are still required |
| Background / wake word | Foreground microphone service and wake-word path exist | Android 14/OxygenOS screen-off, reboot, battery and microphone lifecycle tests are not run |
| Release | CI build/test/lint and emulator workflow exist | Exact-head CI must pass; debug artifact is not a signed production release |

## Latest CI failure and fix

Previous exact-head run #535 built the Debug APK successfully, then failed in Unit Tests and Lint because `ReplyLanguageTest.hindiModeRequestsHindiOrNaturalHinglishReplies` still asserted the obsolete prompt wording. The instrumentation job was skipped because the build job failed.

The test has now been rewritten for the Hinglish-only reply contract, and the same update also covers Hinglish greetings and acknowledgements. A fresh CI run is queued for the updated PR head. No pass is claimed until that run completes successfully.

## Release / merge status

PR #11 remains Draft and unmerged. No production APK has been released. OnePlus 9RT (MT2111, Android 14) physical-device acceptance remains NOT RUN. Do not mark Jarvis ready until the exact PR head passes CI and the relevant device acceptance checklist is completed.
