# S01 Engineering Foundation (v0.1.0)

Android-only two-module implementation (`:core`, `:study`); pure rules/envelope code can be extracted to common code later. JDK 21, Gradle 8.13, Android SDK 36, min API 30. Full source delivered; no claim of compilation, coverage, security scan or device acceptance until run locally/CI. No PDF, EPUB, notes, Tutor or Practice functionality yet. Today saves a profile-specific goal; settings create/switch profiles and persist appearance. Profile separation is logical, not user authentication; no PIN UI. Vault is a foundation API only, not a provider editor. Secure unlocked device required; not recent-auth cryptographic binding. Local Room data is not encrypted at rest. No internet permission; no AI/sync/OPDS. No destructive migration fallback. Commit the generated Room v1 schema after first successful build. Device-specific refresh, stylus and physical-key handling are deferred. No release publication by CI.

## Verification

Run `bash tools/verify-local.sh`. Resolve findings without lowering thresholds. For owner-side native qualification use the [Mac emulator runner](../testing/LOCAL_EMULATOR_QA.md), targeting a dedicated unlocked AVD explicitly. It may leave Titan 2 connected with `--allow-other-devices`; never run unfiltered connected tests while other devices are attached. The runner validates the approved V1 design contract, both modules' instrumentation/coverage and native evidence for the exact APK. CI provisions a temporary PIN on its disposable emulator only. Configure Sonar project `vaachak-platform_vaachak-study` in `vaachak-platform`, existing `SONAR_TOKEN`, 80% new-code coverage, target 0% duplication, required quality gate; first analysis may require a main baseline. Review actual coverage, CodeQL and MobSF findings; no green status is presumed. External forks lack Sonar secrets; do not use pull_request_target to run untrusted code. Configure required checks after first successful run. License is owner decision; no license added here.

Manual: test default profile, create/switch two profiles, distinct goals, rotate/restart, each theme, compact/expanded layout, font scaling, keyboard and TalkBack, no internet permission, debug/production coexistence, min API 30 plus modern Android, physical E Ink. Confirm placeholders are labeled. Record failures and limitations. No unsupported claims about actual E Ink refresh performance.

Signing: see `tools/release/README.md`. Initial registration is not production release qualification.

## Approved design baseline

V1 is approved; see [design](../design/README.md) and [traceability](../design/SCREEN_MATRIX.md). S01 implements only shell, goals, profiles and appearance. Native pixel goldens remain unestablished until owner review of candidate captures.
