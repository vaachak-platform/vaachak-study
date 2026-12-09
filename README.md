# Vaachak Study (वाचक)

Offline-first academic reading, research and personalized learning for Android phones, tablets and E Ink readers. Part of the Vaachak platform alongside [Leisure Vaachak](https://github.com/vaachak-platform/vaachak-mobile).

**Status (December 8, 2026):** S02.5 integrated reader tools merged in [PR #22](https://github.com/vaachak-platform/vaachak-study/pull/22) (`db8319c`); all seven hosted checks passed, with 22 Core and 6 Study E Ink API 35 tests and owner-approved page-jump reference. S02.4 EPUB reader merged in PR #21. S02.6 workspace, metadata, missing-copy recovery and extracted PDF range API passed E Ink native functional acceptance; owner-approved visual reconciliation and final CI are tracked in PR #23. This is not a signed release claim.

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
| S02.6 | E Ink accepted; reference-only final CI pending (PR #23) | [Workspaces, metadata, relink and range API](docs/testing/S02_LIBRARY_CLOSURE_QA.md) |
| S02.SEC | Candidate — security hardening | [Manifest, confirmation and privacy policy](docs/security/S02_SECURITY_HARDENING.md) |
| S03 | Planned | Source-linked annotation, notes, research and export |
| S04–S10 | Planned | Practice, Tutor, release, AI, sync and advanced workflows |

See the [roadmap](ROADMAP.md), [feature-status matrix](docs/product/FUNCTIONALITY_MATRIX.md) and [acceptance matrix](docs/testing/ACCEPTANCE_MATRIX.md). Full S02/A03, production release, physical hardware, and unsupported reader features are not certified. Engineering merge status and acceptance scope are distinct. Update these records from actual PR and test evidence, not planned targets.

## Approved design

[UI/UX V1 — owner-approved design](docs/design/README.md) · [Screen-to-deliverable matrix](docs/design/SCREEN_MATRIX.md) · [Local emulator QA](docs/testing/LOCAL_EMULATOR_QA.md). Download the preserved prototype and open it locally; native Android acceptance requires actual test evidence.
