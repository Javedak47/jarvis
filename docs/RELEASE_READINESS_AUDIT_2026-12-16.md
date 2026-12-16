# Jarvis Release Readiness Audit — 2026-12-16

## Scope and evidence

This is an initial repository-side audit, not a declaration that the app is safe or release-ready. It combines:
- Current `master` source inspection.
- GitHub Actions results for open PRs #44, #45 and #46.
- User-provided MobSF and VirusTotal screenshots for `app-arm64-v8a-debug.apk`.

Physical-device acceptance on the OnePlus 9RT / Android 14 is not represented by CI results.

## Confirmed findings

### P0 — Malware alert requires triage (not yet confirmed infection)
- VirusTotal screenshot for bundled `classes2.dex` (496.07 KB; SHA-256 begins `2cd25de12acfbae437ce9f6c09fb17fbb7e02918`) shows Microsoft detection `Trojan:Script/Wacatac.C!ml`.
- Aggregate result shown: 1/60.
- This is a real vendor alert, but a single ML-labelled detection does not establish either malware infection or false positive.
- Required: identify the exact Microsoft engine result, inspect the DEX/classes and dependency provenance, compare against a clean reproducible build, and re-scan the rebuilt APK. Do not suppress the alert or claim malware-free without evidence.

### P1 — Local AI still depends on Termux
- `app/src/main/AndroidManifest.xml` declares `com.termux.permission.RUN_COMMAND` and package visibility for `com.termux`.
- `app/src/main/java/com/jarvis/assistant/ai/LocalServerManager.kt` checks for Termux and sends `com.termux.RUN_COMMAND` to start the local model server.
- `termux/install-termux.sh` configures Termux external-app command execution, a Termux:Boot script, and a model path under the Termux home directory.
- This contradicts a standalone-app goal. Design and implement an embedded/in-app local inference path before removing Termux; do not simply delete the permission or scripts until all call sites and fallback behavior are migrated and tested.

### P1 — Release signing and artifact identity need verification
- `app/build.gradle.kts` configures release signing only when environment variable `JARVIS_KEYSTORE` is present; passwords and alias are also read from environment variables.
- The previously distributed APK is named `app-arm64-v8a-debug.apk`, so it is a debug variant, not a production release.
- CI reports a successful minified release assemble step, but that alone does not prove the APK is signed with the intended production certificate.
- Required: verify the release workflow secret wiring, inspect APK signing certificate, assert `debuggable=false`, verify minification/resource shrinking, and publish a clearly labelled release artifact. Preserve signing-key continuity for upgrades.

### P1 — Accessibility service has broad capabilities
- `accessibility_service_config.xml` enables retrieval of window content, interactive windows, view IDs, gestures, screenshots, and several window/click events.
- This may be required for phone-control features, but it is highly sensitive.
- Required: document purpose and consent; minimize event/content/screenshot capabilities to the feature's actual needs; ensure data is not uploaded or logged unnecessarily; add explicit user-visible controls and tests.

### P2 — Permission minimization review
Manifest declares microphone, notifications, contacts, call, phone state, exact alarm, boot receiver, battery-optimization exemption request, wake lock, network state and alarm permissions.
- Validate each permission against a concrete feature and runtime consent flow.
- Remove unused permissions; retain optional telephony feature declaration so non-phone devices remain installable.
- Exact alarm and battery-optimization requests should be contextual and optional.

### P2 — Android compatibility and packaging
- Current Gradle config: minSdk 26, targetSdk 35, compileSdk 35.
- ABI splits include `arm64-v8a`, `armeabi-v7a`, and `x86_64`; universal APK generation is disabled.
- Required: test install/update paths and native-library availability on each advertised ABI. Publish separate ABI APKs or an Android App Bundle with clear install guidance.

## Existing pull requests — checked 2026-12-16

| PR | Topic | State | Latest observed CI |
|---|---|---|---|
| #44 | OpenAI-compatible loopback provider options | Open, not merged | Build + Unit Tests + Lint and API 34 instrumentation succeeded |
| #45 | Gated web search agent tool | Open, not merged | Build + Unit Tests + Lint and API 34 instrumentation succeeded |
| #46 | Safe text-only webpage reader | Open, not merged | Build + Unit Tests + Lint and API 34 instrumentation succeeded |

These PRs are separate feature branches. Do not merge them solely because CI is green; review their diffs and dependencies, then perform physical-device acceptance.

## Required remediation order

1. P0: investigate Microsoft DEX detection and reproduce the APK from a trusted clean build.
2. P1: remove the Termux requirement by implementing and validating an in-app local runtime; retain safe offline routing.
3. P1: verify production signing, release flags, artifact provenance and upgrade compatibility.
4. P1: harden and minimize Accessibility data collection and action boundaries.
5. P2: permission minimization, ABI packaging and Android-version compatibility.
6. Complete PR #44–#46 review and device acceptance before merge.
7. Run a documented OnePlus 9RT / Android 14 acceptance suite: Hindi/English/Hinglish ASR/TTS, wake word, background microphone lifecycle, Accessibility consent and phone actions, offline local inference, online providers, network loss, battery/background behavior, install/update/uninstall.

## Release gate

Release remains **BLOCKED** until the P0 alert is resolved with evidence, release signing is verified, all P1 items are addressed, required automated checks pass, and physical-device acceptance evidence is recorded. CI success is not proof of real-device behavior or malware-free status.
