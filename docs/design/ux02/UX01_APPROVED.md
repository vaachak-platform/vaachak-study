# UX01 · Vaachak Study — integrated design specification

**Decision status:** Owner approved UX01 design direction on 2026-12-11. Native implementation and acceptance remain separate. Historical V1 assets remain pinned.

**Repository reference:** `vaachak-platform/vaachak-study`, PR #32, exact head `2bcef0dd4eee9f6db30df814979522f3be1c763b`, main `9930f185d69d2b7e4a536e75d064209c56c028ef`. Reviewed the existing V1 DESIGN_CONTRACT, SCREEN_MATRIX, DELIVERABLES, ROADMAP, S03_2_FINAL_INTEGRATED_NOTES, and actual NotesPanel, NoteEditorScreen, NotesExportUi, StudyNotesRouting, NotesPrivacy, NoteReaderNavigation and StudyContent at this head. The owner-provided E Ink screenshot from page 2 of text.pdf is the audit input. Earlier automated evidence remains valid for its tested candidate and scope.

## 01 · Executive design decision

Reading must be the primary experience. Common study actions should be directly visible, context-preserving, reversible where possible, and subordinate to the content rather than placed behind unrelated controls. The goal is a coherent Study application, not a new PDF viewer grafted onto a notes app. The proposed UX02 implementation revises the current S01/S02/S03.2 surface; later milestones adopt the same interaction grammar as engines become qualified.

The design intentionally retains the approved five primary destinations (Today, Library, Notes, Tutor, Practice), profile action and Settings. It does not introduce a sixth phone tab or a duplicate primary bar. Readers and editors use contextual chrome instead of the app tabs; the default path is reversible. The proposal is E Ink first, with independent phone, compact and landscape adaptations, not a scaled tablet image.

### Audit findings and disposition

| ID | Existing observation / source | Severity | Design response | Acceptance evidence |
|---|---|---|---|---|
| UX-A01 | Owner could not find PDF Tools; PageJump contains Tools inside navigation dialog. | High | Persistent Add note and Search, labeled More tools on compact; page jump only changes position. | First-time task study and semantic click path, not knowledge of hidden menu. |
| UX-A02 | Owner reports overlapping page/control areas; screenshot shows fit/zoom and bottom paging adjoining the document surface without a strong boundary. | High | Separate measured header, tool strip, bounded canvas and bottom navigation. Fit and zoom grouped under Display. | Native bounds assertions at all targeted configurations; no intersection; actual raster not clipped by chrome. |
| UX-A03 | ReaderNoteAction routes to Notes through StudyNotesRouting, leaving reading context. | High | Direct Add note, first-use disclosure if needed, contextual editor, Save & return at immutable source. | PDF and EPUB round trips, reader session disposal/reopen and exact edition check. |
| UX-A04 | NotesPanel and NoteEditorScreen use vertically stacked full-width buttons; editor mixes edit, delete, export and navigation. | High | Browse → saved-note detail → focused edit; persistent Save/Cancel; optional excerpt collapsed; destructive actions separated. | IME and scroll tests, revision conflicts, draft confirmation. |
| UX-A05 | Notes entry repeatedly shows long warnings. Existing explicit eligible lease is required. | Medium | Clear first-use disclosure, shorter subsequent explicit entry; Add note itself is the explicit entry action after disclosure. | Verify protection precedes plaintext and no automatic lease on resume. |
| UX-A06 | Source unavailable collapses into generic unavailable UI. | High | Explain missing copy vs changed edition vs deleted record; keep note, offer exact-copy recovery only when valid. | Same-byte relink, changed-byte rejection, deleted-ID rejection, cross-profile. |
| UX-A07 | Export consent/picker handoff and second confirmation are security-critical but easy to mistake for one step. | High | Named steps, neutral picker return, distinct Write plaintext copy action, explicit cancellation and partial-write states. | Real SAF provider tests, no carried plaintext or grant, revision check. |
| UX-A08 | Existing shell theme/navigation is approved but future content is limited. | Medium | Retain existing structural identity, improve purposeful empty and roadmap states; future feature previews never imply shipped capabilities. | Native navigation and accessibility, actual data only. |
| UX-A09 | Manual QA stopped for usability; current goldens measure appearance, not discoverability. | High | Approve task journeys and native usability, plus exact comparisons for unaffected frames. | Owner task completion without instructions for core note flows, visual and functional acceptance. |

