# Vaachak Study (वाचक)

[![Android CI](https://github.com/vaachak-platform/vaachak-study/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/vaachak-platform/vaachak-study/actions/workflows/android.yml)
[![Lint](https://github.com/vaachak-platform/vaachak-study/actions/workflows/lint.yml/badge.svg?branch=main)](https://github.com/vaachak-platform/vaachak-study/actions/workflows/lint.yml)
[![SonarCloud](https://github.com/vaachak-platform/vaachak-study/actions/workflows/sonar.yml/badge.svg?branch=main)](https://github.com/vaachak-platform/vaachak-study/actions/workflows/sonar.yml)
[![CodeQL](https://github.com/vaachak-platform/vaachak-study/actions/workflows/codeql.yml/badge.svg?branch=main)](https://github.com/vaachak-platform/vaachak-study/actions/workflows/codeql.yml)
[![MobSF](https://github.com/vaachak-platform/vaachak-study/actions/workflows/security-scan.yml/badge.svg?branch=main)](https://github.com/vaachak-platform/vaachak-study/actions/workflows/security-scan.yml)
[![Releases](https://img.shields.io/github/v/release/vaachak-platform/vaachak-study)](https://github.com/vaachak-platform/vaachak-study/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

Offline academic reading, private research notes and personalized learning for Android phones, tablets and E Ink readers. Part of the Vaachak platform alongside [Leisure Vaachak](https://github.com/vaachak-platform/vaachak-mobile).

**v1.0.0:** S06 engineering complete; exact signed phone and E Ink emulator qualification owner-accepted. See [release qualification and limitations](docs/RELEASE_V1.0.0.md). Physical devices and complete accessibility certification remain deferred. GitHub Releases is the distribution source once owner-authorized publication occurs.

## Features

- Read PDF/EPUB; import, organize workspaces, edit metadata, bookmark, search supported text and resume reading.
- Private Notes, notebooks, source-linked notes, offline handwriting and fixed-page PDF ink markup.
- Flashcards, objective questions, deterministic spaced review, practice and saved examinations.
- Offline Tutor: author curriculum and lessons, complete diagnostics, review evidence and accept explicit study plans.
- Adaptive navigation, local profiles and System/Light/Dark/E Ink themes. No Internet permission, account or connected AI.

## Install and use

Android 11/API 30 minimum. Production package `org.vaachak.reader.study`; separate debug `.debug` package. Download the signed APK, `SHA256SUMS.txt` and accompanying third-party notices from [Releases](https://github.com/vaachak-platform/vaachak-study/releases). Verify checksum before installing. First public version is intended for fresh installation; retired development schemas v1–v6 are unsupported. Do not delete valuable prior data. Import your own PDFs and EPUBs; no Gutenberg test books are bundled for users.

[User guide](docs/product/USER_GUIDE.md) · [Tutor guide](docs/product/S05_TUTOR_USER_GUIDE.md) · [Device support](docs/product/DEVICE_SUPPORT.md) · [Changelog](docs/CHANGELOG.md)

## Privacy and security

Sensitive Notes and learning records use Keystore-backed encryption. Imported documents are app-private, not independently encrypted. Profiles are not password boundaries; exports can be readable outside Study, key loss can prevent recovery and deletion is logical. Selective protected-screen controls do not certify every device or overlay. See [security policy](SECURITY.md).

## Development and roadmap

[Roadmap](ROADMAP.md) · [Functionality matrix](docs/product/FUNCTIONALITY_MATRIX.md) · [Acceptance matrix](docs/testing/ACCEPTANCE_MATRIX.md) · [Architecture](ARCHITECTURE.md) · [Quality gates](docs/testing/QUALITY_GATES.md) · [Contributing](CONTRIBUTING.md) · [Approved design](docs/design/README.md)

S07 connected AI Tutor is next; sync, advanced research and voice remain future work. See the matrices for delivered vs deferred scope.

Original code Copyright (c) 2026 Piyush Daiya, [MIT](LICENSE). Third-party terms are preserved in [NOTICE](NOTICE), [attribution supplement](docs/THIRD_PARTY_NOTICES.md), [dependency register](docs/legal/THIRD_PARTY_LICENSES.md) and [test asset register](docs/legal/TEST_ASSETS.md). Applicable notices accompany the direct APK release; test publications retain their original terms.
