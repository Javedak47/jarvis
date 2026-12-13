# Jarvis v0.2.0 — feature audit

Audit branch: `jarvis/v0.2.0`
Audit basis: source inspection of the branch. This is not physical-device certification.

## Implemented in source (automated tests exist where listed)

| Area | Existing implementation | Remaining verification / gap |
|---|---|---|
| Assistant routing | CHAT vs PHONE dispatch; Hindi/Hinglish conversation routing | End-to-end service behavior on real phones |
| AI providers | Multiple provider profiles, primary/fallback order, encrypted API-key storage via SecretStore | Provider integration tests with user-owned keys; do not imply free inference |
| On-device AI | Embedded runtime, model download/configuration, Termux local server option | Low storage, memory, thermal, repeated inference and real device performance |
| Memory | SQLite-backed facts, aliases, corrections, task history, export and clear operations | Review complete data deletion semantics and expose retention controls clearly |
| Tasks | Task board, task history, task replay, cancellation and progress states | Recovery semantics after process death and clearer UI for interrupted tasks |
| Routines | User-created routines with volume, timer and app-launch steps; preview/save/delete/run; partial-failure continuation | Timed/scheduled triggers, pause/cancel history, duplicate-run prevention |
| Phone control | Optional Accessibility service, screen actions, sensitive-action classifier and single-use action confirmation | Physical OEM acceptance; more complete allow/deny controls and user-facing audit log |
| Voice input | Wake phrase, command recognition, worker lifecycle, microphone permission checks, bounded recovery | Permission revocation, notification denial, screen lock, process death and OEM battery tests |
| Hindi speech | Android on-device Hindi recognition route when supported; system TTS for Hindi | Installed Hindi pack and voice vary by device; no bundled Hindi ASR model claim |
| Boot behavior | BootReceiver prompts user to reopen app; Android 14+ mic FGS restriction respected | Verify user flow across API/OEM variants |
| App UI | Home, Models, Settings, Routines, Memory screens; onboarding and permission setup | Accessibility and visual usability checks on multiple screen sizes |
| Privacy/security | Screenshots default off, cloud memory sharing off, encrypted model credentials, backup disabled, sensitive actions guarded | Full threat model, token lifecycle review, dependency audit and data-retention UX |
| Release engineering | ABI splits/universal APK, CI build/test/lint, release signing via secrets | Verify exact-commit green CI, release signing and artifact integrity |

## Confirmed missing or incomplete capabilities

1. Persistent, searchable, multi-conversation chat transcripts with per-chat context isolation. Current service conversation context is an in-memory recent-exchange deque; task history is not a full chat transcript.
2. In-app web retrieval that returns source citations and timestamps. A browser/search command is not the same as cited retrieval inside the assistant.
3. Scheduled routines/reminders with exact trigger times, cancellation, duplicate prevention and execution history. Existing routines are saved step sequences, not a complete scheduler.
4. User-facing data retention controls and a clearly discoverable complete export/delete workflow across every stored data class.
5. Device-level acceptance across OnePlus MT2111 Android 14, Pixel/Motorola, Samsung, Xiaomi/Redmi, Oppo/Realme/Vivo and API levels.
6. Optional wake-word quality/battery benchmarking in quiet and noisy environments.
7. Recovery tests for process death, reboot, foreground-service restrictions and model interruption.
8. Signed release artifact and signing-key/upgrade-path validation.

## Safety invariants

- Core chat must not require Accessibility.
- Phone control must fail closed when Accessibility is unavailable or disconnected.
- Android restricted settings and OEM protections must not be bypassed.
- Sensitive actions must require fresh, exact, single-use user approval.
- No microphone capture without Android runtime permission and visible foreground-service operation.
- Do not send screen content, memories, credentials or private user data to a remote model without explicit user opt-in.
- Never claim offline Hindi ASR unless a supported Hindi model is actually bundled and verified.

## Recommended single-release implementation order

1. P0: complete service-boundary and permission/revocation tests; review action-confirmation expiry/reuse; data deletion/export audit; CI/lint/security/signing.
2. P1: conversation database and per-chat context isolation; microphone/FGS lifecycle and restart recovery; wake-word and Hindi voice capability UX.
3. P2: cited web retrieval with privacy controls; scheduler for saved routines; task recovery and progress history.
4. Release: exact-commit CI, artifact verification, signing validation, and recorded physical-device matrix.

A feature is complete only after implementation, automated tests, visible user controls, privacy/security review, documentation, and the relevant device evidence.
