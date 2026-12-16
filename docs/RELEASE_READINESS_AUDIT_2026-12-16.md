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

### P1 — Embedded Local AI exists, but standalone operation is not yet proven
- `AiRouter.kt` constructs a built-in Qwen profile from `EmbeddedRuntime` when `embeddedRuntimeEnabled` is true and the native binary is supported. This is an existing in-app runtime; it is incorrect to say the repository has no embedded runtime.
- `EmbeddedRuntime.kt` launches `libllama_server.so` from the app's native library directory, downloads a GGUF model into app-private storage, and uses a filesystem Unix socket with peer-UID validation. This is materially different from the optional Termux server.
- The legacy Termux path remains in `LocalServerManager.kt`, `Settings.kt`, the manifest permission/package query, and `termux/install-termux.sh`. It can still be used for user-configured loopback model profiles. Its presence alone does not prove that the built-in Qwen path requires Termux.
- The built-in runtime is gated by the packaged binary being present and supported. Repository source inspection does not prove that the tested APK contains a working executable for each advertised ABI, that Android permits it to launch on target devices, or that inference completes without Termux.
- `GgufDownloader` checks GGUF header, size, HTTPS redirects, and a SHA-256 when one is supplied by the app/server; it stores and rechecks a local SHA-256 marker. The configured model URLs do not pin a known expected SHA-256 in `RuntimeConfig`, so independent model provenance/integrity pinning remains a review item.
- Required: verify the actual APK's native entries and ELF ABI; test first-run model download, resume, checksum path, binary launch, local inference, memory use, app process death/restart, and offline operation after download on OnePlus 9RT / Android 14. Only after confirming built-in runtime coverage should legacy Termux permissions, settings, and scripts be deprecated or removed.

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
2. P1: validate the existing EmbeddedRuntime end-to-end without Termux; pin/verify model provenance and native binary ABI; then decide whether legacy Termux integration can be removed safely.
3. P1: verify production signing, release flags, artifact provenance and upgrade compatibility.
4. P1: harden and minimize Accessibility data collection and action boundaries.
5. P2: permission minimization, ABI packaging and Android-version compatibility.
6. Complete PR #44–#46 review and device acceptance before merge.
7. Run a documented OnePlus 9RT / Android 14 acceptance suite: Hindi/English/Hinglish ASR/TTS, wake word, background microphone lifecycle, Accessibility consent and phone actions, offline local inference, online providers, network loss, battery/background behavior, install/update/uninstall.

## Release gate

Release remains **BLOCKED** until the P0 alert is resolved with evidence, release signing is verified, all P1 items are addressed, required automated checks pass, and physical-device acceptance evidence is recorded. CI success is not proof of real-device behavior or malware-free status.