## 02 · Information architecture and navigation

```
Today ── resume reader / goal / Library / protected Notes / future plan
Library ── All documents / filters / Workspaces ── Document details ── PDF or EPUB Reader
          └── import / edit metadata / exact-copy relink / remove / membership
Reader ── Add note ── [first-use notice only if needed] ── Editor ── Save & return
       ├── Search / Bookmarks / Text or Contents / Display / Focus
       └── future Select / Highlight / Underline / Ink / Research / Card draft
Notes ── Explicit private entry ── Notebooks ── Notebook ── Saved note ── Edit
      ├── Private search / linked source list
      ├── Original source ── revalidate ── Reader
      └── Export consent ── system picker ── neutral return ── confirm write ── result
Tutor ── future curriculum / lesson / progressive hints / diagnostic / plan / AI consent
Practice ── future cards / question bank / untimed practice / exam / review
Settings ── General / Appearance / Library & storage / Reading / Tutor & Practice /
             AI & providers / Sync & backup / About & privacy
```

- App header: active profile, Settings accessible label, app identity. Settings is a separate destination; wide rail may also include Settings. Profile selection is explicit; no hidden gesture.
- Wide layouts use primary rail and context-specific panes. Phone uses five labeled bottom tabs. Secondary screens show clear Back and heading. Reader and private editor hide primary tabs so accidental navigation does not destroy draft or leave reader. Android back: close temporary panel/dialog first, then confirm unsaved editor exit, then reader context, then parent. System back and visible Back share the same policy.
- A reader-to-note route carries a validated source reference and return context (not note text); do not persist private editor state or locators in Android saved state. Returning to reader may require close/reopen of the existing production session and restoration of admitted anchor. Do not keep an EPUB WebView live behind a protected editor if that violates renderer isolation. Tablet side pane may show the admitted source snapshot only if allowed and bounded; otherwise show source summary. Phone editor shows source chip instead of a squeezed live page. Native feasibility is a gate, not guaranteed by prototype.
- Note-to-source jump checks active profile, original document UUID, edition SHA-256, format and position. Show a neutral transition while releasing window protection only after private content is removed. Back to Notes opens a fresh eligible private entry, not an automatically restored note.

## 03 · Design system

### Color & typography

| Token | E Ink | Light | Dark |
|---|---|---|---|
| Background | #FFFFFF | #FAFAF7 | #151715 |
| Surface | #FFFFFF | #FFFFFF | #1F221F |
| Primary text | #000000 | #171A16 | #F5F5EF |
| Secondary text | #333333 | #51564E | #BBC3B8 |
| Divider | #999999 | #BFC4BA | #727B70 |
| Muted | #F1F1F1 | #ECEEE8 | #30352F |
| Primary action | black / white | #202620 / white | #F0F3EC / #141714 |
| Document surround | #DEDEDE | #E3E6DF | #303530 |

Proposed refinement of the Leisure-aligned V1 monochrome palette. Text and selection do not rely on hue; labels and border/shape reinforce state. Actual contrast must be measured in Compose and on hardware; divider borders are not substitutes for text contrast. No decorative shadows inside app (the browser review frame is outside app). No gradients, shimmer, infinite animation or automatic page turning. Use deliberate refresh only; physical E Ink behavior cannot be evaluated with a browser.

- Headings: 28sp main, 20sp section, 16sp body, 14sp supporting, 12–13sp only for compact metadata. Reader font follows independent user settings; default serif for EPUB. PDF raster respects page geometry, not CSS text reflow. Use platform fonts in native app; prototype uses system UI and Georgia for sample content. No external fonts.
- Spacing scale: 4/8/12/16/24/32dp. Page padding 16dp compact / 24dp wide; panel padding 16dp; 8dp gaps; 1dp outlines. Corner radius 6–10dp, restrained cards. Minimum 48 × 48dp interactive targets including icons, paging, dialog actions, navigation and dismiss. Labels are not tiny touch targets.
- One primary action per task screen: Import, Resume, Add note, Save & return, Open source, Write plaintext copy. Secondary controls outlined/ghost; destructive operations explicit nouns and separate confirmation. No icon-only destructive action. Keep Save/Cancel and primary navigation outside scrollable content; avoid sticky elements over the document.
- Accessible name and state for every control; text field labels remain visible. Selection state uses text plus outline, not hue alone. Use heading hierarchy, focus order, meaningful error announcements and focus restoration after dialogs. TalkBack, keyboard, switch access, IME, RTL and large font require native acceptance; not established by browser.

