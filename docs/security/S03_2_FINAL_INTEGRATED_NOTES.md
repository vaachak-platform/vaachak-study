# S03.2-FINAL — Integrated private notes candidate

Baseline: Q01-FINAL merge `9930f185d69d2b7e4a536e75d064209c56c028ef`.
Status: implementation candidate; actual Android, hosted CI, owner visual review,
SAF/privacy manual qualification and final acceptance pending. No production release
or A04 completion implied.

## Private data and lifecycle

The Room v7 schema, AES-GCM envelope, key registry and approved no-mandatory-PIN
policy are unchanged. `ProtectedNotes` creates a per-owner lease through the existing
`VaultLifecycle`, routes worker results and errors through its publication gate,
and keeps the raw repository and session token internal to Core. The Study ViewModel
owns transient editor, search and collection state; lifecycle revocation cancels work
and clears these references. User edits require the same gate. Private editor
composition has no SaveableStateRegistry; there is no persistent draft or query
history. Explicit save/cancel and a discard warning are required. Backgrounding,
locking or changing profiles discards unsaved changes, not committed records.

Before the first eligible lease, the Activity sets FLAG_SECURE, disables descendant
autofill, installs its existing obscured-touch gate and hides overlay windows on
supported Android versions. The main window remains protected on revocation and
picker handoff. On leaving Notes, protection is released after two frame callbacks,
with pre-existing secure/autofill state restored. Reader dialogs are entered only
after protection is released. This is not reliable JVM memory erasure, OS/IME or
accessibility protection. Verify actual screenshots, Recents and screen-off behavior.

## Functionality and boundaries

Authenticated bounded notebook/note pages, empty-notebook-only deletion, standalone
notes, create/edit/delete with optimistic revision checks, private search, PDF page
anchors and approximate admitted EPUB positions. Reader tools expose explicit
linked-note creation; saving and source navigation revalidate the exact profile,
document ID, edition hash, format and actual reader position. Missing/changed or
unsupported source returns an explicit unavailable state. Exact relink of a missing
private copy can restore a link; deleting a document preserves its notes. A full
reimport with a new document ID is not silently treated as the same source.
Search is a cancellable bounded scan (500 processed records, 20 matches), explicitly
reports truncation and expires results after five minutes. No persistent index.
Notebook deletion requires an empty notebook, authenticated envelope and revision;
no cascade, moving notes, tombstones or forensic-deletion guarantee.

## Explicit export

One saved note at a time, Markdown or text. Warn before choosing a destination;
retain only profile/record/revision/format and the returned content URI in memory.
Do not carry plaintext or a live lease through the external activity. User confirms
again after return; reacquire a fresh eligible lease and read the exact revision.
No persisted URI grant or private plaintext staging file; bounded stream writes
check the lease before each chunk and at completion. Cancellation, stale revisions,
profile changes and partial provider writes fail closed; an empty or partial external
file may remain. The provider can block while a write is in progress and can retain
external copies. No implicit share, encrypted backup or recovery promise.

## Required qualification

Actual host checks and generated schema, focused Core on API 30/34/35, full Core and
Study native tests on E Ink and phone, CI and official coverage >=80%. Preserve all
existing goldens: the neutral Notes screen intentionally changes three captures;
review these explicitly. E Ink unaffected historical references must match exactly.
Phone historical reader reference differences need review. No screenshot bypass or
automatic baseline promotion. Run the actual SAF picker and partial-write/cancellation
checks, privacy/Recents, no-credential devices, profile switch, restart and accessibility
checks with synthetic data; inspect plaintext canaries in persistent state. Physical
acceptance and complete A04 remain open. Exact selection, on-page highlights,
underlines, research-specific fields and stylus/ink remain S03.3. Performance is
informational per owner decision; do not weaken functional/security checks.
