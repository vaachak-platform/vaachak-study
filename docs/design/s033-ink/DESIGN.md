# S03.3-UX v1-r1 — Offline handwriting and source-linked ink

**Status: V1 owner-approved; R1 precision eraser requested by owner.** This package is a browser design artifact, not an Android implementation, not an approved native golden, and not a security or hardware qualification.

Baseline: `e575e6d7d5f3acf007a5db4c2af25cff7e98f6f4`, tree `110a63fc1cb536bf73b7e77c66a1c92827f9ba05`. Preserve the approved V1 design and all UX02 native references. Applicable existing IDs: UX-S01-NAV, UX-S01-THEME, UX-S02-READER, UX-S03-SELECTION, UX-S03-NOTES, UX-S06-ACCESS, UX-S10-MULTIMODAL (basic handwriting is advanced into S03.3, not full recognition). New proposed IDs INK-01 through INK-10 below are additive.

## What changes and what stays

- Keep Today, Library, Notes, Tutor and Practice, the existing profile and settings routes, typography, neutral grayscale themes and adaptive rail/bottom navigation. No sixth destination, no global drawing overlay, no vendor-branded UI.
- Notes remains the single entry point for standalone text and handwriting. Add note chooses **Text note** or **Handwritten note**. Existing text editor, search, notebooks, permissions and export stay available. Handwritten items have a text label, not just an icon. One bounded canvas per note; users can create multiple notes in a notebook. Title required, typed caption optional. Search title/caption, not strokes. No OCR, handwriting recognition or cloud calls.
- Reader Add note uses the same choice. For a PDF it also offers **Mark up PDF page**. An ordinary PDF or EPUB reader never displays private ink; it is disposed before opening the protected editor. Re-enter only through the existing edition-bound route.
- PDF markup: dedicated protected editor showing a read-only render of the admitted page; stroke coordinates are canonical page coordinates independent of viewport, fit, zoom, pan or rotation. Save is a private linked annotation, not a modification of the original PDF. Blank-page handwritten notes may also link to a PDF page. Do not claim precise text highlighting. If the source is missing, changed or unavailable, display ink alone with an explicit state; do not silently remap. Reopen original source only after edition validation. PDF source page appearance in Dark/E Ink should retain readable page contrast while maintaining stable coordinate transforms.
- EPUB handwriting: blank/ruled page with source link to admitted reading locator; label **approximate reading position**. No ink painted over reflowable HTML, no claim of exact text selection.
- Full private editor hides normal shell navigation, includes title/notebook/caption, source label, prominent Save or Save & return, Cancel and Lock. Compact layout stacks metadata (collapsible if needed in implementation); wide layout side metadata, main canvas. Pinned tool/footer controls remain reachable with large font, keyboard, landscape and small heights. Minimum 48dp targets, labels not color-only. No hidden critical action in a horizontal toolbar; use wrapping or explicitly labeled overflow. A canvas cannot be made semantically equivalent to handwritten text by accessibility labels; provide accessible commands and typed caption, document limitations.
- Tools: monochrome pen, translucent grayscale highlighter, precision (partial-stroke) eraser, three widths, undo/redo, blank/ruled page, hand/pan mode. Pressure adjusts pen width on supported devices, deterministic fixed-width fallback for missing/invalid pressure; tilt and button gestures are not required. Touch gestures outside canvas work normally. Pen-first on capable devices, finger drawing explicitly enabled; on Leaf C the user chooses touch drawing by entering handwriting with the visible toggle enabled. Stylus down suppresses incidental touch; hand mode never creates ink; interrupted strokes cancel rather than commit ambiguous gestures. No promise of zero latency or perfect palm rejection. Vendor fast-ink paths only after evidence shows benefit and security remains intact.
- Saved note: preview, Edit, Open original source (when valid), Export saved note, Delete, Back to notebook. Save explicitly commits a revision; dirty leave requires confirmation. Lock, profile switch, screen lock and background revocation discard unsaved draft, clear in-memory content from presentation, retain saved revision. No automatic draft restore after process death; no new mandatory PIN. Revision conflict must preserve saved revision and show a clear non-destructive failure. Busy, storage/limit, key unavailable and authentication failure must be explicit, no plaintext fallback.
- Export: first release proposes **PNG ink-only** on a plain background, explicit saved-revision consent and Android SAF destination, fresh session revalidation after picker, bounded streaming and failure/cancellation messages. No PDF page pixels or metadata in default export, no automatic external writes. Existing text/Markdown exports unchanged. No annotated PDF export, editable interchange format or multipage PDF export in this slice. External copies are unencrypted; revocation cannot undo already-written provider bytes. Never stage plaintext locally. Delete is logical deletion, not secure erasure.

## R1 — Precision eraser clarification

The owner approved the ten V1 decisions, then requested erasing part of handwriting instead of an entire touched stroke. Precision erasure is the default eraser. Drag or tap a circular eraser to remove only intersecting ink, splitting a stroke into surviving fragments; nearby untouched ink, typed captions, paper rules and original PDF page pixels remain unchanged. Use thin/medium/thick eraser sizes independently of pen width. Sweep between samples so a quick drag does not leave gaps. Clip in canonical page coordinates, preserving surviving pressure, width and tool attributes in Android; the browser uses fixed-width samples. A completed drag is one undoable operation; redo reapplies it; a cancelled gesture restores the pre-gesture state. No-op erasures do not create history. Multiple intersecting strokes can be partially erased. Bounded fragment counts and point capacity must be enforced without partial commits or silently deleting remaining ink. The optional whole-stroke eraser is not required. Apply the same behavior to pen and highlighter in standalone, linked and PDF markup canvases. No new screen, storage model or approval of native behavior is implied.

