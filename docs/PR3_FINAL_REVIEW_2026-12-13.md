# PR #3 final review checkpoint — 2026-12-13

Repository: `Javedak47/jarvis`  
Branch: `jarvis/android-keystore-instrumentation`  
Reviewed head: `0166ce2aa12ae39ce4f7f4bb8af32424536df16e`  
Pull request: https://github.com/Javedak47/jarvis/pull/3

## Current GitHub state

- PR #3 is open, unmerged, and currently reported mergeable.
- 124 commits; 45 changed files; 1,811 additions and 219 deletions.
- CI Run #385 for the exact reviewed head completed successfully.
- Build job passed: Debug APK, unit tests, lint, verified debug APK upload and reports.
- Android instrumentation job passed: API 34 x86_64 emulator instrumentation.
- This is emulator/CI evidence, not physical OnePlus 9RT acceptance or release certification.

## Routing review: Chat versus Phone Control

Reviewed `app/src/main/java/com/jarvis/assistant/service/JarvisService.kt` on the PR head.

- `runTask()` classifies ordinary conversation as `TaskType.CHAT` when `TaskRouting.isConversation(task)` is true and it is not an in-app search.
- Routine/memory intents, in-app searches, and non-conversation commands route to `TaskType.PHONE`.
- `runModelTask()` sends PHONE work to `PhoneAgent(...).run(...)` inside the UI/screen-on wrapper.
- CHAT work calls `runChatTask(...)`, which plans models with `aiRouter.plan(task, TaskKind.CHAT)`.
- Therefore a missing Accessibility service should not, by this routing design, prevent a normal conversational request from entering the chat-model path. This is a source-level finding only; a dedicated regression test and MT2111 runtime verification are still required.
- Important exception: requests classified as phone actions, including in-app search and non-conversation commands, still require the Phone path and may fail while Accessibility is unavailable.

## Latest code change

Commit `0166ce2aa12ae39ce4f7f4bb8af32424536df16e` updates the unavailable Phone Control message in `PhoneAgent.kt` to clarify that chat remains usable without changing phone settings. It does not bypass Android's Restricted Settings protection and does not enable Accessibility.

## Remaining release blockers

1. Add a regression test proving ordinary chat routing remains independent of Accessibility availability, and proving phone-control requests fail gracefully when Accessibility is unavailable.
2. Test actual chat requests on the user's OnePlus 9RT (MT2111), Android 14, with Accessibility disabled; verify response delivery and that no PhoneAgent is invoked.
3. Complete device acceptance for microphone, Hindi speech/TTS, wake word, Accessibility, WhatsApp, local model performance, background behavior and sensitive-action confirmations.
4. Review outstanding lint warnings and release workflow/signing configuration.
5. Produce and verify a release-signed APK only after device acceptance and owner approval.

## Decision

Do not merge or call the app release-ready solely on the basis of Run #385. The automated checks for the exact PR head are green, but device acceptance and the chat/phone routing regression test remain open.
