# Vaachak Study (वाचक)

Offline-first academic reading, research and personalized learning for Android phones, tablets and E Ink readers. Part of the Vaachak platform alongside [Leisure Vaachak](https://github.com/vaachak-platform/vaachak-mobile).

**Status:** S02.4 production EPUB reader merged; S02.5 PDF study tools and source anchors passed E Ink API 35 debug instrumentation and owner visual review. Final S02.5 CI/merge pending. See [S02.5 acceptance](docs/testing/S02_INTEGRATED_READER_QA.md) and [S02.4 acceptance](docs/testing/S02_EPUB_ACCEPTANCE.md). Phone S02.5 visual acceptance and remaining S02 scope are not certified; no signed release claim.

Read PDF and EPUB textbooks, papers and technical manuals; organize source-linked notes; learn with structured lessons and optional AI Tutor; practice with question banks and spaced repetition; track evidence of understanding. Core workflows must not require cloud accounts or AI subscriptions.

- Production application ID: `org.vaachak.reader.study`; debug: `org.vaachak.reader.study.debug`.
- Proposed minimum: Android 11 (API 30), subject to reader compatibility validation.
- Privacy: local profiles, opt-in network features, independent production signing, no mandatory telemetry or ads.

See [requirements](docs/product/PRODUCT_REQUIREMENTS.md), [Tutor](docs/product/TUTOR_REQUIREMENTS.md), [functionality matrix](docs/product/FUNCTIONALITY_MATRIX.md), [roadmap](ROADMAP.md), [architecture](ARCHITECTURE.md), [security](SECURITY.md), [quality gates](docs/testing/QUALITY_GATES.md) and [contributing](CONTRIBUTING.md).

License decision: MIT proposed to match the platform direction; owner confirmation and an explicit LICENSE file are required before publishing source distributions as MIT-licensed.

## Approved design

[UI/UX V1 — owner-approved design](docs/design/README.md) · [Screen-to-deliverable matrix](docs/design/SCREEN_MATRIX.md) · [Local emulator QA](docs/testing/LOCAL_EMULATOR_QA.md). Download the preserved prototype and open it locally; native Android acceptance requires actual test evidence.
