# S02.6 — Reader and Library closure candidate

Base: `db8319c5a5a7fdb2a4ed19e834d41b8252364fcc` (merged PR #22). Status: E Ink functional and owner visual acceptance recorded; archived reconciliation and final CI required before merge.

## Implemented scope

- UX-S02-WORKSPACE: Workspaces in Library opens a local workspace list. Create/rename/delete, explicitly select documents into multiple workspaces, and show a workspace-filtered Library. Delete a workspace removes memberships, not documents. Removing a document cascades memberships. Names are bounded to 60 characters and cleaned; maximum 128 workspaces per profile. Duplicate names are allowed and records have distinct IDs. Current workspace is a UI filter; it does not change the source edition or the global document collection. Use Show all documents to exit the filter. Import continues to add to the global Library; assignment is explicit.
- UX-S02-DETAIL: Edit metadata or relink opens a dialog. Title is required; author is optional; both use the existing metadata cleaning/length policy. Changes affect only the local document row, not the source, filename, identity, progress or bookmarks. Search and sorting use the updated title/author. DOI/year, independent tags and research fields are not introduced.
- Relink missing copy opens the Android system picker. The stream is bounded to the recorded size and SHA-256 checked against the existing admitted edition. Only a missing private copy is restored; any present file (including a corrupt one or dangling symlink) is not overwritten. Recheck active profile, pending-removal flag, identity and destination within the existing library mutex and transaction before a same-directory staged move. The fsynced stage is removed or recovered on subsequent operations. No URI permission persistence, network, file-parser changes or external file modifications. Different editions must be imported as separate entries; no implicit transfer of source references. A corrupt but present private file needs a separately designed recovery workflow.
- UX-S02-READER / S03 foundation: `PdfReaderSession.textRanges.capture(observed, start, endExclusive)` captures a bounded UTF-16 range within the complete isolated extracted page text. It validates the exact observed extraction against the current extraction and verifies document identity before and after. `resolve` returns that exact range only when the edition, page and full extracted-text fingerprint agree. It rejects truncation, changed extraction, stale profile, closed session, invalid indices, blank ranges and split surrogate pairs. Max range 4096 code units; API 35+ only. This API is not a raster-coordinate selection, persisted annotation, new selection gesture or EPUB text-range API. The existing selectable extracted-text panel remains available; S03 will connect actual selection to persistence.
- Room schema v5 adds only `workspaces` and `workspace_members` tables, indexes and cascading membership foreign keys. Migration 4→5 is additive; older upgrade chains remain registered. Keep schema 1–4 unchanged; generate schema 5 with actual KSP. No destructive migration or automatic downgrade.

Profile-bound writes reauthorize within Room transactions; workspace read queries require an active profile and membership joins check both document and workspace profile. The service validates both IDs before membership mutation; raw Room DAOs are internal engineering storage surfaces, not externally exposed authorization APIs. Production uses the existing singleton LibraryRepository and profile-keyed UI. No dependency, manifest, permission, signing, PDF worker protocol, or baseline changes.

## Acceptance

1. Verify exact clean base and apply the guarded candidate package. Run `bash tools/verify-local.sh` and compile Core/Study instrumentation APKs; inspect the actual generated `core/schemas/org.vaachak.study.core.StudyDatabase/5.json`. Check that old schemas and baseline references are untouched.
2. During stabilization, run the affected native test(s) only, followed by all unchanged hosted CI gates. After CI is green, execute one normal dedicated E Ink API 35 local regression run on the exact CI-green source. Expected inventory: 26 Core tests (22 existing plus one v4 migration and three closure tests) and 7 Study tests (six existing plus the separate Library management test). Test the actual v4 schema with preserved profiles, documents, position, EPUB/PDF bookmarks; new workspace membership and cascade. Verify cross-profile and pending-removal rejection, idempotent membership, metadata-only changes, exact-byte restore (PDF and EPUB), wrong same-size/oversized source rejection, profile switch during staging, existing copy rejection, progress and bookmark continuity, extracted text range resolution/rejection. Unit tests cover exact offsets, Unicode and truncation. Study UI exercises workspace create/rename/assign/filter/delete confirmation and metadata edits, and asserts the relink control. Actual system picker selection is not automated by this UI test; core restoration uses synthetic fixture streams.
3. Preserve 101 historical pinned PNGs and original receipts. The Library Workspaces button changes six empty/populated Library frames (three themes); details frames may also change due to the new management action. Review actual pixel diffs, not assumed counts. E Ink PDF jump still resolves through the approved S02.5 overlay. New modal captures `s026-workspace.png`, `s026-metadata.png` are supplemental actual native evidence, not new approved references. Existing 29 strict comparisons, masks/system-bar policy and QA thresholds are unchanged. The modal-only capture accepts both light/dark content without requiring a majority-bright dimmed background; still requires two equal sampled frames and monochrome. Do not rewrite historical baselines or receipts; owner approval is required for a separate overlay. Phone references remain strict and phone S02.6 remains unobserved unless qualified separately.
4. Review coverage and all five hosted CI workflows before full local regression; do not weaken thresholds. Requalify the affected scope and rerun required CI if source changes after CI. Review the final native evidence before merge. Existing eight isolated worker snapshots and aggregation remain required. This candidate is not a signed release or universal reader certification.

## Proposed residual scope after functional closure

- S03: persistent source-linked annotations/notes, actual selection handoff and exact EPUB ranges, research metadata and source-jump behavior. Do not represent approximate EPUB locators as exact selections.
- S09/advanced reader: embedded PDF outline support (current qualified PdfRenderer API does not expose a suitable document outline), full PDF raster selection/highlights, continuous page mode/crop and OCR where feasible; no substitute outline generated from guessed headings. Standalone tags/collections beyond workspace membership remain unimplemented.
- S06/release: wider corpus, API 30/physical phone and E Ink, larger font/rotation/accessibility, performance and signed distribution. Retain prior licensing/attribution obligations and unresolved dependency/security maintenance; no new license audit or release build in this candidate.

These are proposed scope dispositions, not an owner waiver of P0 requirements. A03 remains partially evidenced until outstanding requirements are implemented or explicitly re-scoped. Forward-only migration: restore a verified pre-upgrade backup for rollback; never open a v5 database with v4 production code or destructively recreate user data.

## Stabilization record — 2026-12-08

R1 local static gates and instrumentation compilation passed; KSP generated schema v5. Initial native Core failed on a legacy EPUB fixture; R2 used the previously qualified EPUB and all 26 Core tests passed. Study R2 stopped at the PDF Tools empty-bookmarks wait; subsequent runs reached Library management. R3 stopped at the workspace screenshot with the IME toolbar visible. R4 reached the metadata save but failed the `metadata-author` focus assertion. These are failed/partial native receipts, not final acceptance.

R5 moves the metadata focus and keyboard controller lookup inside the AlertDialog content, matching the workspace editor. Workspace and metadata checks now run as `StudyAppTest#libraryManagementAndMetadata`, separate from the existing shell/reader sequence. The original functional and modal capture assertions remain. The focused development run does not produce a full qualification receipt; both new frames are still required by the complete runner. See [qualification policy](QUALIFICATION_POLICY.md). Actual R5 Android compilation, targeted execution, hosted checks and final regression remain pending.


## R5.1 targeted acceptance — 2026-12-08

- Local quality verification and instrumentation compilation: PASS.
- Core instrumentation: 26/26 PASS on the earlier R2 candidate.
- R5 isolated test initially failed because Library was opened
  before fixtures were seeded through a separate Room instance.
- R5.1 seeds fixtures before reopening Library, preserving
  production database behavior and functional assertions.
- Targeted StudyAppTest#libraryManagementAndMetadata: 1/1 PASS.
- Workspace and metadata supplemental native captures: PASS.
- Targeted execution: 36 seconds.
- Run ID: `15a57eee382848d2bd543d69c7036d6c`.
- Tested source SHA-256: `eaf96c2dd5e442bdae758d6dbc81152ff19f689df5b04e9efd19e25fa300ce4d`.
- Tested debug APK SHA-256: `ed5b1caa9ae5b772a1940666d3a3bef66579131e2dc90b506271fc787f439ccf`.

The source fingerprint identifies the tested checkout before this
documentation update. Full native regression, official hosted
quality/security gates and owner visual approval remain pending.
No historical baseline was modified or promoted.

Per the owner-approved impact-based testing policy, proceed to
hosted CI before running full local regression.


## R6 hosted CI stabilization — 2026-12-08 (US Eastern)

The first PR candidate `26ae4abcfedf81ea28904d9c13b04b42f8bf3126`
passed Android CI, CodeQL and MobSF. Lint job 147947431437 failed
because the supplemental screenshot contract requires Pillow before the
visual virtual environment was provisioned. Run the contract in that
existing pinned environment; retain all contract tests and Lint gates.

Sonar job 147947431207 stopped before quality analysis. The downloaded
`sonar-reports` artifact 16235598720 (SHA-256
`aedeb49f5098a2cc6e0ac3504d593233a0b5026bcae18b83cbd4f669611e23b3`)
contains Core 26/26 and Study 6/7 results. The failure was the
`metadata-title` Focused=false assertion in LibraryManagementExercise:64,
not the previously observed author-field assertion. The R6 metadata
save action explicitly requests focus on the always-enabled Close
button after clearing editor focus, before dispatching the write. This
addresses possible keyboard-mode focus reassignment without disabling
editing or weakening assertions. The precise focus reassignment
mechanism has not been reproduced independently.

R6 targeted execution and hosted checks are pending; the full native
regression remains deferred until required CI is green. No quality
thresholds, security boundaries, approved references or test inventory
are changed.

## R6 owner-approved final reconciliation — 2026-12-08 (US Eastern)

PR #23 tested commit `3efe1b0c72af4fce311b4236615eb491538596d3`; all five hosted workflows passed (seven checks),
with official new-code coverage 86.64596273291926% and duplication 0.0%.
Local run `20261208-214032-eink`: Core 26/26, Study 7/7, native design checks 5/5,
eight isolated worker snapshots and 132 newly covered source lines.
The original native receipt remains FAIL solely for eight approved visual differences.

- Original archive SHA-256: `7fe16ff2eb4ce18ecce098f0b6fe1409fb66e512be33bfa6716bf2acf35a1b9d`.
- Original receipt SHA-256: `89e5edde8f59865b8e14538313f2084e84d2a1fb5ef1f2626203892d837a8c72`.
- Tested source SHA-256: `df4c4c6bfa918fbe9d2fabf897a7ecd581058f6e8b09013704d565d9be2d2b00`.
- Tested APK SHA-256: `e1b34dd82d8054c4e21eeddc791aaad458ffdbd219d787808fa4bdde9b87ccc1`.
- S02.6 overlay manifest SHA-256: `f74f2ae02bbbee168359fe7f0050c08cbb2274278a2236b88743a2659a2c1824`.
- Owner explicitly approved six Library button changes (3797/3826/3838 pixels
  for light/dark/E Ink, in both empty and populated views), and two details
  management sections (25567 pixels each), plus both supplemental modal captures.
- 21 of 29 original comparisons exact; no additional application-pixel exclusions.
- Preserve all 101 prior pinned PNGs and original receipts. The new overlay
  contains eight strict E Ink overrides and two supplemental captures, not phone references.

The reconciliation installer must reproduce the original reports and then obtain
29/29 exact matches on the same archived frames. Its separate ARCHIVED_REPLAY_PASS
record is not a fresh native PASS receipt. Final reference-only hosted CI and
security review remain required before merge. No Kotlin/Gradle/Room or app behavior
changes are made by reconciliation. Phone, wider accessibility, physical devices,
signed release and unimplemented A03/A04 requirements remain unqualified.

Security review: 21 warning findings reviewed as false positives (synthetic SQL,
Compose item keys, debug overlay inheritance); effective debug/release backup and
cleartext controls verified. Six advisory notes reviewed with owner agreement;
verify actual dismissal state separately. Tapjacking note #2 remains tracked in
S02.SEC. No scanner suppression or threshold relaxation.
