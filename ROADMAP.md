# Master roadmap

Deliver independently useful vertical slices in substantial PRs. Version labels are planning targets, not release promises. Do not split one coherent capability into administrative micro-gates. Security boundaries, tests and release evidence are not optional. Parallel implementation is permitted only where dependencies and ownership are clear.

| ID | Target | Integrated scope |
|---|---|---|
| S00 | Planning | Product, Tutor, architecture, threat model, acceptance and governance baseline |
| S01 | v0.1.0 | Complete Android foundation, adaptive app shell, profiles, persistence, secure storage, five CI workflows, governance templates, local release tooling and registration verification build |
| S02 | v0.2.0 | PDF engine evaluation plus qualified PDF/EPUB reader, import, library, metadata, workspaces, search, bookmarks and reading state |
| S03 | v0.3.0 | Source-linked annotation, notebooks, search, export, research metadata, technical reference notes; S03.3 offline stylus and handwriting |
| S04 | v0.4.0 | Flashcards, spaced repetition, question banks, practice and mock exams, scoring, attempt history |
| S05 | v0.5.0 | Offline Tutor, curriculum, prerequisites, lessons, diagnostic assessments, evidence-based adaptation, planner and dashboard |
| S06 | v1.0.0 | Integrated hardening, regression, accessibility, migrations, phone/E Ink and physical BOOX stylus qualification, signed production release |
| S07 | v1.1.0 | AI provider security, local retrieval, grounded assistant and Personal/Socratic/Problem-Solving/Exam Tutor, reviewed generated lessons/cards/tests |
| S08 | v1.2.0 | Encrypted study sync, conflict handling, restore, OPDS, portable exports and Anki interoperability |
| S09 | v1.3–1.4 | Research and technical Tutor, OCR, academic citations, Zotero, advanced PDF and manual tools |
| S10 | v1.5–2.0 | Voice/oral Tutor, advanced handwriting recognition, advanced assessment, semantic retrieval and local AI feasibility |

The PDF choice is an engineering risk within S02. If evaluation exposes a hard blocker, explicitly re-scope rather than ship unsupported capabilities. Cross-device sync is independent of AI and may be advanced if needed. Release versions may be adjusted without relaxing acceptance.

See [deliverable contracts](docs/product/DELIVERABLES.md) for exit evidence and dependencies.

## Approved UI/UX

All S01–S10 UI work follows [approved design V1](docs/design/README.md) and its [screen traceability matrix](docs/design/SCREEN_MATRIX.md). Reference applicable design IDs and fresh native QA evidence in each delivery; approved design is not implementation acceptance.

## S02.4 — production EPUB reader

Engineering and owner visual qualification completed on phone and E Ink API 35 for the same R4.1 candidate. PR #21 merged at `cba5e106ef1cebd544174f2bd30e4ba98da06c66`; all five required workflows passed; no claim of signed release or completion of the entire S02 milestone. See [acceptance and deferred scope](docs/testing/S02_EPUB_ACCEPTANCE.md). Superseded by the S02.5 and S02.6 progress entries below.

## S02.5 — integrated reader tools

PDF bookmarks, API 35+ isolated text search/extraction and edition-bound PDF/EPUB page/locator anchors passed E Ink native functional acceptance; owner approved the changed page-jump frame. See [acceptance](docs/testing/S02_INTEGRATED_READER_QA.md). PR #22 merged on 2026-12-08 at `db8319c5a5a7fdb2a4ed19e834d41b8252364fcc`; all seven hosted checks passed. S02 is not fully certified: embedded PDF outlines, exact selection anchors, workspaces, relink and other outstanding requirements remain to be reconciled before S03.

## S02.6 — Reader and Library closure

**Merged PR #23 (`4bc6a41`); E Ink functional and owner visual acceptance recorded, final CI passed.** Profile-bound workspaces, editable local title/author, exact missing-copy relink, additive Room v5 and API 35+ extracted PDF text-range anchor API. See [scope and acceptance](docs/testing/S02_LIBRARY_CLOSURE_QA.md). Preserve all native references and qualify the new UI on E Ink; phone acceptance remains separate. No production release or full S02 certification claimed.

S02.SEC security hardening merged before S03. Next major milestone: S03 source-linked annotations, notebooks, research and export, after S02.6 acceptance and explicit disposition of residual requirements. Exact EPUB selection, on-raster PDF selection/highlighting, embedded PDF outlines, continuous mode/crop and remaining advanced reader requirements need explicit implementation or owner-approved re-scoping. Wider device/accessibility/release qualification remains planned. Do not mark A03 fully complete merely because this PR merges.

