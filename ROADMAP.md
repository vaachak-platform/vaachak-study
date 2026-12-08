# Master roadmap

Deliver independently useful vertical slices in substantial PRs. Version labels are planning targets, not release promises. Do not split one coherent capability into administrative micro-gates. Security boundaries, tests and release evidence are not optional. Parallel implementation is permitted only where dependencies and ownership are clear.

| ID | Target | Integrated scope |
|---|---|---|
| S00 | Planning | Product, Tutor, architecture, threat model, acceptance and governance baseline |
| S01 | v0.1.0 | Complete Android foundation, adaptive app shell, profiles, persistence, secure storage, five CI workflows, governance templates, local release tooling and registration verification build |
| S02 | v0.2.0 | PDF engine evaluation plus qualified PDF/EPUB reader, import, library, metadata, workspaces, search, bookmarks and reading state |
| S03 | v0.3.0 | Source-linked annotation, notebooks, search, export, research metadata, technical reference notes |
| S04 | v0.4.0 | Flashcards, spaced repetition, question banks, practice and mock exams, scoring, attempt history |
| S05 | v0.5.0 | Offline Tutor, curriculum, prerequisites, lessons, diagnostic assessments, evidence-based adaptation, planner and dashboard |
| S06 | v1.0.0 | Integrated hardening, regression, accessibility, migrations, phone/E Ink qualification and signed production release |
| S07 | v1.1.0 | AI provider security, local retrieval, grounded assistant and Personal/Socratic/Problem-Solving/Exam Tutor, reviewed generated lessons/cards/tests |
| S08 | v1.2.0 | Encrypted study sync, conflict handling, restore, OPDS, portable exports and Anki interoperability |
| S09 | v1.3–1.4 | Research and technical Tutor, OCR, academic citations, Zotero, advanced PDF and manual tools |
| S10 | v1.5–2.0 | Voice/oral Tutor, stylus, advanced assessment, semantic retrieval and local AI feasibility |

The PDF choice is an engineering risk within S02. If evaluation exposes a hard blocker, explicitly re-scope rather than ship unsupported capabilities. Cross-device sync is independent of AI and may be advanced if needed. Release versions may be adjusted without relaxing acceptance.

See [deliverable contracts](docs/product/DELIVERABLES.md) for exit evidence and dependencies.

## Approved UI/UX

All S01–S10 UI work follows [approved design V1](docs/design/README.md) and its [screen traceability matrix](docs/design/SCREEN_MATRIX.md). Reference applicable design IDs and fresh native QA evidence in each delivery; approved design is not implementation acceptance.

## S02.4 — production EPUB reader

Engineering and owner visual qualification completed on phone and E Ink API 35 for the same R4.1 candidate. Final PR/CI closes S02.4; no claim of signed release or completion of the entire S02 milestone. See [acceptance and deferred scope](docs/testing/S02_EPUB_ACCEPTANCE.md). Next: return to the remaining integrated roadmap scope after merge.

## S02.5 — integrated reader tools

PDF bookmarks, API 35+ isolated text search/extraction and edition-bound PDF/EPUB page/locator anchors passed E Ink native functional acceptance; owner approved the changed page-jump frame. See [acceptance](docs/testing/S02_INTEGRATED_READER_QA.md). Final CI/merge pending. S02 is not fully certified: embedded PDF outlines, exact selection anchors, workspaces, relink and other outstanding requirements remain to be reconciled before S03.
