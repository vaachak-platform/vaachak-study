# S03.1-FINAL — Clean secure persistence baseline

Status: implementation candidate, qualification and owner acceptance pending. Baseline PR #28 head `480af70289a3154f67dc30af16f640bd0073cfea`. This decision supersedes v1–v6 compatibility for Study development only. It does not apply to Leisure Vaachak or authorize any physical device reset.

## Compatibility boundary

Room v7 is the first supported production-oriented schema. Remove the five handwritten migrations, their historical fixture tests, and active snapshots v1–v6 (Git history retains them). Generate 7.json using the repository's pinned Room/KSP build; commit the generated file, never hand-author it. There is deliberately no v6→v7 migration or destructive fallback. An unsupported existing database must fail open/initialization rather than silently delete data. Only explicitly approved disposable development-app resets establish the new baseline. Every subsequent supported schema version requires non-destructive upgrade tests and retained schema exports. Source rollback is not a database downgrade.

## Current data classification

Domain types (`Profile`, `LibraryDocument`, bookmarks, `Workspace`) are distinct from ciphertext-bearing Room rows. Domain wrappers encrypt before writes, authenticate before reads, and sort decrypted values in memory with the original order semantics. All SQL parameters remain bound. Existing source and reader file paths use opaque IDs. Profile IDs and document IDs remain stable.

| Table | Protected content | Justified clear metadata |
|---|---|---|
| profiles | name, goal | opaque id, active selection bit |
| documents | raw SHA-256, format, filename, title, author including null, byte size, added time, reading position including null | opaque id, profile ID, keyed edition equality token, pending-removal bit |
| epub_bookmarks | locator, added time | IDs, keyed edition token |
| pdf_bookmarks | page number | IDs, keyed edition and page equality tokens |
| workspaces | name | opaque id, profile ID |
| workspace_members | none (relationship only) | required opaque IDs |
| vault_keys | existing authenticated proof | profile ID and epoch |
| vault_notebooks | existing record envelope | profile ID, record ID, epoch, revision |
| vault_notes | existing record envelope | ownership, record/parent/source IDs, kind, epoch, revision |

The SQLite file itself is not fully encrypted. Opaque IDs, row counts, relationships, status bits, equality patterns and approximate ciphertext sizes remain observable. The field-level metadata envelope authenticates version, profile and field/record identity; it does not authenticate mutable routing bits or prevent replay of older valid ciphertext for the same field. Existing vault AAD/record revision guarantees remain unchanged. Existing record-level encryption is not replaced by a database-wide password. No claims of protection against an adversary controlling the process, OS, unlocked app UI or Keystore service. Profile selection is an app policy, not cryptographic user authentication.

Imported PDF/EPUB source bytes remain in existing app-private no-backup storage. They are not newly encrypted by this database change. Existing isolated PDF descriptors and admitted EPUB resource boundary are preserved. File/asset encryption and its rendering integration require a separate design and qualification before any claim of comprehensive private-content encryption. No production notes, stylus canvas, AI, sync or recovery UI is introduced here. The display-mode preference is non-sensitive; library free-text search is transient and reset on profile change. No comprehensive audit of all OS task snapshots is claimed.

## Keys and transaction boundary

Separate AndroidKeyStore AES-256-GCM and HMAC-SHA-256 keys per profile for metadata and equality lookup; versioned aliases separate from existing vault keys. Provider-generated 96-bit nonce, 128-bit tag, bounded UTF-8 field, length-framed domain-separated associated data. Nullable strings are encrypted with a presence marker. No software fallback, exported key material or automatic recreation on read. Creation is allowed only during a new profile insertion. A failed first insertion can leave orphan aliases; never replace them; retry with a new generated profile ID. Missing key for an existing row fails closed. Production deletion/recovery/rotation policies need explicit future designs. No mandatory PIN/biometric: this is the approved S03.0 revised policy, not hardware-backed authentication. Native API 30/34/35 tests must validate actual provider behavior.

Keyed equality tokens are profile-scoped. Document edition tokens preserve duplicate detection; PDF page tokens bind profile, document, edition and page. Equality within scope is intentionally visible; the raw digest and page are not persisted as plaintext. Decrypt and verify document hash and PDF page token consistency. Existing profile authorization and exact source edition checks remain.

