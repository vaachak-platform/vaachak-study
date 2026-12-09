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
| Workspace CRUD, multi-membership and filtering | S02.6 candidate; pending qualification |
| Editable title and author | S02.6 candidate; pending qualification |
| Exact missing-copy relink (PDF/EPUB) | S02.6 candidate; no overwrite or changed-edition mapping |
| Exact extracted PDF text range API | S02.6 candidate; no annotation persistence or raster selection |
| Exact EPUB ranges and selection handoff | Planned S03 |
| Embedded PDF outlines, standalone tags, continuous PDF mode, full crop, OCR | Unimplemented / proposed residual scope; owner disposition required |
| Broad hardware, API 30, accessibility and release | Not certified; S06 qualification |

Evidence and explicit residual scope: [S02.6 acceptance](../testing/S02_LIBRARY_CLOSURE_QA.md). The grouped P0 requirements above are not weakened or automatically marked complete.
