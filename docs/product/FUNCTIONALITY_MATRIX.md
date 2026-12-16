# Functionality matrix

P0 = production baseline; P1 = differentiators; P2 = later feasibility. Grouped capabilities remain individually testable. P1 features may move earlier when dependency-safe.

| Area | Capabilities | Priority | Deliverable |
|---|---|---|---|
| Foundation | Android shell, profiles, secure storage, CI/release, adaptive navigation | P0 | S01 |
| Reader | PDF/EPUB, import, library, workspace, metadata, TOC, bookmarks, progress, text search, selection, zoom/crop, page/continuous modes | P0 | S02 |
| Notes | Source-linked highlights/underlines, notebooks, search, Markdown/text export, research DOI/authors/year, manual procedures | P0 | S03 |
| Practice | Manual cards, spaced repetition (evaluate FSRS), MCQ/multi-select/true-false/cloze/short answers, question bank, timed exams, negative marking, attempt recovery, CSV/JSON | P0 | S04 |
| Tutor | Curriculum, prerequisites, learner profile, diagnostic, offline lesson/session, evidence, planner, dashboard | P0 | S05 |
| Release | Security, accessibility, migration, signed APK and physical acceptance | P0 | S06 |
| AI | Gemini, OpenAI, qualified private HTTPS gateway, model selection, document/workspace/general modes, local retrieval, Explain/Summarize/Ask, draft cards/questions, interactive Personal/Socratic/Problem-Solving/Exam/Revision/Feynman Tutor, multilingual/TTS | P1 | S07 |
| Sync | Optional authenticated encrypted progress/notes/cards/attempts/Tutor sync, conflict handling, OPDS/Calibre, Anki | P1 | S08 |
| Research/technical | OCR, column reading/reflow, multi-document, Markdown/HTML, linked notes, figures, LaTeX/code, semantic highlights, BibTeX/RIS, citations/Zotero, paper notebook, technical procedures, Research/Technical Tutor, numeric/matching/ordering/image/long answers | P1 | S09 |
| Advanced | Voice/viva, stylus and handwriting evaluation, simulations, semantic retrieval, concept maps, paper discovery/comparison, DOCX/DjVu, version comparison, sandboxed programming, local models and extra providers, WebDAV | P2 | S10 |

## Reader / Library engineering progress — December 8, 2026

| Capability | Status / limitation |
|---|---|
| Local PDF/EPUB import, deduplication, profile library | Delivered scope (S02.2–S02.4) |
| PDF raster, page navigation, zoom, focus and resume | Delivered scope (S02.3) |
| EPUB contents, chapter navigation, bookmarks, search, resume | Merged S02.4; qualified corpus only |
| PDF page bookmarks, API 35+ isolated text search/extraction | Merged S02.5; E Ink evidence |
| Edition-bound PDF page / approximate EPUB locator anchors | Merged S02.5 |
| Workspace CRUD, multi-membership and filtering | Merged S02.6; E Ink acceptance, wider scope remains separate |
| Editable title and author | Merged S02.6; E Ink acceptance, wider scope remains separate |
| Exact missing-copy relink (PDF/EPUB) | Merged S02.6; no overwrite or changed-edition mapping |
| Exact extracted PDF text range API | Merged S02.6 range API; no raster selection claim from that delivery |
| Exact EPUB ranges and selection handoff | Planned S03 |
| Embedded PDF outlines, standalone tags, continuous PDF mode, full crop, OCR | Unimplemented / proposed residual scope; owner disposition required |
| Broad hardware, API 30, accessibility and release | Not certified; S06 qualification |

Evidence and explicit residual scope: [S02.6 acceptance](../testing/S02_LIBRARY_CLOSURE_QA.md). The grouped P0 requirements above are not weakened or automatically marked complete.

## S03–S05 implemented scope (engineering merge status)

| Capability | Status / boundary |
|---|---|
| Secure Notes and source-linked annotations | PR #32 merged; do not infer completion of every A04 requirement |
| Offline handwriting and fixed-page PDF markup | PR #34 merged; EPUB-linked handwriting and ink-only PNG export; physical-device testing not claimed |
| Encrypted cards, reviews and question bank | PR #35 merged; deterministic scheduling, bounded local JSON import, objective questions |
| Practice and persistent timed examinations | PR #35 merged; exact-set scoring, saved selections/flags, attempt history and missed-question retry |
| Curriculum, prerequisites and preferences | PR #42 merged; manual and supported TOC authoring, explicit source links, no automatic AI curriculum |
| Authored lessons and diagnostics | PR #42 merged; structured material, shared question revisions, persisted progress; no automatic grading of open-ended answers |
| Evidence and planning | PR #42 merged; separate coverage/recall/understanding, bounded previews, accepted plans, progress and history; no mastery or pass prediction |
| Today and private workspace | PR #42 merged; neutral entry before protected admission; no private due counts on public Today |
| Connected AI, sync, advanced research and voice | Planned S07–S10; no certification from offline Tutor |
| Full release / hardware / installed-app compatibility | Separate qualification; see [S05 final record](../testing/S05_FINAL_QUALIFICATION.md) and S06 roadmap |

See the [Tutor guide](S05_TUTOR_USER_GUIDE.md). Existing requirements and explicitly deferred work remain in scope unless separately approved.

## v1.0.0 accepted release scope

See [release record](../RELEASE_V1.0.0.md) and [S06 decisions](../testing/S06_RELEASE_READINESS.md). Signed phone/E Ink runtime owner-accepted; physical and manual accessibility deferred. S06-R3 dispositions move exact EPUB ranges, raster PDF selection, embedded outlines, continuous/crop, advanced metadata and extra assessment formats to S09; portable private learning/Tutor export and CSV/Anki to S08. No blanket P0 completion inferred. S07 AI remains planned.
