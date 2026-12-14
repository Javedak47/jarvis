## Summary
<!-- What changed, why, and user-visible impact. -->

## Scope and compatibility
- [ ] I changed only the files and behavior required by this PR.
- [ ] Existing working features and public behavior are preserved.
- [ ] No unrelated feature, dependency, version, or architecture changes were included.
- [ ] Any compatibility or migration impact is documented.

## Safety and privacy
- [ ] Call, WhatsApp/message send, payment, purchase, transfer, delete, and external-share actions retain explicit, one-time, action-specific user confirmation.
- [ ] No sensitive action can be automatically replayed after timeout, crash, process death, or uncertain outcome.
- [ ] Confirmation is bound to the exact target and current UI context; stale consent cannot be reused.
- [ ] No secrets, credentials, message/payment payloads, screenshots, or private user data were added to logs or recovery metadata.
- [ ] Failure paths fail closed and do not claim success without verification.

## Tests and CI evidence
- [ ] Focused regression tests were added/updated for the changed behavior.
- [ ] `./gradlew assembleDebug` passed on this exact commit.
- [ ] `./gradlew testDebugUnitTest` passed on this exact commit.
- [ ] `./gradlew lintDebug` passed with zero warnings and errors on this exact commit.
- [ ] Relevant crash/restart/database-migration/error paths were tested.
- [ ] Required GitHub Actions checks are green for this exact PR head.
- [ ] Any tests not run are explicitly listed with the reason (do not mark them as passed).

**CI run / commit SHA:** <!-- Link the exact run and paste the tested head SHA. -->

## Android validation
- [ ] Emulator/device validation performed where relevant.
- [ ] Tested Android API level(s), device(s), and results are listed below.
- [ ] Real-device-only behavior is not claimed based solely on CI/emulator results.

**Device/API evidence:** <!-- List device model, Android version/API, test result, or "Not run". -->

## AI author self-review (not independent certification)
- [ ] I reviewed the complete diff and checked for unintended overwrites/regressions.
- [ ] I verified that every checklist item above is truthful and supported by evidence.
- [ ] I have not described the app as "100% crash-proof" or guaranteed that it cannot crash.

> A completed AI checklist is a disclosure of the author's checks, not proof of correctness. No software change can guarantee zero crashes on every device. Merge only after required CI checks and human review.