### Adaptive layout and geometry

The V1 720dp wide threshold / 920dp for font scale ≥1.3 is retained as an initial policy, not a reason to force two panes. Reference dimensions: E Ink 802×1069dp; phone 411×914dp; compact 360×640dp; landscape 914×411dp. Threshold and pane minimums are tested by measured available width after system insets. At short height or 2× text, use sequential screens and scrollable tools instead of overlaid controls. Avoid constraining text to a fixed number of lines where it hides essential labels.

Reader layout is a column: safe top inset, header (minimum 64dp normal), tool strip (48dp targets; short mode horizontally scrollable), weighted viewport (min height >0), bottom page controls (48dp targets plus 8–12dp spacing), safe bottom inset. The canvas is clipped to its own layout bounds; page raster is fit to the remaining viewport, or scrollable within it in zoom/fit-width. Pan gestures never extend into chrome. Wide tool pane takes its own width; compact sheet/pane takes its own vertical allocation, not a transparent overlay on page text. If the viewport would become too small, switch to full-screen panel with Back. Focus hides tool strip and paging while retaining visible Exit focus; do not rely exclusively on gesture.

Wide editor: approximately 49% editor / remaining source context, conditional on minimum useful widths. The editor column has source, notebook, title, body, expandable optional excerpt and a fixed action footer; on phone one column with source chip and IME-safe footer. If source rendering is unavailable, source summary remains. No second unprotected window may show private content. Avoid clipping or overlay during keyboard animation; prefer resize and scroll to focused control.

## 04 · Detailed screen contracts and flow acceptance

The illustrated flow atlas is the normative visual companion: each section shows sequential screen states, action labels and expected results, with tablet and phone images for current priority journeys. The prototype is an interactive browser model with synthetic data, not the app. The screen-state and branch contracts below apply to future native implementation.

| UX ID | Screens and primary flow | Branches / edge behavior | Milestone |
|---|---|---|---|
| UX-S01-NAV/TODAY | Today → resume; goal edit/save; fresh install → Import; library and Notes entries. | No fabricated progress or private previews on Today. Profile switch clears active routes/drafts. | UX02 |
| UX-S01-SETTINGS/THEME | Category selection → detail; wide two panes, narrow drill-down; appearance preview and persisted preference in native. | System theme follows platform; reader display independent; unsupported AI/sync labeled future. | UX02 / S07–08 |
| UX-S02-LIBRARY | Import → local picker → copied document → details → read; search/filter list/grid. | Invalid/locked/unsupported file, cancellation, duplicate edition, loading, storage failure. No broad permission. | UX02 |
| UX-S02-WORKSPACE | Workspace list → create → manage membership → filtered library; rename/delete. | Many-to-many membership; removing workspace does not remove document. Empty workspace shows import/return. | UX02 |
| UX-S02-DETAIL | Document details → edit title/author → save; show edition; manage source and links. | Source copy missing, pending removal, changed edition, exact-byte restore, deleted ID cannot relink by name. | UX02 |
| UX-S02-READER | PDF/EPUB direct reader chrome → next/previous/jump; search, bookmarks, display, focus; return. | PDF text extraction/search API 35+ only; image-only, invalid page, loading/error retry, no fake outline. EPUB admitted locator approximate. | UX02 |
| UX-S03-NOTES (linked) | Reader Add note → first-use disclosure if needed → contextual editor → Save & return → same source. | Choose/create notebook inline, required nonblank title, optional excerpt, cancel clean/draft discard, source unavailable, revision conflict. Note editor does not change location. | UX02 |
| UX-S03-NOTES (browse) | Open private notes → notebooks → notebook → saved note → edit/save; standalone create, rename, search. | Bounded 500-record scan, 20 hits, five-minute expiry, no result/truncated, error not silent empty. Empty notebook deletion only; preserve notes on source deletion. | UX02 |
| UX-S03-NOTES (source) | Saved note → Original source → validated reader; back to explicit Notes re-entry. | Missing copy offers original record restore; changed edition rejects; removed doc retains detached note; no cross-profile metadata disclosure. | UX02 |
| UX-S03-NOTES (export) | Saved detail → Export format → plaintext consent → Android picker → neutral returned destination → confirm write → result. | Cancellation before/after picker; missing/key unavailable/stale revision/profile change/invalid URI/provider failure; partial/empty file warning. | UX02 |
| UX-S03-SELECTION | Future select exact qualified range → contextual actions → highlight/underline/add note/card/AI preview → return. | Page/locator link is not text selection. Unsupported selection gated; range validation and geometry require real engine. | S03.3 / S04 / S07 |
| UX-S10-MULTIMODAL (basic ink subset) | Future pen mode → anchored canvas → pen/erase/undo/redo → save/discard. | PDF normalized page coordinates, EPUB separately anchored canvas (not reflow-stable raster), pressure/palm rejection/device support/interruptions. | S03.3; advanced S10 |
| UX-S09-ADVANCED (research subset) | Future research note fields → source and metadata review → save; technical note references. | Optional DOI/year/manual section; no invented citation, no assumed OCR. More advanced citation/OCR workflows S09. | S03.3 / S09 |
| UX-S04-PRACTICE/CARDS | Practice → due review → reveal → four ratings → next; question bank/quick practice; reviewed manual card draft. | Never rate hidden answer; actual queue deterministic; no fake persisted schedule. Source jump validates edition. | S04 |
| UX-S04-EXAM/REVIEW | Rules → start → navigate answers → submit confirm → locked review and source links. | Explicit unanswered count; answer changes before submission, monotonic deadline, process restart/pause policy, deterministic score. | S04 |
| UX-S05-TUTOR/PLAN | Offline curriculum → objective → guided lesson → hints → practice evidence; plan and goals. | Prerequisite and mastery derived from completed evidence, no invented percentages, offline independent of AI. | S05 |
| UX-S07-AI | Explicit configured provider + context preview + consent → request or failure; review drafts. | No hidden uploads, no silent provider fallback, offline denial, cancellation, citation/grounding and injection controls. | S07 |
| UX-S08-SYNC | Explicit enable / encrypted archive → validate → conflict review → restore. | Never silently overwrite, wrong key does not reset; offline retry and conflict protocol require approved design. | S08 |
| UX-S09/S10 | Advanced citation/OCR, voice/oral Tutor and handwriting recognition concept entry. | Not implemented as full engines or detailed advanced protocol; separate future feasibility and detailed review. | S09–10 |
| UX-S06-ACCESS | Cross-screen responsive layouts, semantic targets, focus, keyboard, errors and accessible confirmations. | Actual device + signed-release acceptance; E Ink panel refresh/ghosting/stylus require hardware. | All / S06 |

