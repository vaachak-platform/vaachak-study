# S03.0 — Encryption-at-rest and source-linked annotation architecture

**Superseding candidate:** [S03.1 clean secure baseline](S03_1_SECURE_BASELINE.md) retires legacy schema support and expands metadata encryption. This original approval is retained as historical evidence; no mandatory credential policy change.

**Status: owner-approved architecture; implementation and qualification pending.** 2026-12-09.
Baseline: `312d05c9c06a1b10567615fdeb6fda72acdea309` (merged PR #24).
This is a design decision record, not implemented security, A04 acceptance or a release.

## 1. Goal and scope

S03 delivers persistent source-linked notes, notebooks, highlights/underlines, local search,
Markdown/text export, research metadata and technical reference notes. Follow UX-S03-NOTES
and UX-S03-SELECTION. Preserve original document bytes, exact-edition relink, profile
isolation, offline operation, and API 30 minimum. S02/A03 remains partially qualified;
S03 may not imply support for unavailable reader features.

The recommended design protects new private note/research content against disclosure from
copied app databases, WAL files, ordinary backups and offline inspection without the key.
It adds foreground/session and profile checks before decryption, not a cryptographic user-authentication boundary. It does not protect
plaintext against an attacker controlling the running process or OS, an authorized export,
malicious accessibility/IME, or someone with access to the active profile on an accessible device.

## 2. Options and approved decision

| Option | Assessment |
|---|---|
| OS sandbox/FBE only | Keep existing reader baseline; insufficient for new note content. |
| Per-record authenticated encryption | Approved. Reuse Room; encrypt sensitive content before SQL, no native DB dependency. Explicit metadata leakage and search costs. |
| Whole encrypted database | Revisit if existing metadata, relationships or full index must be confidential; additional dependency, migration, key availability and compatibility review required. |
| User-controlled encrypted portable archive | Separate format/key recovery protocol; design and qualify before S08 sync/restore, or earlier if owner requires recovery. |

No claim of whole-database, whole-library, hardware-backed, StrongBox or forensic-deletion
protection. If metadata/linkage leakage is unacceptable, stop and revise the design before S03.1.

## 3. Data classification and persistence

| Class | Examples | Approved treatment |
|---|---|---|
| Existing library data | Files, titles/authors, profile names/goals, workspace names, progress, bookmarks | Unchanged OS/private-storage protection; not independently encrypted. |
| New private content | Note/notebook titles and body, excerpts, tags, selected text, anchors/geometry/locators, DOI/year, research/manual fields | Encrypt before Room insert/update; no plaintext shadow columns, FTS or saved-state persistence. |
| Minimal routing metadata | Random record/profile IDs, record kind, parent/source IDs where needed, revision, key epoch, envelope version | Plaintext only where necessary for routing, constraints and migration; authenticated as AAD. Reveals counts, relationships, approximate size and update activity. |
| Transient decrypted content | Editor state, search, source jumps, preview | Bounded memory in eligible active-profile foreground session; no persisted caches, clipboard by default, log/analytics/crash payload or automatic export. |
| Explicit export | User-selected Markdown/text | Clearly labeled plaintext outside app boundary after confirmation; document provider may retain/copy it. |

Existing document titles, filenames and document hashes may already be plaintext. New notes
must not duplicate quoted content, locators, research labels or note titles into those fields.
Search results, snippets, sorting and notebook labels use decrypted memory only. No persistent
blind index in S03 (equality/frequency leakage and token/key complexity). No automatic indexing
of imported document contents in this change.

## 4. Key lifecycle and authentication

- AndroidKeyStore AES-256 key per profile and key epoch, non-exportable via application API;
  generated with AES/GCM/NoPadding, encrypt/decrypt purposes, randomized encryption required.
  Key aliases are deterministic from validated random profile UUID and epoch, separate from
  Leisure, credentials and debug/release application identities. No key bytes in Room, files,
  preferences, source, logs or backups. Do not assume hardware security; inspect KeyInfo and
  report capability without key material. No software-key fallback.
- Approved initial key policy: `setUserAuthenticationRequired(false)` and
  `setUnlockedDeviceRequired(false)` consistently across supported Android versions.
  No `setUserAuthenticationParameters`, device-credential or biometric prompt, secure-screen-lock
  prerequisite, or app-specific password for routine note creation, editing, search, reading,
  deletion or export. No PIN is requested by Study; existing Android lock-screen behavior is
  unchanged. A secure device lock is recommended, not required. This is the intended Keystore
  policy, not a recovery fallback, and does not authorize plaintext or software-key fallback.
- Rationale: Leisure PR #96 removed extra routine credential prompts but retained secure-device
  eligibility. Study must support E Ink devices with None/Swipe lock screens. Android documents
  invalidation of authentication-bound keys when a secure lock is disabled/reset and bugs in
  unlocked-device-required keys on API 31–34, including key deletion after lock removal.
  Do not copy Leisure's unlocked-device-required setting or conditionally vary keys by SDK.
  See the Android KeyGenParameterSpec reference below and
  [Leisure PR #96](https://github.com/vaachak-platform/vaachak-mobile/pull/96).
- Application session: authorize only the current active profile while the notes UI is in the
  foreground and the device is interactive and not reported locked. Do not depend on a configured
  credential for eligibility. Clear decrypted UI/search/cache state and cancel in-flight work on
  background, screen-off/lock, profile switch, or leaving protected content; reject stale completions
  using a session generation token and recheck at plaintext return and commit boundaries. Reopen
  normally when eligible; no system PIN, no five-minute forced reauthentication. Bound decrypted
  caches and expire idle search results after five minutes; do not interrupt active editing on a timer.
  Provide explicit save/cancel and clear unsaved-draft behavior; no silent loss of committed edits,
  plaintext saved-state, background write of stale data or plaintext draft fallback. No reliable JVM
  memory-erasure claim. SAF/prompt lifecycle must not return stale plaintext after a session ends.
- Session checks are application policy, not Keystore-enforced recent authentication or locked-state
  restriction. An attacker controlling the running app or with access to an active profile may use
  the keys. Profiles are not separate OS principals. An optional authenticated vault is a separate
  enhancement, with independently reviewed key migration, recovery, no forced lock-screen setup,
  and explicit opt-in. Do not retrofit key flags or silently replace an existing key.
- First use: serialize initialization per profile; if existing ciphertext or a key registry references
  an absent alias, return KeyUnavailable, never create a replacement under that alias. Crash between
  key generation and registry publication must be recoverable without discarding ciphertext;
  persist no records until the registered key exists and can perform an authenticated round trip.
- On session invalidation, clear plaintext and reopen only when foreground/profile eligibility returns.
  On missing/invalidation/permanent key errors,
  keep rows intact and expose a non-sensitive recovery state. No destructive Room fallback, automatic
  key deletion, replacement key creation for existing ciphertext, or silent empty list. Temporary
  Keystore failure is distinguishable from permanent loss where platform supports it; unknown is
  fail-closed. Ordinary lock setup/change/removal must not be a designed key dependency; qualify those transitions.
  Keystore loss, factory reset, app uninstall or other platform failures may permanently destroy access.
- Epoch is versioned from day one. No automatic rotation in initial implementation. Future rotation
  must keep both epochs until every record is atomically re-encrypted and verified, retain interrupted
  progress, and retire old keys only after reviewed recovery checks. No ciphertext reset on downgrade.
- Recovery decision: initial device-bound storage has no key escrow; warn before enabling notes.
  S03 explicit user-owned readable export is not an encrypted recovery archive and may not preserve
  all relational state. Never promise recovery after key loss. Do not expose real-note persistence in
  a production release before export and owner-approved recovery limitations are available. Encrypted
  portable restore requires a separate reviewed password/KDF/AEAD format, not reuse of device keys.

## 5. Record envelope contract

Use standard JCA Cipher with AndroidKeyStore. For v1, fix AES-256-GCM, provider-generated
96-bit nonce (validate actual length), 128-bit authentication tag, fresh Cipher for each encryption,
no caller-supplied encryption IV. Use bounded binary envelope: magic, format version, key epoch,
nonce and ciphertext+tag with explicit lengths and strict trailing-byte rejection. Version/epoch
and type are authenticated; malformed sizes, unknown version, bad tag, wrong profile/key or wrong
identity fail closed. Validate maximum sizes before allocating/decrypting. Proposed per-record
encoded payload cap 256 KiB; note body 64 KiB UTF-8, title 1 KiB, excerpt 16 KiB, locator 16 KiB;
these caps are to be checked in implementation on encoded bytes, including other fields.

AAD: canonical length-prefixed UTF-8 or fixed-width big-endian encoding of domain separator,
format version, record kind, key epoch, profile UUID, record UUID, parent/source IDs (explicit
null marker), source edition identity if stored outside payload, and monotonically increasing row
revision. Every plaintext routing field used for security-sensitive decisions is included. No string
concatenation ambiguity. Mutable AAD metadata and revision require re-encryption in the same
transaction. Never release unverified plaintext. Validate decoded schema and bounds after AEAD.
AAD prevents cross-record/profile/type substitution; it does not prevent replay of an entire valid
older row or database snapshot. Local rollback prevention is out of scope and documented.

Proposed interfaces: NoteCipher / KeyAccess / VaultSession / NoteRepository. Pure Kotlin codec,
validation and AAD logic in :core; Android Keystore adapter in :core; UI uses typed result states,
not raw DAO or plaintext. Use injected fake adapters for JVM tests only, not production fallback.

## 6. Room and source integrity

Current `StudyDatabase` is version 5. S03.1/2 must introduce an additive generated schema (v6
if no intervening change), preserve all v1–5 migration paths, and test real upgrades and fresh install.
No migration of existing document bytes/metadata into this vault. New tables: vault key registry,
notebooks and annotations/notes with minimal scoped routing IDs and encrypted payload BLOBs.
Finalize actual entities/indices/FKs during implementation; use profile-scoped foreign keys or
transactional integrity checks with explicit isolation tests. DAO queries take active profile; repository
validates it again inside transactions and guards results with session generation. Do not hold a SQL
transaction across user confirmation or an external activity. Encrypt before writing; optimistic revision check, then
atomic update; reject lost-update conflict rather than overwriting silently. No plaintext SQL query
parameters for sensitive content. Verify DB/WAL/SHM, staging files, preferences and saved state with
unique synthetic canaries. SQLite deletion is logical only; ciphertext may remain in free pages.

Source anchors are typed and versioned; bind profile, source document ID and SHA-256. PDF page
anchors must distinguish page-only from extracted text-range anchors; validate range against the
same edition and extraction algorithm/version. Exact EPUB locator/range and raster highlighting
require genuine selection integration and verification, not a guessed locator or page approximation.
On missing source, preserve encrypted note and quote; exact-byte relink restores source resolution.
Changed edition, invalid range or unsupported extraction yields explicit unavailable/changed-source
state, no silent re-anchoring. Document deletion must not silently delete notes: retain detached
source identity and show missing source, with explicit user-controlled note deletion. Do not add a
CASCADE from document to notes. Notebook deletion requires clear preserve/move/delete policy and
protected confirmation. Cross-profile source jumps must fail without revealing metadata.

## 7. Search, UI and export

Search only in an eligible foreground session for the active profile. Bounded paged decryption, cancellable off-main
work, Unicode normalization for user query, deterministic matching and ranking. No plaintext FTS,
query history, background indexing or whole-vault materialization. Benchmark 100/1,000/10,000
synthetic records with measured p50/p95, memory and cancellation on E Ink; set performance budgets
from evidence rather than inventing release limits. Report corruption or key-unavailable records explicitly.

Private note/editor/search/preview windows require selective FLAG_SECURE and neutral Recents
state by default; normal reader screenshots remain available. Apply before private content is drawn,
including dialogs, and clear only after leaving sensitive content. No debug-only bypass. Protected
screenshots must be tested for redaction; use synthetic data and non-sensitive inactive/error-state captures
plus functional/accessibility assertions, and separately review layout without disabling real privacy.
Verify API 30 and 35, TalkBack, keyboard/IME and actual device behavior; FLAG_SECURE is not a
complete defense against accessibility services, cameras or compromised OS. Use existing guarded
confirmation pattern for destructive note actions. Require an eligible active-profile session and explicit confirmation for export; confirm
plaintext destination/retention explicitly. Write through SAF only after validation, no private plaintext
temporary file. Report partial provider writes honestly; external copies cannot be revoked. No implicit
share, cloud sync or network permission. Treat Markdown/text as data, not executable content.

## 8. Implementation and acceptance sequence

| Slice | Integrated exit evidence |
|---|---|
| S03.0 | Owner approves data classification, authentication, recovery, screenshot policy and residual reader scope. Documentation only. |
| S03.1 | Keystore/codec/session and encrypted repository + additive schema and migration fixtures; no production private-note UI until recovery/export readiness. |
| S03.2 | Integrated notebooks/notes CRUD, protected UI, search, source jump, explicit export and missing/changed edition states. |
| S03.3 | Actual PDF/EPUB selection/highlight/underline integration, research/manual metadata, UX-S03-SELECTION and UX-S03-NOTES; unsupported paths explicitly gated. |
| S03.4 | Integrated A04 qualification, migration/restore limitations, compact/E Ink/accessibility tests, final risk review. |

Treat slices as substantial integrated PRs; implementation order may be adjusted after reader
feasibility review. No A04 completion until the committed S03 contract is met or owner explicitly
re-scopes it. Embedded PDF outlines, continuous/crop and other A03 omissions remain tracked;
owner must approve any deferral rather than silently remove them.

Required checks before private persistence: JVM codec round trip, known-answer AES-GCM adapter
fixture with non-production key, mutation of every authenticated field/nonce/tag/ciphertext,
wrong key/profile, malformed/oversize/version, cancellation and conflict; actual Android Keystore on API 30, at least one API 31–34 device (prefer API 34), and API 35+
with None/Swipe and secure credentials; first save, edit, read, search, export, deletion, force-stop,
restart, reboot, upgrade, lock setup/change/removal, background/screen-off/profile switch and idle
cache expiry. Verify same existing key/epoch and plaintext round trip after lock transitions; no PIN
prompt, no forced credential setup, no key replacement, no plaintext fallback. Test missing key,
Keystore failure, interrupted initialization, concurrent writes, corrupt row and no silent reset.
Record exact OS/image/device and results; actual E Ink hardware without a secure lock remains a
release gate. Use only dedicated synthetic-data devices for lock changes; no physical user data reset.
A failure blocks the affected feature; investigate instead of adding mandatory authentication or
weakening encryption. Before real notes ship, verify recovery warnings and usable explicit export.
Inspect artifacts for unique plaintext canaries after create/edit/search/delete and process restart.
Test all historical Room migrations, exact source jumps, missing/changed edition and cross-profile
CRUD/search/export/deletion, user cancellation and provider partial write, no network permissions,
protected screenshot/Recents and normal reader screenshots. No actual user data in tests or CI.
Existing Detekt/Lint/CodeQL/MobSF/Sonar gates remain unchanged (new coverage >=80%); target
impacted tests before CI, full E Ink regression and strict historical visual comparison after green CI,
phone for major UI, actual API 30/31–34/35+ key-policy qualification and physical accessibility before security claims. Alert #2 remains
tracked; physical/signed-release S06 gates remain required. Do not promote goldens automatically.
Rollback after new data exists is not a simple APK downgrade: retain ciphertext and key registry,
block unsupported schema, provide reviewed forward repair/export. No destructive downgrade.

## 9. Owner approval — 2026-12-09

The owner approved all five original architecture decisions on 2026-12-09, then raised the
Leisure credential/Android lock dependency concern. By explicitly applying this revised approval,
the owner supersedes decision 2 below and accepts its corresponding residual risk. Decisions
1, 3, 4 and 5 remain unchanged in substance.

1. **Accepted:** per-record encryption with disclosed plaintext existing-library data,
   necessary routing metadata, relationship and size leakage. No whole-database or
   whole-library encryption claim.
2. **Accepted, revised:** no mandatory Android screen lock, extra PIN, biometric or app password;
   non-authentication-bound, non-unlocked-device-required Keystore keys. Foreground/profile checks,
   screen-off/background/session cleanup and bounded decrypted caches remain required. No claim of
   cryptographic user authentication or key unavailability on a locked device. An accessible active
   profile can decrypt its notes; optional stronger vault protection requires separate design approval.
3. **Accepted:** device-bound keys, no silent reset, permanent key-loss risk and explicit
   user-authorized plaintext export. No implicit key escrow or encrypted recovery claim.
4. **Accepted:** selectively protected private-note windows by default, ordinary reader
   screenshots preserved, and actual accessibility/privacy qualification before claims.
5. **Accepted:** staged S03 scope and explicit reconciliation of missing exact selection
   and remaining A03 work. This approval does not itself authorize any specific deferral
   of unsupported reader functionality or certify A03/A04.

The design approval gate is satisfied. After S03.0 merges, S03.1 may implement the
approved foundation. Actual secure persistence, production note UI, export readiness,
key-loss handling, API 30/31–34/35+ behavior and all other acceptance requirements in section 8
remain implementation and evidence gates. No security certification or release authorized.

## References

- [Android Keystore](https://developer.android.com/privacy-and-security/keystore)
- [KeyGenParameterSpec.Builder](https://developer.android.com/reference/android/security/keystore/KeyGenParameterSpec.Builder)
- [Secure sensitive activities](https://developer.android.com/security/fraud-prevention/activities)
- [S02 security hardening](S02_SECURITY_HARDENING.md)
- [Deliverable contracts](../product/DELIVERABLES.md), [acceptance matrix](../testing/ACCEPTANCE_MATRIX.md), [qualification policy](../testing/QUALIFICATION_POLICY.md)
