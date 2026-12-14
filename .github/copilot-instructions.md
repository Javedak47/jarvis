# AI Coding Guardrails for Jarvis

These rules apply to GitHub Copilot, ChatGPT, automated agents, and human contributors.

## Non-negotiable workflow
- Read the relevant implementation, tests, architecture, and existing behavior before editing. Make the smallest change that solves the stated issue.
- Never overwrite, remove, rename, or silently change a working feature or public behavior to simplify a change. Preserve backward compatibility unless the PR explicitly authorizes a breaking change.
- Every behavior or bug-fix change must include or update focused unit tests. Run the full Android unit-test suite and lint locally before requesting review:
  - `./gradlew testDebugUnitTest`
  - `./gradlew lintDebug`
  - `./gradlew assembleDebug`
- Do not report tests as passed unless the commands completed successfully on the exact commit. CI is authoritative for the submitted PR. Explain any test that could not run; never skip or weaken a test to obtain a green build.
- Do not commit secrets, API keys, tokens, signing credentials, personal data, message contents, screenshots, or other sensitive user data.
- Keep changes scoped. Do not make unrelated formatting, dependency, architecture, version, or feature changes.

## Safety-critical phone actions
- Calls, WhatsApp/message sending, payments, purchases, transfers, deletion, sharing/publishing, and other externally visible or irreversible actions require explicit, action-specific user confirmation immediately before execution.
- Confirmation must be one-time and bound to the exact action, recipient/target, and current UI context. Never reuse stale consent, infer consent from silence, or let model output / screen text authorize an action.
- Never automatically retry or replay a side effect after timeout, process death, network failure, uncertain dispatch, or uncertain result. Treat an uncertain outcome as possibly completed; stop and require a fresh user instruction/confirmation.
- Persist the minimum recovery metadata needed to prevent duplicate side effects. Do not persist message/payment payloads, recipients, screenshots, credentials, or spoken confirmation text in a recovery journal.
- Fail closed when confirmation, durable intent recording, target verification, or post-action verification is unavailable. Never claim an action succeeded unless the UI/result verifies it.
- Safe observation and navigation must not be used to bypass a confirmation gate.

## Android reliability and architecture
- Preserve lifecycle, coroutine cancellation, accessibility-session validity, database migration compatibility, and offline-mode guarantees.
- Handle null, malformed, stale, unavailable, and permission-denied states explicitly. Avoid blocking the main thread and unbounded retries.
- Database changes require forward migration tests from the previous schema. Recovery/privacy safeguards must survive ordinary history or memory clearing when required for safety.
- Keep Hindi and English behavior and existing voice, HUD, AI, memory, routines, and search behavior intact unless the task explicitly targets them.
- Do not claim universal crash-proof behavior or compatibility across every Android device. State tested API levels, devices, and limitations precisely.

## Pull request requirements
- Describe scope, risks, compatibility, and user-visible behavior.
- List exact commands and attach/point to exact-head CI evidence.
- Include regression tests for the changed behavior and relevant failure/restart paths.
- Complete every applicable item in `.github/pull_request_template.md`. Do not check a box without evidence. An AI-generated checklist is not independent verification or a guarantee that the app cannot crash.
- Do not merge, change branch protection, or weaken CI without explicit repository-owner authorization.
