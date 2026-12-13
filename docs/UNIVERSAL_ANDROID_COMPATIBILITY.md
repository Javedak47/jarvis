# CURRENT IMPLEMENTATION STATUS — 2026-12-13

PR #3 has been merged into `master` (merge SHA `86c3ea997247be69cedb30ecd516e00bd3ecba3b`). Its exact PR head passed CI Run #420, including build, unit tests, lint and API 34 x86_64 instrumentation. Post-merge master CI Run #421 was still running at the time of this update.

This document remains a compatibility target matrix, not proof that all listed devices passed. OnePlus MT2111 / Android 14 and other physical OEM devices still require hands-on acceptance. Android Restricted Settings, Accessibility and microphone restrictions must never be bypassed; core chat must remain usable without Accessibility.

---

# Universal Android compatibility plan

Date: 2026-12-13  
Repository: `Javedak47/jarvis`  
Target: make Jarvis usable across Android phones, not just the development handset.

## Product promise

Jarvis should install and provide its core assistant experience across supported Android devices. Do not promise identical phone-control behavior on every OEM: Android version, OEM background policies, accessibility implementation, microphone restrictions, installed speech services and hardware differ.

## Compatibility tiers

### Tier 1 — Core assistant (must work without Accessibility)
- App launch, onboarding and settings.
- AI chat through configured cloud or local model.
- Conversation history and explicit memory features.
- Android System Text-to-Speech where a compatible voice is installed.
- Manual text input and clear model/network error handling.
- No Accessibility permission required for ordinary chat.

### Tier 2 — Voice assistant (device/service dependent)
- Microphone foreground service with visible notification and explicit user start.
- Android speech recognition / installed offline language packs.
- Wake-word engine only where runtime, microphone and battery constraints permit.
- Graceful fallback to push-to-talk or typed chat when speech services are missing or blocked.
- Never silently start microphone capture at boot.

### Tier 3 — Phone automation (opt-in and permission dependent)
- Use Android AccessibilityService only after the user enables it in system settings.
- Detect service availability at runtime and show a clear, OEM-neutral explanation.
- If unavailable, keep Tier 1 and supported Tier 2 functions usable.
- Require explicit confirmation for sensitive actions and verify the resulting screen.
- Do not attempt to bypass Restricted Settings, OEM security prompts, or user consent.
- Provide a capability-specific fallback rather than failing the whole assistant.

## Device and Android test matrix

Run automated build/unit/lint checks on every change. Add emulator/API coverage where CI images are available, then test representative physical devices.

| Platform family | Minimum acceptance target |
|---|---|
| Android 8–10 | Install, onboarding, chat, permissions and service lifecycle |
| Android 11–12 | Scoped storage, speech, foreground service and Accessibility |
| Android 13 | Notification permission and Restricted Settings behavior |
| Android 14 | Foreground service types, microphone restrictions and Restricted Settings |
| Android 15+ | Latest platform behavior and background/foreground service changes |
| Samsung One UI | Core chat, TTS, mic lifecycle, battery/background behavior, Accessibility |
| OnePlus OxygenOS | Core chat, TTS, mic lifecycle, battery/background behavior, Accessibility |
| Xiaomi/Redmi HyperOS/MIUI | Core chat, autostart/background behavior, mic, Accessibility |
| Oppo/Realme/Vivo | Core chat, background restrictions, mic, Accessibility |
| Motorola/Pixel | Core chat, standard Android service/permission behavior |

This matrix is a target plan, not a claim that all devices have already passed.

## Engineering requirements

1. Define a runtime capability model: `CHAT`, `TTS`, `SPEECH_RECOGNITION`, `WAKE_WORD`, `ACCESSIBILITY_CONTROL`, `LOCAL_MODEL`.
2. Resolve capabilities at runtime; never infer them only from manufacturer/model strings.
3. Separate core chat routing from phone automation. Ordinary conversational prompts must never require Accessibility.
4. Gate every phone-control action on a live Accessibility service check; return a typed unavailable result.
5. Keep permissions opt-in and explain why each is needed at the point of use.
6. Avoid OEM-specific settings deep links unless tested and verified for that OS version; always provide a generic manual fallback.
7. Add tests for missing/revoked permissions, service disconnect/reconnect, no speech engine, offline Hindi pack absent, and process restart.
8. Collect diagnostics only with user consent; do not upload screen text, messages, audio or contact data.

## Release acceptance

A device is accepted only after:
- fresh install and onboarding;
- core chat succeeds with Accessibility disabled;
- typed input and reply delivery work;
- TTS and speech behavior are tested or a clear fallback is shown;
- denied/revoked permissions do not crash or block core chat;
- phone control remains unavailable without system approval and clearly explains why;
- battery/background behavior and process recovery are checked;
- sensitive actions remain confirmation-gated.

## Automated capability test coverage

`DeviceCapabilitiesTest` runs under Robolectric on API 34 and currently checks:
- fresh install reports no configured chat, speech recognition, wake-word, phone-control or local-model readiness;
- a valid cloud model profile enables chat even when microphone permission and Accessibility are unavailable;
- a cloud profile missing its required API key is not reported as chat-ready.

These tests validate capability reporting, not successful provider/network calls or physical-device behavior.

### Chat-versus-phone routing regression tests

`TaskRoutingRegressionTest` now covers ordinary Hindi/English questions, Hindi explanation requests and greetings as conversation requests, while app, messaging, notification, screen and media commands remain outside the conversation route. This locks down the classifier boundary. `ModelTaskDispatchTest` additionally exercises the exact dispatch helper now called by `JarvisService.runModelTask()`: CHAT invokes only the chat callback and PHONE invokes only the phone callback. This proves callback isolation at the dispatch boundary; it does not instantiate the Android service or mock `PhoneAgent` construction. Full service instrumentation and physical-device checks remain pending.

## Current baseline and honest status

The current PR #3 source has separate CHAT and PHONE task paths in `JarvisService.kt`, with a separately tested dispatch boundary. Ordinary conversation is routed to `runChatTask()`; phone tasks use `PhoneAgent`. Exact head `b21902e14ecbacc1df22403e8121c37e50ba45b4` passed PR CI Run #417, including build, unit tests, lint and API 34 x86_64 instrumentation. Physical-device and broader API/OEM verification remain required.

The app currently targets Android API 35 with minSdk 26 (Android 8.0). That does not mean all Android 8+ devices are already validated. API/OEM support must be established through the matrix above.

## Immediate implementation sequence

- P0: extend regression coverage to prove chat works without Accessibility and phone-control requests fail gracefully at the Android service boundary.
- P0: add runtime capability diagnostics and make the UI distinguish unavailable phone control from a broken app.
- P1: exercise API 26/28, 30, 33, 34 and current API emulator images in CI where feasible.
- P1: conduct physical tests across at least Pixel/Motorola, Samsung, OnePlus and one Xiaomi/Redmi device family.
- P2: document known OEM-specific limitations and provide per-capability fallback behavior.

No merge or release certification is implied by this plan.
