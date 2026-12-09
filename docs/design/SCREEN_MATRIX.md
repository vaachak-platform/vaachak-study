# Approved design V1 — screen traceability

Status is **planned** unless fresh candidate evidence is reviewed. Owner design approval is not software acceptance. Scope S01 is the shell plus real goals/profiles/appearance only. Every delivery must cite applicable IDs in the PR, add behavioral assertions and screenshot evidence on the two local AVDs, and record deferred/non-observed cases. Retain the five hosted CI workflows, coverage and security requirements. See [design contract](v1/DESIGN_CONTRACT.md).

| ID | Screen / requirement | Delivery | Required acceptance |
|---|---|---|---|
| UX-S01-NAV | Primary navigation and header | S01 | Five labeled icon tabs; Settings and profile header actions; selected state; full touch targets; phone bottom / wide rail; back routing |
| UX-S01-TODAY | Today | S01 shell; S02–S05 content | Goal saved, profile-scoped, survives recreation; honest empty study session; later resume and due reviews |
| UX-S01-SETTINGS | Settings | S01 shell; S02–S08 details | Eight categories, narrow drill-down / wide two panes; actual profile and appearance controls, unavailable feature labels |
| UX-S01-STATES | Library, Notes, Tutor, Practice shell | S01 | Reach each destination; no sample data or active unsupported actions; correct empty/unavailable state |
| UX-S01-THEME | Light, Dark, E Ink, System | S01 | Monochrome theme, selected persistence; stable light/dark/E Ink frames; no color-only state |
| UX-S02-LIBRARY | Library | S02 | Local import, grid/list, search/filter, progress, empty/error states; no broad storage permission |
| UX-S02-WORKSPACE | Workspace | S02 | Organize local documents; profile isolation; create/edit and navigate |
| UX-S02-DETAIL | Document details | S02–S04 | Metadata, edition, progress and linked artifacts; missing source recovery |
| UX-S02-READER | Reader | S02 | Full-screen PDF/EPUB, navigation, source position, search/TOC/bookmark, display options |
| UX-S03-SELECTION | Reader contextual actions | S03–S05; AI S07 | Phone sheet / wide pane; exact source selection, notes and card drafts, Tutor route only when available |
| UX-S03-NOTES | Notes | S03 | Create/edit/filter, source jump, export, changed/missing source and empty states |
| UX-S04-PRACTICE | Practice | S04 | Due cards, question bank, untimed practice, exam setup, mistakes |
| UX-S04-CARDS | Flashcards | S04 | Reveal before rating, four ratings, source jump, deterministic scheduling |
| UX-S04-EXAM | Examination | S04 | Explicit rules, timer persistence, question navigation, confirmation, locked submission |
| UX-S04-REVIEW | Review | S04–S05 | Deterministic score, mistakes and explanations, source links |
| UX-S05-TUTOR | Tutor | S05; AI S07 | Offline curriculum, goals, hints, evidence-based mastery; separate consented AI mode |
| UX-S05-PLAN | Study plan | S05 | Local goals, tasks, due reviews; no invented progress |
| UX-S06-ACCESS | Cross-screen accessibility and release | Every delivery; S06 full qualification | Large font 1.3/2.0, compact and landscape, keyboard/focus, no clipping, signed APK and physical E Ink |
| UX-S07-AI | AI & providers / source Q&A | S07 | Provider identity, explicit consent, source grounding, no silent fallback, offline blocking |
| UX-S08-SYNC | Sync & backup | S08 | Explicit encrypted sync, conflicts, backup/restore, offline behavior |
| UX-S09-ADVANCED | Research and technical workspace | S09 | Owner-reviewed detailed designs, citations/OCR/manual workflows |
| UX-S10-MULTIMODAL | Voice/stylus/advanced learning | S10 | Owner-reviewed designs, qualified device capabilities, privacy and accessibility |

## Evidence rules

- Each `PASS` is for the executed scope, not the entire V1 contract. S01's native design report contains only five S01 IDs; later rows remain unimplemented.
- For each candidate: design version and fingerprint, actual APK SHA-256, source identity, profile and geometry, exact executed assertions, screenshots, test results, coverage; keep synthetic evidence outside the repository.
- Capture actual rendered frames after semantic assertions. Browser references guide owner review; native goldens are established per qualified renderer/profile/theme/font only after owner acceptance. Never auto-update goldens to make tests pass. A missing native golden is not a passed visual comparison.
- E Ink AVD checks layout and monochrome, not physical panel refresh/ghosting/stylus/battery. Actual hardware acceptance remains separate.

## S02.3-C reader scope

Owner approved the R2 native PDF reader on both profiles (see [approval](S02_PDF_APPROVAL.md)). Evidence covers the PDF portion of UX-S02-DETAIL and UX-S02-READER: entry/resume/return, raster display, fit/zoom, focus, theme, page navigation and invalid jump handling. R3 requires fresh exact comparisons for all seven reader views per profile. EPUB, search, TOC, bookmarks, full accessibility and compatibility are not certified by this approval.

## S02.4 EPUB scope

[Acceptance evidence](../testing/S02_EPUB_ACCEPTANCE.md) covers the EPUB portions of UX-S02-LIBRARY, UX-S02-DETAIL and UX-S02-READER: admitted synthetic/public corpus, chapter navigation, contents/search/bookmarks, display and focus, resume and containment/recovery. Approved phone and E Ink references are pinned separately. This does not certify every V1 requirement, full accessibility, all EPUB publications or physical hardware.

## S02.5 integrated reader scope

[Acceptance](../testing/S02_INTEGRATED_READER_QA.md) extends UX-S02-READER with PDF bookmarks, API 35+ bounded text search/extraction and PDF/EPUB edition anchors. E Ink-only approval covers the changed page-jump frame, not every Tools panel, phone, full selection/annotation, or UX-S02-WORKSPACE.

## S02.6 candidate scope (not yet accepted)

UX-S02-WORKSPACE: Workspaces button, create/rename/delete, explicit many-to-many document membership, workspace-filtered Library and return to all documents. UX-S02-DETAIL: local title/author editing and explicit missing-copy restore. UX-S02-READER / UX-S03-SELECTION foundation: verified extracted PDF text-range API only; no raster selection, annotation UI or exact EPUB ranges claimed. Review six expected Library button changes, any details changes and the two new modal captures. See [S02.6 QA](../testing/S02_LIBRARY_CLOSURE_QA.md). All existing native references, V1 and original acceptance records remain unchanged.