### Reader and note interaction specifics

- Current user task: "While reading page 2, create a linked note and continue reading." After first-use acknowledgement, tap Add note once, enter a title/body (previous notebook suggested only within active profile), tap Save & return once. First-use adds one explicit Continue. The goal is fewer navigation actions, not fewer security checks. Notebook creation inside the editor is optional and does not lose the draft. Do not store new private preference in plaintext; derive last-used notebook within an authenticated session or use a reviewed opaque routing preference; no persisted private title.
- Display the source chip with document title, page number (one-based display; zero-based domain index) or approximate EPUB chapter/locator. Distinguish future exact-range selection from page-level/approximate notes. Source binding is immutable. Use plain-language status: “Original source unavailable — your note is safe”, “Different edition — choose the original file.” If source disappears mid-create, reject creation or explicitly offer standalone conversion after owner decision; no silent detachment. Existing linked note body edit may succeed when source is missing, preserving immutable edition.
- Save is explicit. A nonblank title, notebook selection and input byte bounds required; show field-level validation rather than exception details. Busy state disables duplicate submission; success only after actual transaction commits, not before. On ordinary cancel dirty, ask Keep editing / Discard. On external revocation, clear plaintext immediately without a blocking confirmation; neutral message states unsaved changes were lost, saved data remains. No autosaved private draft, no plaintext saved state, no background commit.
- Saved note detail separates Edit, Open source, Export and Delete. Export unavailable while dirty; saved revision must be re-read, not editor draft. Destructive confirmation with overlay and obscured-touch protection; notebook delete only if empty. No implicit move/cascade. Search paged/bounded, results expire, no persistent history. Browser simulates small sets; actual query/normalization/cancellation tests remain required.

## 05 · Security state machine (non-negotiable)