## S02.SEC — Security hardening before S03

Merged PR #24 (`312d05c`): merged-manifest security gate and protected destructive confirmations. Owner accepted R2 full regression plus R3 impacted qualification; alert #2 and physical/API 30/accessibility limitations remain tracked. The pre-S03 encryption-at-rest architecture gate is satisfied by the owner approval recorded below; implementation and qualification remain required. See [security hardening](docs/security/S02_SECURITY_HARDENING.md). Impact-based tests before CI; full regression after green CI.

## S03.0 — Owner-approved encryption architecture

[Approved design and owner decisions](docs/security/S03_ENCRYPTION_ARCHITECTURE.md), 2026-12-09. S03.1 is the next implementation slice after this documentation PR merges. Private persistence requires implementation and security qualification; A04 remains not run. Remaining A03 selection and reader gaps require implementation or explicit owner-approved re-scoping. No runtime or schema changes in S03.0.

## S03.1-FINAL — Clean secure baseline (candidate)

The owner has discontinued support for pre-release development schemas v1–v6. Room v7 is the first supported schema; explicit development reset only, no destructive fallback. See [secure baseline](docs/security/S03_1_SECURE_BASELINE.md). No implementation acceptance claimed until integrated evidence is reviewed. S03.3 basic offline stylus support is required before S06.

## S03.2 and UX02 — merged

PR #32 merged at `e575e6d7d5f3acf007a5db4c2af25cff7e98f6f4`; exact approved tree retained, 117 JVM, 255 native executions, 100 QA-tooling tests and 86 archived visual comparisons passed; PR 8/8 and main 6/6 hosted checks passed. Manual acceptance and signed release remain separate.

## S03.3 — offline ink (B final candidate)

[Approved precision-eraser design](docs/design/s033-ink/DESIGN.md); [candidate scope and qualification](docs/testing/S03_3_A_CANDIDATE.md). S03.3-A R2 passed 130 JVM, 100 QA and 274 native executions; three EPUB visual differences were owner-approved. B candidate adds fixed-page PDF markup and ink-only PNG export, with physical and hosted qualification pending. See [final candidate and physical matrix](docs/testing/S03_3_B_FINAL.md). Targets: Samsung Galaxy S25 Ultra, BOOX Leaf C and BOOX Note Air2 Plus. S04 and S05 remain prerequisites for S06 production release. No S03.3 acceptance is claimed until actual evidence passes.

## Current engineering status — superseding earlier candidate snapshots

- S03.1 encrypted persistence merged in [PR #28](https://github.com/vaachak-platform/vaachak-study/pull/28); S03.2/UX02 merged in [PR #32](https://github.com/vaachak-platform/vaachak-study/pull/32).
- S03.3 offline handwriting and PDF markup merged in [PR #34](https://github.com/vaachak-platform/vaachak-study/pull/34) (`364797f`). Its PR records 134 JVM, 102 Python QA and 293 native passing tests, 83/86 exact visual comparisons and three owner-approved differences. Physical-device testing is not claimed.
- S04 encrypted flashcards, practice and examinations merged in [PR #35](https://github.com/vaachak-platform/vaachak-study/pull/35) (`fa9b0fb`). Its PR records 155 JVM, 102 Python QA, 353 native executions, including five genuine APK upgrade tests, and the v7-to-v8 schema upgrade evidence. Earlier design/qualification snapshots are historical.
- S05 offline Tutor and planner merged in [PR #42](https://github.com/vaachak-platform/vaachak-study/pull/42), implementation candidate `3790dd9`. See the [qualification record](docs/testing/S05_FINAL_QUALIFICATION.md) for the exact accepted scope, security dispositions and residuals. No claim of full release certification follows from merge.

### Next milestone — S06

Reconcile the outstanding A01–A06 obligations and agreed deferrals; qualify integrated security, accessibility, migrations, physical phone/E Ink/stylus behavior, release signing and the exact production artifact. Owner decisions may adjust scheduling but do not turn untested scenarios into passes. S07 connected AI remains a separately approved design and implementation.

## S06 final closeout — v1.0.0

PR #44 implementation and PR #45 attribution merged; exact signed API35 phone and E Ink runtime qualification accepted, V01/V02 visual dispositions approved. See [release qualification](docs/RELEASE_V1.0.0.md). Physical devices and manual accessibility deferred, not certified. Publication owner-gated; next implementation milestone S07 connected AI Tutor. Historical milestones above are retained as planning/evidence history.