Vault commit uses supported synchronous Room `runInTransaction(Callable)`. The same reentrant guard is used by invalidation, begin, validation and the commit boundary. Acquire only after action work; check cancellation and current eligibility under the guard; retain the guard until the Room transaction returns. Do not nest a vault transaction. A failure before successful commit rolls back; cancellation after commit cannot undo it. Native rollback/orphan/concurrency tests and a JVM lock ordering test are required. Do not replace this with an unguarded suspend transaction.

## SQL and build policy

No direct owned runtime SQL, no direct test SQL for this baseline. Existing test corruption uses a bound ciphertext DAO method; stable fixture dates are provided by a deterministic import clock rather than SQL updates. CI lexical guard covers owned Kotlin/Java/SQL sources and fingerprints only the three reviewed **non-SQL** matches: URI rawQuery, ContentResolver display-name projection and the debug synthetic image provider query override (returns null). It checks the exact generated v7 column inventory. Room compile-time checking remains mandatory. Lexical scanning is not a formal proof against reflection, dependencies, malicious edits to the guard or arbitrary source obfuscation. Review changes to the guard, exceptions, crypto and schema as security-sensitive. No scanner suppression, exclusion expansion, threshold reduction or golden promotion.

## Roadmap extension contracts

Implement current features only; no unused future tables. Preserve UUID record identity, immutable owner, versioned payload/encryption domains, explicit revision semantics, typed source anchors with edition binding, and explicit repository boundaries. S03 notes/annotations reuse current vault and source anchors; S03.3 offline stylus stores encrypted vector strokes and protected assets, with an ink payload version and source-linked geometry. Do not store bitmap-only handwriting by default. S04 cards/exams and S05 curriculum/planning use typed, encrypted domain records with deterministic timing/scoring and no plaintext derived index. S07 AI must separate provider credentials, consented context and provenance. S08 portable sync requires a separately reviewed key-wrapping/recovery/conflict/replay protocol; non-exportable local keys are not transferable. S09 OCR/citations and S10 semantic/voice need bounded transient processing, protected derived assets and versioned source references. Basic stylus and actual BOOX Note Air 2 Plus API 30 testing are pre-production requirements; detailed UI/ink/low-latency design deferred. Production release still requires S06 physical phone/E Ink/stylus and signed artifact acceptance. Existing S02/A03 gaps remain tracked.

## Acceptance

Generate v7 schema; execute host checks, all eight hosted checks on exact commit, focused security on API 30/34/35 including actual screen-off revocation, complete E Ink regression with unchanged strict goldens and targeted phone smoke against the same APK. Test synthetic marker absence in live DB/WAL/SHM and app-private storage with positive controls and UTF-8/UTF-16 search; verify key loss, tamper rejection, HMAC scope, persistence, duplicate uniqueness, profile isolation, deletion cascades and injection binding. Inspect new scanner findings and final Sonar metrics, including explicit no-credential risk. Retain old evidence as historical only. No automated merge or release. This candidate does not establish A04, physical-device acceptance or signed production acceptance.

## Metadata key authorization — explicit risk disposition

The AES-256-GCM metadata encryption key and HMAC-SHA-256 lookup key are intentionally not user-authentication-bound (`setUserAuthenticationRequired(false)`, `setUnlockedDeviceRequired(false)`). This preserves the approved no-mandatory-credential policy, including no-credential API 30 devices. The two Sonar security findings are valid policy trade-offs, not false positives; this documentation does not mark them accepted. The owner must explicitly accept each residual risk in Sonar, or change the architecture before merge.

AES: an attacker able to execute under the authorized application UID/process may invoke the key to decrypt metadata without a fresh PIN or biometric. HMAC: that attacker may compute scoped equality tokens or test guessed values without a fresh credential. The Android sandbox, non-exportable Keystore keys, profile-scoped aliases, authenticated field identity, separate key domains, and failure on missing keys mitigate offline extraction and cross-profile misuse but do not enforce user presence or protect against a compromised authorized process/OS. Profile and foreground checks are application policy, not cryptographic user authentication. No software fallback, suppression, rule exclusion or quality-gate change is authorized. Native Keystore, key-loss, isolation and persistence evidence on API 30/34/35 remains mandatory.
