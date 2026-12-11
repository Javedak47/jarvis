# Jarvis Android device validation

This checklist is for the first real-device acceptance pass. A successful CI build is not a substitute for testing on the target phone.

## Target device

- Android 14
- Device reported by the project owner: MT2111
- Install the CI-produced debug APK; do not install an unsigned release APK.

## First launch and permissions

- [ ] Launch Jarvis and complete onboarding.
- [ ] Grant microphone permission only after the in-app explanation.
- [ ] Enable the Jarvis Accessibility Service from Android Settings only if phone-control features are wanted.
- [ ] Confirm the service notification is visible while the microphone foreground service is active.
- [ ] Deny notification permission and verify the app explains the missing notification rather than claiming background listening is active.
- [ ] Revoke microphone permission while Jarvis is running; verify listening stops safely and the UI reports the permission problem.
- [ ] Turn Jarvis off; verify the microphone closes and it does not restart until explicitly enabled.

## Speech and language

- [ ] English: test wake phrase, a short command, a multi-step command, and a follow-up.
- [ ] Clean install: confirm Hindi and Android System TTS are selected by default and no cloud Voice API key is requested.
- [ ] Clean install: confirm the built-in on-device model is offered on supported ABI without requiring an OpenAI/Claude/Gemini key.
- [ ] Hindi/Hinglish: test wake phrase and commands with the Hindi language setting while online; this uses the Android speech recognition service, not a Jarvis provider API key.
- [ ] Hindi/Hinglish with AI mode set to Offline: verify Android reports an on-device recognizer and the Hindi offline pack is installed; confirm commands work with network disabled. If unavailable, confirm Jarvis explains the missing pack and does not fall back to a network recognizer. The bundled sherpa-onnx model remains English-only; Android on-device Hindi support depends on the phone speech service.
- [ ] Confirm TTS uses the requested language; if Hindi voice data is missing, verify Jarvis reports that exact issue and completes the callback instead of silently using an unrelated voice.
- [ ] Confirm English-only Kokoro is not required for Hindi speech and no cloud voice key is needed for Android System TTS.
- [ ] Test interruption, "stop", and microphone recovery after another app briefly takes audio focus.

## Phone control and sensitive actions

- [ ] Test opening a harmless app, Home, Back, scrolling, and typing into a non-sensitive field.
- [ ] Confirm send, call, delete, payment, and other sensitive actions require the configured confirmation.
- [ ] Lock the phone during a task; verify private screen contents and private answers are not exposed.
- [ ] Disable screenshots in Settings and verify screen capture is refused.

## AI, privacy, and reliability

- [ ] Test Online, Offline, and Auto routing independently.
- [ ] Test with no network, then restore network and confirm routing recovers.
- [ ] Verify API credentials survive an app restart and are not stored as plaintext in the preferences file.
- [ ] Verify a cloud model does not receive on-device memories unless the user explicitly enables memory sharing.
- [ ] Test low-memory behavior and restart after force-stop.

## Evidence to record

For each failed item, record Android version, app version, selected AI/speech language modes, exact user action, visible status/error, and a logcat excerpt with secrets and personal content removed. Do not publish API keys, tokens, phone numbers, contacts, or screenshots containing private conversations.
