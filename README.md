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

**Status (December 9, 2026):** S02.6 merged in [PR #23](https://github.com/vaachak-platform/vaachak-study/pull/23) (`4bc6a41`); S02.SEC merged in [PR #24](https://github.com/vaachak-platform/vaachak-study/pull/24) (`312d05c`). Final CI passed 5/5; new-code coverage 96.30%, duplication 0.0%; full R2 E Ink regression and focused R3 phone/E Ink qualification accepted with unchanged application APK. Tapjacking note #2 remains tracked. S03.0 encryption architecture approved by the owner on 2026-12-09 (no mandatory Android lock or PIN for notes); implementation and A04 qualification pending. Not a signed release or full S02 certification.

Read PDF and EPUB textbooks, papers and technical manuals; organize source-linked notes; learn with structured lessons and optional AI Tutor; practice with question banks and spaced repetition; track evidence of understanding. Core workflows must not require cloud accounts or AI subscriptions.

- Production application ID: `org.vaachak.reader.study`; debug: `org.vaachak.reader.study.debug`.
- Proposed minimum: Android 11 (API 30), subject to reader compatibility validation.
- Privacy: local profiles, opt-in network features, independent production signing, no mandatory telemetry or ads.

See [requirements](docs/product/PRODUCT_REQUIREMENTS.md), [Tutor](docs/product/TUTOR_REQUIREMENTS.md), [functionality matrix](docs/product/FUNCTIONALITY_MATRIX.md), [roadmap](ROADMAP.md), [architecture](ARCHITECTURE.md), [security](SECURITY.md), [quality gates](docs/testing/QUALITY_GATES.md) and [contributing](CONTRIBUTING.md).

License decision: MIT proposed to match the platform direction; owner confirmation and an explicit LICENSE file are required before publishing source distributions as MIT-licensed.

## Development progress

| Delivery | Engineering status | Evidence / scope |
|---|---|---|
| S00–S01 | Foundation delivered | Planning, adaptive shell, local profiles and CI |
| S02.1–S02.3 | Delivered reader scope | PDF engine decision, private Library import, PDF reader and navigation |
| S02.4 | Merged, PR #21 | [Phone/E Ink EPUB acceptance](docs/testing/S02_EPUB_ACCEPTANCE.md) |
| S02.5 | Merged, PR #22 | [E Ink PDF tools and anchors](docs/testing/S02_INTEGRATED_READER_QA.md); phone S02.5 not qualified |
| S02.6 | Merged, PR #23; E Ink accepted | [Workspaces, metadata, relink and range API](docs/testing/S02_LIBRARY_CLOSURE_QA.md) |
| S02.SEC | Merged, PR #24; residual risks tracked | [Manifest, confirmation and privacy policy](docs/security/S02_SECURITY_HARDENING.md) |
| S03 | S03.0 architecture approved; S03.1 pending | [Encryption design](docs/security/S03_ENCRYPTION_ARCHITECTURE.md); source-linked notes, research and export planned |
| S04–S10 | Planned | Practice, Tutor, release, AI, sync and advanced workflows |

See the [roadmap](ROADMAP.md), [feature-status matrix](docs/product/FUNCTIONALITY_MATRIX.md) and [acceptance matrix](docs/testing/ACCEPTANCE_MATRIX.md). Full S02/A03, production release, physical hardware, and unsupported reader features are not certified. Engineering merge status and acceptance scope are distinct. Update these records from actual PR and test evidence, not planned targets.

## Approved design

[UI/UX V1 — owner-approved design](docs/design/README.md) · [Screen-to-deliverable matrix](docs/design/SCREEN_MATRIX.md) · [Local emulator QA](docs/testing/LOCAL_EMULATOR_QA.md). Download the preserved prototype and open it locally; native Android acceptance requires actual test evidence.
