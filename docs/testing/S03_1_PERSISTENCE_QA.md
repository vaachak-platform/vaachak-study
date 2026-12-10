# S03.1 — Encrypted persistence foundation qualification

**Status: development checkpoints passed; integrated hosted CI and final native regression pending.**
Baseline: `cd49b615cc9b0979b05b8573a94cecc7d6668ee9` (PR #27). Evidence collected 2026-12-09.
Design: [approved encryption architecture](../security/S03_ENCRYPTION_ARCHITECTURE.md).

## Implemented scope

- AES-256-GCM record encryption, bounded versioned envelope, provider-generated nonce,
  authenticated routing fields and strict UTF-8 payload limits. Non-exportable AndroidKeyStore
  keys are scoped by profile and epoch; no software fallback or secure-screen-lock prerequisite.
- Insert-only key registry and authenticated key proof. Missing registered key, missing registry
  with existing ciphertext or invalid proof fail closed. Interrupted first-write registration can
  recover an orphan key only before any registry or ciphertext exists. Epoch 1, no automatic rotation.
- Additive Room v6: vault_keys, vault_notebooks and vault_notes. Historical schemas v1–5
  unchanged. Payloads encrypted before SQL; profile/notebook scope and optimistic revision checks.
  Source deletion does not cascade notes. Routing IDs, revision, kind and epoch are not secret.
- Foreground, focus, device lock, interactivity and active-profile session checks; invalidation,
  cancellation and guarded publication primitives. MainActivity and StudyViewModel invalidate
  sessions on relevant lifecycle/profile events. Focus loss conservatively revokes the session.

No production note consumer, note UI, export, decrypted search index or new reader feature is
exposed by this slice. The internal vault repository and session APIs are exercised by synthetic tests.

## Development evidence (successive candidates, not one final integrated run)

| Checkpoint | Qualified scope | Result |
|---|---|---|
| A-R2 | Official codec tests; API 30, 34, 35 actual Keystore probes | 8 JVM; 9 Android |
| B1-R2 | Codec, registry and session policy | 23 JVM (includes 8 codec) |
| B2-R2 | Codec, registry, session, payload; Room v1–5 migration and repository integration on API 35 | 28 JVM (includes 23); 10 Android |
| B3 | Lifecycle policy; actual device adapter and repository integration | 7 new JVM; 2 Android |
| B4 | Synthetic credential lifecycle, reboot and plaintext-canary inspection on dedicated API 30/34/35 AVDs | 27 executions (24 verification, 3 cleanup) |
| B5-R3 | Higher-version same-signer Core test package replacement on dedicated API 30/34/35 AVDs | 15 executions (12 verification, 3 cleanup) |

35 distinct new JVM tests and 63 cumulative Android test executions at development checkpoints.
These totals are not a claim of final hosted coverage or final native regression.
The generated Room v6 schema SHA-256 is
`a9b64e1976ac4eb10c00308ed5615bc224632c219b698a9543adc86a6f695bd0`.

### Credential and upgrade results

B4: on each API level, the original synthetic fixture passed no-credential creation/read, process
restart, PIN addition, locked-session denial, unlock, PIN change, reboot, PIN removal and cleanup.
The API 30 run was interrupted and resumed on the original fixture; the incomplete second attempt
was not counted. The successful archive records the original UUID and all nine stages.
The synthetic canary was checked in UTF-8, UTF-16LE and UTF-16BE in database/WAL/SHM and
selected app-private files, preferences, cache, no-backup and device-protected storage. The scanner
has positive controls. This is marker detection, not proof of forensic or memory erasure.

B5: installed effective version 0 to explicit version 2 on all three devices; unchanged UID within
each device, same recorded signing certificate, and byte-identical fixture snapshots before install,
after install, after read and after process restart. The baseline and successor are **Core test APKs**,
not released Study APKs. Only temporary test manifest version metadata differed by design.
The production source inventory was not changed by B5. Production-package upgrade with actual user
notes is still required before release.

- Baseline APK: `a658c9f661568c73c4ec86c7e95bfd68fac4d43527d905d6b05e0350a91a261b`
- Successor APK: `44d68761ee4d4b9110dc6c3570e71b5dec2f8dc33297dc5c38cf1f7a723b4ca0`
- Recorded signer certificate: `d973035da832d4d5af23d3277b093645dc86f50fcc389e58cd694862b0d26a86`

### Evidence index

Raw archives remain outside Git in owner-controlled local storage. The following are archive
SHA-256 values, not signed attestations. The initial A-R2 9-test result was accepted from terminal
output; its reported archive hash was not independently inspected in this review.

| Archive | SHA-256 |
|---|---|
| `s03.1-b3-lifecycle-20261209-173922.zip` | `3b1ee1186dc9bf495c538a9e997d6659a226fb9c187cc91196fc9862e95a1a29` |
| `s03.1-b4-api30-20261209-180208.zip` | `30a4f369f12ef3dbfcf79d0b4c53531f83382f0c61cd5f5d98ca7d953398136e` |
| `s03.1-b4-api34-20261209-190353.zip` | `ca328b9ad6ec91555e71f827e4e79130da4a2f6da501bbface1ad560f6f71263` |
| `s03.1-b4-api35-20261209-191304.zip` | `0ad6e3d1907746a07292f1058e754b88816155778e65d98385b921f8baccea6e` |
| `s03.1-b2-persistence-20261209-171824.zip` | `89156df6785c7275790edb8b312681fc3587ad81c7579fcdfae851c4b0871f0a` |
| `s03.1-b5-api30-20261209-202551.zip` | `c716f062b342c3689ea777a1050ced91aa3d78ada31d054bd087c9fc25d711b9` |
| `s03.1-b5-api34-20261209-202623.zip` | `b22a67113fdeba585d03fe331ae9ecde38440d1e58dfd2953aa37be028cd39f9` |
| `s03.1-b5-api35-20261209-202658.zip` | `375c292fe3ba78dabf8611832c91134eb8d240c62886958e28450fa5da1ebaf3` |

## Residual risks and review decisions

- Four compiler deprecation warnings for Room beginTransaction/setTransactionSuccessful/endTransaction
  (two calls). Retain for this candidate pending quality-gate review: the synchronous commit boundary
  shares the session monitor and rechecks cancellation and active profile. No suppression or rule change.
  Replacing the transaction API requires proving equivalent serialization and commit authorization.
  Cancellation after a successful commit cannot undo it. Platform lock events can race with a commit;
  this is app policy, not cryptographic authentication or a guarantee of instantaneous revocation.
- Unknown/provider errors fail closed, but complete typed temporary/permanent recovery UX is not
  delivered. Device-bound key loss can be permanent. No key escrow, automatic replacement or restore.
- App lifecycle primitives are tested without a real protected notes screen. S03.2 must wire actual
  protected-screen entry/exit, result publication, draft/cache clearing, secure windows/Recents and
  usable recovery messaging; test these on actual UI before enabling notes. Explicit export and
  owner-approved recovery warnings are prerequisites for real-note persistence in production.
- Source anchor typing/selection, edition resolution UI, search, export and deletion are not yet
  qualified. AAD does not prevent replay of an entire valid historical row/database snapshot.
- No hardware-backed key assertion, physical-device claim, JVM zeroization claim or defense against
  compromised process/OS/authorized plaintext access. Existing reader metadata is not encrypted by
  this slice. Existing A03 and S02.SEC residual findings remain open.

## Integrated acceptance gates (pending)

1. Exact candidate hosted CI: all required workflows/checks, official Sonar new-code coverage >=80%,
   zero new-code duplication, no unresolved new security hotspots or new blocking security findings.
   Review actual reports, including deprecations and any new CodeQL/MobSF findings; no thresholds relaxed.
2. Once CI passes on the exact candidate, full E Ink native regression and strict existing visual
   comparison. No golden promotion. Phone targeted navigation/profile/lifecycle smoke is prudent
   because MainActivity and StudyViewModel changed; no major visual layout change is expected.
   Run full phone qualification if impact or smoke warrants it, and record the actual disposition.
3. Review evidence and owner acceptance before merge; no release, A04 remains Not run. Production
   note UI, export, physical-device and actual production-package upgrade qualification remain open.

## Integrated CI source-layout correction (PR #28)

Initial head `7375c608a285a59da5707872c2f6003f890c0fcd`: five workflows passed;
SonarCloud analysis stopped before scanning because `VaultDao.kt` contains only abstract
Room interface declarations and has no JaCoCo executable source lines. Hosted native tests
completed (38 Core, 8 Study). No official Sonar measures were obtained from that run.
Co-locate the two unchanged DAO declarations with their Room entities in `VaultRows.kt`,
consistent with `LibraryDocument.kt`. No SQL, type, schema, runtime logic, coverage guard,
coverage exclusion, or quality threshold changes. Earlier APK evidence remains historical;
require fresh integrated CI and final native qualification for the revised source layout.