## Screen contract

| ID | Proposed screen | Functional acceptance |
|---|---|---|
| INK-01 | Notebook list | Text/ink labels, title/caption search, open correct revision, profile isolation |
| INK-02 | Add note type | Existing text path preserved; correct standalone/PDF/EPUB choices; disabled on invalid source |
| INK-03 | Private standalone canvas | Tools, widths, partial-stroke erasure, pointer input, undo/redo, bounded capacity, save and reopen, large text |
| INK-04 | PDF reader entry | Existing reader functions unchanged; edition-bound entry; no private ink in ordinary reader |
| INK-05 | Protected PDF page markup | Canonical transform round-trip, zoom/rotation/crop, source immutable, missing/changed source ink-only state |
| INK-06 | EPUB reader entry | Correct source route and no reflow-coordinate overlay |
| INK-07 | Source-linked canvas | Save & return, source validation, repeat open, exact-byte relink; approximate locator label |
| INK-08 | Saved handwritten note | Read-only preview; edit/revision conflict; guarded delete; source jump |
| INK-09 | Export consent | Explicit plaintext consent, cancel and provider failure, fresh revision/lease, ink-only output |
| INK-10 | Locked/interrupted states | No private surface in background/Recents/screenshots; unsaved draft cleared; saved ink restored only with fresh lease |

Additional states to test in implementation: empty notebook, pen absent, rejected multitouch/obscured gesture, max ink capacity, corrupt payload, unavailable key, app killed during save, provider partial write, source unavailable, profile switch during asynchronous rendering, large font and orientation change. The browser demonstrates selected normal and error paths, not all Android states.

## Implementation boundary (not yet approved or implemented)

Existing `VaultPayload.details` is a bounded encrypted field (128 KiB UTF-8), and existing ciphertext-only notes table authenticates routing kind and revision. Evaluate a versioned bounded ink codec and separate immutable ink record kind using existing schema v7 if compatible. Validate legacy payloads, source links, text editing/search/export behavior, kind and envelope authentication, revision concurrency, memory bounds, deletion, profile isolation and lifecycle. Never assume schema reuse is safe solely because the field exists. If an additive schema is needed, provide generated schema, migration tests and exact-byte checks inside the implementation deliverable. No new plaintext columns or files; no logs of content. No weakening of 80% new-code coverage, 0% duplication, existing visual and security gates. Existing API 30/34/35 security matrix remains mandatory; native phone and E Ink regressions remain mandatory.

## Consolidated implementation plan

1. **S03.3-A**: architecture decision + codec + vault integration + protected standalone and source-linked handwriting UI + all relevant host/JVM, native, privacy, persistence and migration (if needed) tests in one package. Include device-aware input and pen tools; no separate schema-only or administrative checkpoints. Qualify the implemented subset before proceeding.
2. **S03.3-B**: PDF page markup and transforms, EPUB-linked workflow completion, PNG export, end-to-end physical device optimization/acceptance and full integrated regression, visual approval and CI. If a feature is unavailable on a device, document actual evidence and retain relevant acceptance status. No auto-promotion of goldens; existing captures remain protected. No production release at S03.3; S04, S05, S06 still follow.

## Device matrix

| Target | Role | Required evidence |
|---|---|---|
| Samsung Galaxy S25 Ultra | Compact phone + S Pen | Pen pressure, palm/touch behavior, editor layout, keyboard, rotation, source navigation, save/reopen/export, privacy and normal reader regression |
| BOOX Leaf C | Touch-only E Ink | Reader and Library, no stylus requirement, explicit finger drawing, e-ink theme, refresh/ghosting, accessibility and normal Notes |
| BOOX Note Air2 Plus | Primary E Ink stylus | Native pen pressure, stroke latency, ghosting, refresh, palm rejection, PDF transforms, pen/highlighter/eraser, undo/redo, save/reopen, source jumps and privacy |
| Existing API 30/34/35 AVDs | Security + native regression | Exact candidate APKs, full automated matrix, phone and E Ink layouts; no claims of physical stylus performance |

Titan 2 is not a Vaachak Study target. Capture actual OS/build, device input capabilities, display configuration and exact APK before hardware qualification; the browser device widths are illustrative, not hardware measurements. Real overlay attack-defense, Recents, recording, SAF provider, key failure and physical accessibility checks remain explicit release requirements.

## Owner decisions recorded

V1 approved; R1 is the owner-requested precision eraser refinement. The approved scope remains: (1) handwriting within Notes instead of a new destination; (2) a dedicated protected PDF page editor rather than always-visible in-reader ink; (3) EPUB blank canvas linked to approximate position; (4) monochrome toolset, one bounded page per note, explicit save and no unsaved recovery; (5) PNG ink-only export, typed captions/search; (6) device matrix and two consolidated implementation slices. Approval authorizes implementation of this proposal, not release, test passing, or replacement of native goldens.
