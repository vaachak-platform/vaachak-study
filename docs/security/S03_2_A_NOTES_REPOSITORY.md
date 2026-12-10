# S03.2-A — Protected notebook and note collections

The S03.1 Room v7 schema, ciphertext envelopes, key registration, profile isolation,
foreground vault lease and synchronous commit guard are unchanged. This increment
extends the internal repository; it does not expose private text to the Study UI.

## Collection contract

`VaultPageRequest` accepts a nullable UUID cursor and a limit from 1 through 20
(default 10). The cursor is the last returned ID, not an offset, capability,
chronological sort key or durable synchronization token. SQL uses bound parameters
and canonical UUID string order. It reads at most limit + 1 ciphertext rows;
every fetched row, including lookahead, is authenticated before returning the
page. No partial successful result is published after a decryption failure.
Notebook listing is empty for a new profile with no registry or records; it
never creates keys. Note listing requires an authenticated notebook and an
existing profile key. All calls retain active-profile and lease checks and the
existing transaction boundary. Pages contain private strings in memory and must
be published only through the lifecycle gate; callers must discard on revocation.

Cursor traversal is not a cross-request snapshot. Concurrent inserts before a
cursor may be missed and edits/deletes can affect a subsequent page. Refresh from
null after mutation. User-facing title/date sorting and search are future work.

## Deletion

Note deletion requires the existing profile key, authenticated note envelope and
matching expected revision. A bound conditional delete executes within the same
revocable transaction; stale revisions, missing rows, corrupt ciphertext, missing
keys and revoked leases fail closed. No cascading notebook/source deletion or
key deletion is introduced. Deletion removes a logical row, not forensic copies
in WAL/free pages, backups, exports or snapshots. No tombstones or sync semantics
are introduced; future synchronization must define them explicitly.

## Boundaries

Existing source associations are retained and linked notes survive source
removal. Typed edition-aware PDF/EPUB anchors, notebook deletion, UI, full-text
search, export and ink are out of scope. Existing S03.1 residual risks remain.

## Qualification

Run the full host verification and compile both instrumentation APKs. Run the
existing focused security suite plus VaultCollectionTest and actual screen-off
probe on dedicated API 30, 34 and 35 emulators. Preserve stage and aggregate ZIPs.
No earlier APK evidence is reused across this production change. The full E Ink
and phone regression will be required at S03.2-FINAL; it is not claimed here.
