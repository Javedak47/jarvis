# Run #518 APK artifact and phone-routing audit

Audit date: 2026-12-13
Repository: `Javedak47/jarvis`
Branch: `jarvis/v0.2.0`
Source commit audited: `0b438b1a1739f9e67cbbe5b4d3309c7bcf2eb6ac`
PR: #6 (Draft, open, unmerged)
Workflow: [Run #518](https://github.com/Javedak47/jarvis/actions/runs/49131723643)

## CI evidence

Run #518 completed successfully on the exact source commit above.
- Build job: success.
- Debug APK assembly and ABI check: success.
- Unit tests and lint: success.
- Debug APK artifact upload: success.
- API 34 x86_64 emulator instrumentation: success.
- Instrumentation report upload: success.

This is automated CI evidence only. It is not physical-device acceptance.

## APK artifact contents

Downloaded and inspected artifact `jarvis-debug-apk` (artifact ID `16683124910`, 168,032,794 bytes). The ZIP contains four installable APK files:

| APK | Size | ABI content | SHA-256 |
|---|---:|---|---|
| `app-arm64-v8a-debug.apk` | 34,100,265 bytes | arm64-v8a | `9685f1909f6ba49286c7e65140d3f655e23baac6e0d22470a937c2b997fd9611` |
| `app-universal-debug.apk` | 71,097,972 bytes | arm64-v8a, armeabi-v7a, x86_64 | `6e5a481b024a4c837e17a69e50389285a371b631943753b303dcff15370ed3a6` |
| `app-armeabi-v7a-debug.apk` | 32,045,591 bytes | armeabi-v7a | `8707edc1214f2429d2db7a6a49ff649dc5825dc068d1cd0e99c642441788c153` |
| `app-x86_64-debug.apk` | 36,472,822 bytes | x86_64 | `813e480cac5c30f2aad27791503666639e4e7e45f302dc2b08cf27804672e6c1` |

Inspection of APK ZIP contents confirms that each ABI-specific APK contains five native libraries, including `libllama_server.so`, sherpa-onnx JNI/C/C++ libraries and `libonnxruntime.so`. The universal APK contains the corresponding libraries for all three configured ABIs. The Gradle configuration explicitly enables a universal APK and includes arm64-v8a, armeabi-v7a and x86_64.

The artifact is a **debug build**, not a production release APK. Do not treat its existence or CI success as proof of OnePlus installation or runtime operation.

## "Library not found" investigation

The downloaded artifact ZIP was opened and all four APKs were extracted for inspection. The arm64 and universal APKs both contain their expected native runtime libraries; this inspection did not find a missing ABI library in those APK archives.

Therefore, the earlier "Library not found" report is **not yet root-caused**. The exact screen/error context and the installation path are still needed to distinguish an archive viewer/selection issue, Android package installer issue, or an app runtime/library-loading error. Do not claim this blocker is fixed based only on archive inspection.

For the OnePlus 9RT / MT2111, the matching candidate is `app-arm64-v8a-debug.apk`. The universal APK is a fallback for mixed-ABI distribution, but is larger. Extract the APK from the ZIP before opening it; do not try to install it from inside the archive viewer.

## Phone-command routing source review

Reviewed `FastCommandRouter.kt`, `FastActionExecutor.kt`, `JarvisService.kt`, `ModelTaskDispatch.kt` and `PhoneAgent.kt` at the audited branch head.

- A recognized simple app-open command is parsed as `FastCommand.OpenApp`.
- `FastActionExecutor.launchApp` uses the Accessibility service when connected; otherwise it uses Android's package launch intent.
- Without Accessibility, a normal app-open command reports that Android received the launch request and explicitly says Jarvis cannot independently verify foreground state. This is intentionally not a claim of verified phone control.
- In-app actions that fall through to the model-based phone agent are gated by `ModelTaskDispatch`; without the enabled Accessibility service, they return a clear unavailable response rather than attempting screen interaction.
- Routine `OpenInstalledApp` requests require foreground verification; without Accessibility, the result is not reported as a verified success.

No source change was made during this audit. The review found no basis to claim that full in-app phone control works without Accessibility.

## Physical-device acceptance

The device matrix remains release-blocking and its tests remain NOT RUN until physically performed. OnePlus 9RT (MT2111), Android 14 still needs:
1. Clean install of the extracted arm64 APK and first launch.
2. App launch with Accessibility disabled, confirming the visible foreground result.
3. Enable Jarvis Accessibility through Android's own settings, then test screen reading, navigation, tap and text entry.
4. Hindi/English speech recognition and TTS; record whether Hindi recognition is on-device and whether the Hindi language pack/provider is present.
5. WhatsApp test using a non-sensitive test conversation, verifying recipient, content and visible sent result.
6. Revoke permissions/restart/recovery checks.

Do not bypass Android Restricted Settings or silently change device security settings. If Android blocks Accessibility for a sideloaded app, explain the OS-controlled manual path; do not claim automatic enablement.

## Current decision

- CI on source commit `0b438b1`: PASS.
- APK archive structure and configured native ABI payload: inspected; expected libraries are present.
- "Library not found" user-reported issue: UNRESOLVED.
- OnePlus physical-device acceptance: NOT RUN.
- Production release readiness: NOT READY.
- PR #6: keep Draft and unmerged; master remains untouched.

Next step is physical install/test on the named OnePlus device and capturing the exact error if installation or launch fails.