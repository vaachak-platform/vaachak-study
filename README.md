# Vaachak Study (वाचक)

[![Android CI](https://github.com/vaachak-platform/vaachak-study/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/vaachak-platform/vaachak-study/actions/workflows/android.yml)
[![Lint & Static Analysis](https://github.com/vaachak-platform/vaachak-study/actions/workflows/lint.yml/badge.svg?branch=main)](https://github.com/vaachak-platform/vaachak-study/actions/workflows/lint.yml)
[![SonarCloud Analysis](https://github.com/vaachak-platform/vaachak-study/actions/workflows/sonar.yml/badge.svg?branch=main)](https://github.com/vaachak-platform/vaachak-study/actions/workflows/sonar.yml)
[![CodeQL Security Scan](https://github.com/vaachak-platform/vaachak-study/actions/workflows/codeql.yml/badge.svg?branch=main)](https://github.com/vaachak-platform/vaachak-study/actions/workflows/codeql.yml)
[![OWASP MobSF Scan](https://github.com/vaachak-platform/vaachak-study/actions/workflows/security-scan.yml/badge.svg?branch=main)](https://github.com/vaachak-platform/vaachak-study/actions/workflows/security-scan.yml)
[![Platform: Android](https://img.shields.io/badge/Platform-Android_11+-green.svg)](https://developer.android.com/about/versions/11)
[![Target: E-Ink](https://img.shields.io/badge/Optimized_for-E--Ink-black.svg)](docs/design/README.md)
[![Status: Development](https://img.shields.io/badge/Status-Development-orange.svg)](ROADMAP.md)

Offline-first academic reading, research and personalized learning for Android phones, tablets and E Ink readers. Part of the Vaachak platform alongside [Leisure Vaachak](https://github.com/vaachak-platform/vaachak-mobile).

**Status — S05 implementation merged:** Offline Tutor and Learning Planner ([PR #42](https://github.com/vaachak-platform/vaachak-study/pull/42)) follows the merged secure notes, offline ink and S04 practice/examination foundation. Final implementation candidate `3790dd9`: official new-code coverage 80.92%, duplication 0.0%, eight hosted PR checks passed, five maintainability findings accepted. Post-merge main CI passed all six workflows; official main coverage 83.4%, duplication 0.0%. See the [final S05 qualification record](docs/testing/S05_FINAL_QUALIFICATION.md) for security disposition and the limits of carried-forward evidence. S06 integrated release preparation is next; this is not a signed production release.

Read PDF and EPUB textbooks, papers and technical manuals; organize source-linked notes; learn with manually authored offline Tutor lessons, diagnostics and a deterministic study planner; practice with question banks and spaced repetition; track evidence of understanding. Core workflows do not require cloud accounts or AI subscriptions. Connected AI Tutor remains planned for S07 and is not part of S05.

- Production application ID: `org.vaachak.reader.study`; debug: `org.vaachak.reader.study.debug`.
- Proposed minimum: Android 11 (API 30), subject to reader compatibility validation.
- Privacy: local profiles, opt-in network features, independent production signing, no mandatory telemetry or ads.

See [requirements](docs/product/PRODUCT_REQUIREMENTS.md), [Tutor](docs/product/TUTOR_REQUIREMENTS.md), [functionality matrix](docs/product/FUNCTIONALITY_MATRIX.md), [roadmap](ROADMAP.md), [architecture](ARCHITECTURE.md), [security](SECURITY.md), [quality gates](docs/testing/QUALITY_GATES.md) and [contributing](CONTRIBUTING.md).

Original Vaachak Study code is licensed under the [MIT License](LICENSE), Copyright (c) 2026 Piyush Daiya. Third-party code, dependencies and test documents retain their respective terms; see [NOTICE](NOTICE), the [dependency review](docs/legal/THIRD_PARTY_LICENSES.md) and the [test asset register](docs/legal/TEST_ASSETS.md). Production distribution remains gated on completion of the attribution and signed-release review.

## Development progress

| Delivery | Engineering status | Evidence / scope |
|---|---|---|
| S00–S01 | Foundation delivered | Planning, adaptive shell, local profiles and CI |
| S02.1–S02.3 | Delivered reader scope | PDF engine decision, private Library import, PDF reader and navigation |
| S02.4 | Merged, PR #21 | [Phone/E Ink EPUB acceptance](docs/testing/S02_EPUB_ACCEPTANCE.md) |
| S02.5 | Merged, PR #22 | [E Ink PDF tools and anchors](docs/testing/S02_INTEGRATED_READER_QA.md); phone S02.5 not qualified |
| S02.6 | Merged, PR #23; E Ink accepted | [Workspaces, metadata, relink and range API](docs/testing/S02_LIBRARY_CLOSURE_QA.md) |
| S02.SEC | Merged, PR #24; residual risks tracked | [Manifest, confirmation and privacy policy](docs/security/S02_SECURITY_HARDENING.md) |
| S03 | Secure persistence, Notes and offline ink merged | [PR #28](https://github.com/vaachak-platform/vaachak-study/pull/28), [PR #32](https://github.com/vaachak-platform/vaachak-study/pull/32), [PR #34](https://github.com/vaachak-platform/vaachak-study/pull/34); physical/stylus and full A04 scope remain separate |
| S04 | Merged, [PR #35](https://github.com/vaachak-platform/vaachak-study/pull/35) | Encrypted cards, question bank, deterministic review, offline practice and persistent examinations |
| S05 | Merged, [PR #42](https://github.com/vaachak-platform/vaachak-study/pull/42) | Private offline curriculum, lessons, diagnostics, evidence and planning; [qualification](docs/testing/S05_FINAL_QUALIFICATION.md) |
| S06 | Next | Integrated hardening, accessibility, migration and physical-device/release qualification |
| S07–S10 | Planned | Connected AI Tutor, sync, research, voice and advanced workflows |

See the [roadmap](ROADMAP.md), [feature-status matrix](docs/product/FUNCTIONALITY_MATRIX.md) and [acceptance matrix](docs/testing/ACCEPTANCE_MATRIX.md). Full S02/A03, production release, physical hardware, and unsupported reader features are not certified. Engineering merge status and acceptance scope are distinct. Update these records from actual PR and test evidence, not planned targets.

## Approved design

[UI/UX V1 — owner-approved design](docs/design/README.md) · [Screen-to-deliverable matrix](docs/design/SCREEN_MATRIX.md) · [Local emulator QA](docs/testing/LOCAL_EMULATOR_QA.md). Download the preserved prototype and open it locally; native Android acceptance requires actual test evidence.

## Offline Tutor and Learning Planner

Open **Tutor → Open private Tutor** or **Today → Open private study plan**. Build a subject curriculum from manual topics or supported document contents, connect existing Practice questions/cards, author lessons, review independent assessment evidence, and explicitly accept a budgeted study plan. Reading and lesson completion are not mastery scores. All these workflows operate locally; there is no connected AI generation in S05.

See the [step-by-step Tutor guide](docs/product/S05_TUTOR_USER_GUIDE.md), [approved S05 design](docs/design/s05/OWNER_APPROVAL.md), and [visual reconciliation](docs/testing/S05_A_VISUAL_RECONCILIATION.md). Historical approved reference images remain unchanged.