```
Neutral / locked ── explicit eligible entry + protection set BEFORE draw ── Active lease
Active lease ── validated operation + current token + active profile ── publish / commit
Active lease ── pause, screen-off, lock, focus loss, profile switch or leave ── revoke
revoke: cancel scope → clear draft, editor, results, private route refs → neutral surface
neutral return: no auto-decryption; protection released only after private frames removed
Export: active saved revision → consent → opaque ticket → revoke → external picker
       → neutral return + chosen URI → explicit write → fresh lease + exact revision
       → bounded streaming → success or cancelled/partial warning → clear ticket
```

Preserve Room v7, AndroidKeyStore key registry, per-record AES-GCM and authenticated routing metadata, existing eligibility/commit lock and profile checks. No mandatory credential or new PIN. No weakened security, cached decrypted source data, plaintext SQL field, persistent query, private saved-state registry, automatic export, or persisted URI permission. No secret, note body, title, anchor or query in logs, analytics, diagnostics, crash payload, Recents or ordinary reader screenshots. FLAG_SECURE before private draw, autofill disabled for protected content, overlay restriction/obscured-touch guard, neutral Recents and cleanup. Protection remains until private composition is gone, including picker return. No debug screenshot bypass. Ordinary document content not independently encrypted by note vault; device-bound keys can be lost. Logical deletion not forensic erasure. No cryptographic authentication guarantee for accessible active profile or compromised OS/IME/accessibility. Tests use synthetic data.

Protected UI design in the browser is a visual simulation only. Browser state stores synthetic values in memory, no persistence/network, but is **not** protected storage or real FLAG_SECURE. Simulate lock is an explicit demo control; real revocation must happen on lifecycle events. Native activity ownership, secure pane and return-to-reader resource lifecycle need design review against current `VaultLifecycle`, `NotesPrivacy`, `StudyNotesRouting`, `EpubSession` and PDF worker. Keep the strict containment and reader authorization boundaries.

## 06 · Loading, errors, recovery and accessible interaction

| Condition | Visible action / content | Must not happen |
|---|---|---|
| No library / notebook / note / results | Honest empty state with next action; search query clear, import or create. | Fake documents, sample production progress. |
| Loading/opening | Fixed-size neutral progress and Cancel/Back; prevent repeated open; bounded asynchronous work. | Unresponsive overlay or plaintext stale UI. |
| Invalid import or renderer failure | Plain-language cause where verified, Retry/Choose another/Return. | Reveal private paths, loop retry forever, bypass admission. |
| Invalid page / location | Inline range help, keep current position; no jump. | Clamp bad typed values silently. |
| Corruption/key failure | “Notes unavailable”; keep ciphertext, no reset, recovery limitations and return. | Silent empty list, automatic replacement key, plaintext fallback. |
| Revision conflict | Reload saved version / Keep draft / discard explicitly. | Silent last-write-wins. |
| Interrupted editing | Ordinary exit confirmation; forced revocation neutral, unsaved lost. | Persist secret draft or stale callback. |
| Export picker cancelled | No bytes written; provider may leave empty file. | Claim external deletion. |
| Provider partial write | Clear failure/partial status, tell user to inspect destination. | Claim success or attempt unapproved provider deletion. |
| Device capability absent | Name requirement (API 35 PDF text; future pen engine; unavailable AI). | Unsupported controls pretending to work. |

Native acceptance: keyboard and IME do not obscure title/body/save; TalkBack announces controls, tab selected state, dialog purpose, source reference and status; modal focus confined and restored; target ≥48dp; text scale 1.0/1.3/2.0; portrait, landscape, short heights; high contrast and no hue-only information. Verify phone and E Ink separately. The static atlas illustrates normal scale plus selected large-font/layout examples; not every permutation is visually certified.

## 07 · Implementation and qualification plan

One integrated UX02 branch/PR strategy should be decided after owner approval. Preserve PR #32 and its accepted R2 automated evidence; no merge while manual acceptance and CI remain open. Prefer continuing the existing feature branch with the owner-approved design, keeping linear history and exact diff guards. No remote or repository mutations from this package.

