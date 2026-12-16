# Security policy (design baseline)

This is a planned security contract, not certification of an implemented application. Follow the [Vaachak Mobile security policy](https://github.com/vaachak-platform/vaachak-mobile/blob/main/SECURITY.md) where applicable; review new academic data risks independently.

Local-first, least privilege and profile isolation. Use app-private storage, explicit backup/deletion policy, Keystore-backed authenticated encryption for credentials, per-provider separation, no plaintext fallback or secrets in logs. Local private storage alone is not encryption at rest. Decide document/database/index encryption through the threat model and document residual risks. Never imply forensic erasure.

TLS validation remains enabled. Credentials must not cross origins through redirects. Offline mode gates network operations including metadata, sync and AI. Preview/authorize external context; send only necessary source passages. Provider policies apply after transmission. Untrusted PDFs/EPUBs/imports and model output cannot run commands or access secrets; enforce bounded sizes, resource usage and safe paths. Validate schemas and references before accepting AI drafts.

Production signing is local with a separate Study key; never upload private signing material to CI. Verify exact signed APK, certificate, identity, checksum, release version and physical device evidence. Keep debug identity separate.

Report vulnerabilities privately through [GitHub security advisories](https://github.com/vaachak-platform/vaachak-study/security/advisories) if enabled; otherwise contact a verified maintainer privately. Never publish sensitive payloads or credentials. No response-time SLA promised. See [threat model](docs/security/THREAT_MODEL.md).

## S05 implemented scope and residual risks

Private Tutor and Planner extend the S04 encrypted learning session. Tutor entry activates existing protected-window controls before admission, including `FLAG_SECURE`, autofill exclusion and overlay hiding on API 31+. Foreground/focus/profile eligibility and lease revocation are existing application-policy boundaries, not a substitute for cryptographic user authentication. The manifest removes Internet and network-state permissions; connected AI is outside S05. This does not certify every Android/OS surface, every overlay type or every API version.

The owner accepted the source-reviewed MobSF dispositions for #99–105. Inherited #2 (tapjacking) remains an accepted residual security-hardening item; private-window mitigations are present, but app-wide/older-version coverage was not established by the static review. No open CodeQL alert was returned for the qualified PR merge ref, and Sonar reported zero security hotspots. The earlier R4 protected-redaction incident is a separate historical matter; see its actual closure/disposition in the [S05 final qualification record](docs/testing/S05_FINAL_QUALIFICATION.md). Do not infer its resolution from green static-analysis checks.

Local source files remain app-private; existing encrypted-record protections do not establish whole-file encryption, secure erasure or protection against a compromised OS/authorized app process. See the [secure baseline](docs/security/S03_1_SECURE_BASELINE.md).

## v1.0.0 signed release scope

See [final release qualification](docs/RELEASE_V1.0.0.md). Signed API35 phone/E Ink: 18/18 central protected screenshot samples with secure flags before/after; no new crash/ANR observations. Historical R4 cause unresolved; API30 denial is not pixel-redaction proof. Eight reviewed MobSF alerts remain open (#2, #99–105); zero open CodeQL in F05.1 review. Retain mitigations and limitations; no scanner suppression. No networking in v1.0.0. Physical hardware and manual accessibility deferred; no absolute security guarantee.
