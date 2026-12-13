# Jarvis — consolidated future feature scope

Status: planning baseline only. Items in this document are NOT implemented unless explicitly marked existing and verified in source. Work is intended for one coordinated release candidate, with small internal commits and CI checks per change-set. Do not merge or publish an APK until the complete release gate passes.

## Product principles

- Core chat and typed input remain usable without Accessibility, microphone access, or optional device integrations.
- All Android permissions are requested only when the user invokes the related capability. Never bypass Android/OEM restrictions.
- Phone actions that affect other people, data, accounts, money, or device settings require clear previews and explicit user confirmation.
- Default to on-device processing where practical. Clearly label network use, model downloads, retention, and any cloud processing.
- No paid API or mandatory subscription dependency. Optional external providers must be replaceable and disclose costs/keys.
- Support a broad Android compatibility target, but only claim devices/API levels that have actually passed the acceptance matrix.

## Existing capabilities verified by source inspection (not device-certified)

- Android app with chat/task routing and separate CHAT vs PHONE dispatch boundary.
- Multiple AI provider profiles, encrypted model credentials, local embedded runtime, and Termux local-server option.
- SQLite-backed memory, aliases, corrections, task history, export/clear functions, and task replay.
- User-created routines with preview/save/delete/run and partial-failure continuation (not a full timed scheduler).
- Optional Accessibility-backed phone control, sensitive-action classification, and single-use action confirmation.
- VoiceInput worker lifecycle guards and deterministic worker-seam tests; foreground microphone service checks RECORD_AUDIO and handles Android foreground-start rejection.
- Android speech recognition routing, including a Hindi/offline on-device recognition path where the device provides the required service and language pack.
- Hindi text-to-speech uses Android system TTS; availability depends on installed system voice data.
- BootReceiver prompts the user to reopen Jarvis after reboot rather than bypassing Android microphone foreground-service restrictions.
- More complete current-vs-missing feature inventory: [FEATURE_AUDIT_V0.2.0.md](FEATURE_AUDIT_V0.2.0.md).

## Consolidated feature scope

### A. Core assistant and conversations
- Conversation history with per-conversation isolation, search, rename, archive, export, and delete.
- User-controlled local-first storage, retention settings, backup/export controls, and clear cloud-sync disclosure if ever added.
- Streaming responses, stop/regenerate, copy/share, attachments, and recoverable error states.
- Context controls: new chat, clear context, per-chat memory, and visible source of remembered context.
- Reliable task progress, cancellation, retry, and recovery after app/process recreation.

### B. Voice and accessibility
- Push-to-talk and typed fallback on every supported device.
- Hindi and English recognition with capability detection; explicit online/offline labels and no silent fallback.
- Hindi TTS capability detection, voice-data guidance, interruption, playback controls, and typed fallback.
- Foreground-service lifecycle: permission grant/revoke, notification denial, screen lock, background restrictions, task removal, process death, reboot, stop/restart, and OEM battery behavior.
- Optional wake word with user opt-in, visible mic status, false-trigger controls, noise testing, and battery measurements.
- Downloadable ASR/TTS models only with licensing review, checksum/signature validation, storage checks, rollback, and uninstall cleanup.

### C. Phone control and automation
- Accessibility onboarding that explains the exact permission and never attempts to bypass restricted settings.
- Per-action capability checks and typed "unavailable / permission missing / target not found / user confirmation required" results.
- Preview-before-action and time-limited, single-use confirmations for sensitive actions.
- Allowlist/denylist controls, emergency stop, audit history, undo where Android/app APIs permit, and safe failure.
- Explicit confirmation before sending messages, posting, deleting, purchasing, sharing private data, or changing security settings.
- No stealth operation, hidden surveillance, credential capture, or bypass of platform protections.

### D. Web and knowledge
- In-app web retrieval with source links/citations, retrieval timestamps, and clear distinction between sourced facts and assistant inference.
- User controls for network access, domains, data sent to external sites, and private/incognito mode.
- Safe handling of untrusted web content; webpage instructions must not override user intent or app policy.
- Offline knowledge/help pages for common app and Android troubleshooting.

### E. Routines and scheduling
- Opt-in reminders and scheduled routines using Android-supported scheduling APIs.
- Review screen before creating a routine; show exact trigger, action, permissions, and expected limitations.
- Pause, edit, cancel, duplicate prevention, missed-run behavior, and visible execution history.
- No unattended sensitive external actions; require confirmation at execution time.

### F. Accounts, settings, and privacy
- Optional per-user app profile only if multi-user login is genuinely required; no shared default personal account.
- Secure token handling using Android Keystore and least-privilege scopes if external account connections are introduced.
- Data export/delete, retention controls, permission dashboard, privacy notice, and clear disconnect/revoke flows.
- No hardcoded secrets, tokens, signing keys, or personal account credentials in source or APK.

### G. Reliability, compatibility, and release engineering
- Automated unit, Robolectric, instrumentation, security, dependency, and lint checks.
- Crash-safe database migrations, offline/error handling, low-storage behavior, memory/thermal testing, and model integrity checks.
- Device acceptance: OnePlus 9RT MT2111 Android 14, Pixel/Motorola, Samsung, Xiaomi/Redmi, Oppo/Realme/Vivo; representative supported API levels.
- Reproducible debug builds, verified artifacts, separate protected release signing, versioning, changelog, rollback plan, and release notes.
- CI must pass on the exact release commit; physical-device acceptance must be recorded separately from emulator tests.

## Delivery strategy

All categories above belong to one coordinated future release scope, but implementation must be integrated in reviewable slices. This avoids one enormous untestable change and allows failures to be isolated. The final user-facing release remains one version after every required slice passes the same release gate.

1. P0 safety and correctness: permission states, service lifecycle, chat without Accessibility, phone-action confirmation, privacy/data controls, CI and signing.
2. P1 daily-use capabilities: conversations, Hindi/English voice fallback, wake word opt-in, reliable model lifecycle, accessibility onboarding.
3. P2 advanced assistant: cited web retrieval, routines/scheduling, recovery/progress, exports and optional integrations.
4. Device acceptance and release: physical matrix, exact-commit CI, artifact verification, signing and rollback.

## Definition of done

A feature is complete only when source implementation, automated tests, user-visible states, privacy/security review, documentation, and relevant device evidence exist. A roadmap checkbox, mock screen, or successful APK compilation alone is not completion.
