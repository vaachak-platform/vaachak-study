# Initial threat model

See [S03.1 secure baseline](S03_1_SECURE_BASELINE.md) for the proposed encrypted metadata, key loss, equality leakage, and pre-release compatibility boundary.

Design-stage review. Assets: unpublished research, manuals, notes, indexed excerpts, learner history, test results, credentials, signing key, sync keys, backups and AI context. Trust boundaries: profile, Android sandbox/Keystore, document parser, external intents, remote OPDS/sync/AI, logs and CI/release pipeline.

| Threat | Required mitigation / evidence |
|---|---|
| Malicious PDF/EPUB/archive | Validate paths/types/limits; no unrestricted scripts/remote resources; bound parsing; evaluate process isolation; malformed corpus and resource tests |
| Profile cross-access | Scope every query/file/index/session; clear stale state, cancel in-flight access; isolation tests |
| Stolen device / backup leakage | Keystore-backed credentials, app-private no-backup secrets; evaluate stronger encryption for study data; lock policy and backup tests; document OS compromise limits |
| Credential interception | TLS, origin-bound auth, redirect policy, secret redaction, no plaintext fallback; network fixture tests |
| Excessive AI context or injection | Explicit context preview/authorization, bounded chunks, untrusted document/output, validated references and drafts, no command execution; adversarial tests |
| Offline bypass | Gate all network operations and cancel on transition; controlled request tests; sent data cannot be recalled |
| Sync corruption/replay | Authenticated encryption, key separation, versioned protocol, idempotent events and conflict tests; key recovery and metadata leakage review |
| Data loss | Atomic writes, non-destructive migrations, recoverable imports, explicit export/restore, verified logical deletion; document residual files |
| Supply-chain compromise | Reviewed dependencies and licenses, SHA-pinned actions, scoped tokens, scanners, signed artifact verification; no signing secrets in CI |
| Misleading assessment | Deterministic scoring when possible, labeled AI feedback, reviewable drafts, evidence-based mastery, no unsupported pass claims |

Residual risks: compromised OS/process may access unlocked plaintext; provider sees authorized request and may retain it; private storage not inherently encrypted; deletion not forensic; device-specific security varies. S01 must make encryption/lock/backup decisions; S02 parser evaluation must add specific risks; S07/S08 require AI/sync threat reviews before enablement. Owner acceptance required for documented residual material risks.

## S02.SEC — Updated decisions

See [S02 security hardening](S02_SECURITY_HARDENING.md) for owner decisions, obscured-touch protection, remaining physical overlay evidence, and the pre-S03 encryption-at-rest design gate. Current Room/document data is not independently encrypted by Vaachak. Do not claim implementation of future controls.

## S03 approved threat boundaries

See [S03 encryption architecture](S03_ENCRYPTION_ARCHITECTURE.md) for data classification, key loss, authenticated record substitution, replay limitations, profile/session cancellation, plaintext leakage, export and recovery. Owner-approved design as of 2026-12-09: no mandatory device credential or unlocked-device-required key. An accessible active profile or compromised process may decrypt notes; foreground checks are not cryptographic authentication. No claim that the new controls exist.