1. Adopt design spec as a proposed V2 overlay, retaining V1 and all historical native references. Update traceability only on owner approval; do not auto-replace golden hashes.
2. Implement shared shell, reader tool chrome, viewport sizing and contextual navigation. Keep existing native reader sessions, isolation, import and metadata boundaries; no broad permission or new engine solely for UI. Unit-test sizing and routing. Implement protected note editor/browser and fresh lease export handoff without changing approved storage/key policy. Explicit review for source preview feasibility and any new persisted preference.
3. Address open SonarCloud PR #32 findings: reduce ProtectedNotes cognitive complexity (16→≤15) via cohesive helpers; evaluate the two dispatcher findings in VaultNoteExport/VaultNoteSearch **without moving blocking provider output, normalization or decrypt work to Main**; remove proven redundant NotesSession null check. Verify actual dispatch requirements rather than mechanically applying rule suggestions. Current official coverage 75.03% on 864 new lines (coverage includes conditions); duplication 0%, hotspots 0, four maintainability findings. Do not weaken tests, exclusions or quality gate. Add behavior tests for NotesSessionExtras, export handoff and cancellation/stale/partial, search expiry/truncation, draft and routing cases, and source-validation branches. Recalculate official new-code coverage after UI change; cannot predict result from old denominator. Require ≥80%, duplication ≤3%, review issues and hotspots; all eight hosted checks.
4. Host verification (Detekt, Lint, Room/KSP, JVM, instrumentation APKs), focused affected native tests on dedicated API30/34/35, full E Ink and phone regression per qualification policy. Preserve unaffected exact goldens and obtain explicit approval for changed images. Record source, tree, APK hashes and evidence. No repeated performance benchmark gate per owner decision. Actual native rendering, privacy, SAF, accessibility and no-credential device tests remain required. Re-run full integrated regression for exact final candidate per policy.
5. Resume manual QA using synthetic PDF/EPUB. Observe discovery, linked note save/return without step instructions, cancellation, export actual file provider, missing copy/edition, private screenshot/Recents/lock cleanup, isolation and leakage. User approval of usability is distinct from screenshot approval. Do not mark A04 complete until remaining selection/annotation and S03 scope are qualified or explicitly re-scoped. Physical BOOX Note Air 2 Plus acceptance for real pen and E Ink behavior and physical signed release gates remain S06.

### Acceptance matrix for UX02 owner review

| Case | Expected outcome |
|---|---|
| Reader discovery | First-time reviewer finds Add note without being told to open page jump. Page jump only navigation. |
| Canvas bounds | Header, strip, canvas, footer non-overlapping in every configuration; fitted page not hidden by controls; scroll/zoom bounded. |
| Linked note first/repeat | First-use disclosure only when needed, current profile notebook suggestion, save returns exact source; repeat no unnecessary intermediate Notes browser. |
| Draft and errors | Dirty exit confirmation; lock discards immediately; unavailable and stale source/revision explained, no unauthorized write. |
| Notebook/search | Create, rename, browse, standalone/edit, private bounded search and expiry, empty-only delete, no cross-profile. |
| Export | Both formats, actual SAF, cancel before/after, fresh lease, stale revision, provider partial write, no plaintext temp/cache. |
| Protection | FLAG_SECURE before private draw; Recents, screenshot/recording, overlay, autofill and lifecycle checks; ordinary reader screenshots remain possible. |
| Responsive | All required viewports/font scales; native IME and TalkBack; no clipped essential actions. |
| CI | All checks green, coverage ≥80%, duplication ≤3%, zero unresolved new security findings, four Sonar items reviewed. |

## 08 · Decisions for owner approval / prototype limits

Approve or request changes to: (D1) retained five primary tabs and context-specific reader/editor screens; (D2) direct Add note and Search, labeled More tools on phones; (D3) contextual editor and last-used notebook suggestion, optional excerpt collapsed, title required; (D4) first-use recovery disclosure / concise explicit reopen and two-stage plaintext export; (D5) E Ink monochrome and responsive split/sequence policy; (D6) visual design of current journeys; (D7) future selection, research, stylus and learning design direction, not permission to implement unsupported features; (D8) revised implementation/test sequence, no merge of PR #32 yet.

Browser prototype contains synthetic, in-memory state. No Android source changes, no installation, no actual PDF/EPUB rendering (sample typeset text is illustrative), no device data or file picker, no real SAF export, cryptography/KeyStore, lifecycle enforcement, network, accounts, OCR, voice, AI, sync, real scheduling or exam timer. The drawing surface is a simple pointer-event model, not palm rejection or production vector persistence. Exact selection and advanced future features are representative interaction concepts, not fully specified technical implementations. System theme approximated in preview; system insets, hardware refresh, IME, contrast, screen readers and native accessibility need separate verification. Browser state can be inspected by developer tools; never enter real private data. No external libraries or assets. Reload resets the sample session. Review artifacts are not Android golden images. This package proposes interaction design; owner may request refinements before UX02.
