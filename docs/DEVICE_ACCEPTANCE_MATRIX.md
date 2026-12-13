# Jarvis Device Acceptance Matrix

## Purpose

This document is the release gate for real Android-device behavior. A green GitHub Actions run or a generated APK is not evidence that a feature works on a physical phone. Every result below must be recorded against the exact app commit, APK SHA-256, device model, Android build, and test date.

## Result vocabulary

- **PASS**: the complete acceptance procedure was performed on the named physical device and all expected results were observed.
- **FAIL**: the procedure was performed and at least one expected result did not occur.
- **BLOCKED**: a prerequisite (permission, model, language pack, account, or device capability) prevented the test.
- **NOT RUN**: no physical-device evidence exists. Never convert this to PASS based on emulator or CI results.

## Release-blocking acceptance tests

| ID | Area | Required physical-device evidence | Current status |
|---|---|---|---|
| D-01 | Clean install / upgrade | Install signed APK from a clean state; upgrade from previous supported version without losing user data; launch and restart successfully | NOT RUN |
| D-02 | Permissions | Verify microphone, notifications, foreground-service and optional Accessibility permission flows; deny/revoke each and confirm safe recovery | NOT RUN |
| D-03 | Foreground microphone | Start wake-word service; verify persistent notification; screen-off, screen-on, app background and service restart behavior | NOT RUN |
| D-04 | Wake word | At least 20 deliberate wake attempts in quiet and normal-noise conditions; record misses and false activations | NOT RUN |
| D-05 | English speech | Test app launch, phone commands, names, numbers, follow-up and interruption; record recognizer route and transcript | NOT RUN |
| D-06 | Hindi speech | Test Devanagari Hindi commands and responses; record exact recognizer provider and whether recognition is on-device | NOT RUN |
| D-07 | Hinglish | Test Roman Hinglish and Hindi-English code-switching in the same sentence; verify intent and spoken reply language | NOT RUN |
| D-08 | Offline privacy | With network disabled, verify supported commands work and unsupported tasks fail clearly without silently using cloud/network recognition | NOT RUN |
| D-09 | App launch | Open common installed apps with Accessibility disabled; verify the target app actually reaches foreground | NOT RUN |
| D-10 | Accessibility actions | With explicit user enablement, test read-screen, navigation, tap and type; revoke permission and verify graceful failure | NOT RUN |
| D-11 | Sensitive actions | Verify calls, payments, purchases, transfers, deletion, external sharing/publishing and security/account changes require fresh target-bound confirmation; test stale, mismatched and repeated approvals | NOT RUN |
| D-12 | WhatsApp ordinary messaging | With a test contact/account, verify voice-open chat, compose and send after the user's explicit spoken command without a second confirmation; ambiguous recipient/content must trigger clarification; verify the sent message is visible | NOT RUN |
| D-17 | Universal app interaction | On representative installed apps, verify voice-open, screen reading, search, scroll, navigation, text entry and completion reporting; record app-specific unsupported controls and failures | NOT RUN |
| D-13 | Audio/TTS | Verify Hindi and English speech output, interruption/stop, audio focus, Bluetooth/headset and volume behavior | NOT RUN |
| D-14 | Battery / OEM policy | Test screen-off listening, battery saver, reboot, app standby and OEM battery optimization behavior; document required user-visible setup | NOT RUN |
| D-15 | Recovery | Force-stop/process death, reboot, permission revocation, network loss and low-memory recovery; confirm no duplicate action | NOT RUN |
| D-16 | Data safety | Verify chat history isolation, deletion, export/retention behavior and that private transcripts are not unexpectedly sent to providers | NOT RUN |

## Device coverage

The first mandatory target is the user's OnePlus 9RT (MT2111), Android 14. Broader compatibility claims require separate physical evidence on representative devices from each target OEM family:

- OnePlus / OxygenOS
- Google Pixel / AOSP-like Android
- Samsung / One UI
- Xiaomi and Redmi / HyperOS or MIUI
- Oppo and Realme / ColorOS or realme UI
- Vivo / Funtouch OS

A result on one model or Android version must not be generalized to all devices in the family. Record exact model and OS build for every run.

## Evidence record template

For each test run, append a dated record containing:

- Git commit SHA:
- APK version and SHA-256:
- Device model / model code:
- Android version and full build number:
- Test date:
- Test IDs executed:
- Result for each ID (PASS / FAIL / BLOCKED / NOT RUN):
- Reproduction steps and logs for failures:
- Screenshots or screen recordings where appropriate (redact personal data):
- Required permissions, model downloads, language packs, or OEM settings:

## Release decision

Do not mark Jarvis as device-ready, publish a production APK, or merge a release candidate until:

1. CI build, unit, lint, and emulator instrumentation checks pass on the exact release commit.
2. All release-blocking tests applicable to the target device are PASS with evidence.
3. Any BLOCKED or NOT RUN item is disclosed; it is not described as working.
4. A signed APK is produced and its SHA-256 and upgrade path are verified.
5. Compatibility statements are limited to device/OS combinations actually tested.

Android background-execution, microphone, accessibility, and OEM power-management rules differ across devices. Therefore, no test matrix can prove a literal 100% guarantee on every Android phone. The enforceable promise is that Jarvis will not be called ready for an untested device or feature.


## Optional advanced-feature acceptance (P2)

These checks become applicable when the corresponding feature PR is merged. They must not be reported as passed before implementation and physical testing.

| ID | Area | Required evidence | Current implementation status |
|---|---|---|---|
| D-18 | Phone Internet Search consent | Fresh install keeps direct in-app retrieval OFF; OFF uses browser handoff; ON retrieves over Wi-Fi and mobile data without an AI provider key; AI Offline mode only uses direct network retrieval after the separate explicit opt-in; user can disable it again | PR #12 exact-head CI #578 passed; MT2111 test pending |
| D-19 | Search-then-AI analysis | With the separate analysis opt-in enabled, verify snippets go only to the selected model route; enabled backup models may also receive them; Offline uses a local model; Auto/Online cloud transfer matches the Settings disclosure; if analysis fails, raw sources remain visible | PR #12 exact-head CI #578 passed; MT2111 test pending |
| D-20 | Scheduled routines | Verify exact trigger time/time zone, reboot recovery, cancellation, duplicate-run prevention, execution history and no repeated irreversible action | NOT IMPLEMENTED |

