# Acceptance matrix

All cases start **Not run**. This is a plan, not test evidence. Record exact commit/APK SHA-256, device/OS, command, expected vs observed result and disposition. Add granular regression cases during implementation.

| ID | Milestone | Required scenario | Status |
|---|---|---|---|
| A01 | S01 | Clean checkout builds; five required workflows pass; debug install coexists with Leisure; local signing verifies correct identity; no secrets in CI. | Not run |
| A02 | S01 | Profile switch/lock and offline mode prevent unauthorized access; no sensitive diagnostics; database migration and lifecycle tests. | Not run |
| A03 | S02 | Valid PDF/EPUB imports and resumes; search/selection/navigation; bounded malformed imports; API 30, large and scanned docs with documented limitations. | Partial — S02.4/5/6 E Ink evidence; wider requirements pending |
| A04 | S03 | Note/highlight/card source link resolves; edition changes flagged; export readable; isolated search and deletion. | Not run |
| A05 | S04 | Review scheduler handles clock/date boundaries; exams recover after restart; scores correct, negative marking explicit, self-review labeled. | Not run |
| A06 | S05 | Create curriculum, reject invalid prerequisite cycle, diagnostic, complete/resume offline lesson, plan revision from evidence. | Implementation merged; scoped evidence and limitations in [S05 final record](S05_FINAL_QUALIFICATION.md); not blanket certification |
| A07 | S06 | Exact signed release APK passes phone/E Ink acceptance, accessibility, upgrade, signature/hash, release notes; all P0 cases qualified. | Not run |
| A08 | S07 | Grounded answer references verified; unsupported source labeled; consent, injection, credential, offline/lock/profile cancellation, draft review. | Not run |
| A09 | S08 | Two devices offline edit/review; sync replay/idempotency/conflicts, authenticated encryption, export and restore. | Not run |
| A10 | S09/S10 | OCR/advanced research/Tutor/stylus/voice scenarios individually qualified; document unsupported features. | Not run |

## S02.4 partial evidence for A03

See [S02.4 EPUB acceptance](S02_EPUB_ACCEPTANCE.md). The exact candidate passed the executed phone/E Ink tests and owner visual review. A03 is not fully certified: API 30, physical hardware, broader document coverage and untested features are not claimed. Owner deferred the additional API 30 and manual accessibility runs for this private-use milestone.

## S02.5 partial evidence for A03

[Integrated reader evidence](S02_INTEGRATED_READER_QA.md): 22 Core and 6 Study tests passed on E Ink API 35, including Room v4 migration and PDF study tools. One intended visual change approved. Phone S02.5, full source selection, embedded PDF outlines, relink, broader corpus, API 30 and physical acceptance are not certified. A03 is not fully closed.

## S02.6 candidate for A03 / foundation for A04

[Closure candidate](S02_LIBRARY_CLOSURE_QA.md) adds workspace isolation/CRUD, local metadata, exact-byte missing-copy recovery, additive Room v5 and extracted PDF text-range API. Required evidence: actual generated schema, local gates, 26 Core/7 Study instrumentation tests (expected), approved visual changes, official CI. R6 E Ink native tests 26 Core/7 Study PASS; owner approved eight changed references and two supplemental captures. Archived replay and final CI required before merge. S02.5 PR #22 merged with 7/7 checks; its historical evidence remains valid only for executed scope. A04 annotations/persistence/export remain planned, and A03 remains partial until unsupported requirements are resolved or explicitly re-scoped.

## S04 / S05 evidence references

[PR #35](https://github.com/vaachak-platform/vaachak-study/pull/35) records the merged S04 implementation and its host/native/upgrade evidence. A05 remains scoped to the actual executed scenarios and owner dispositions, not the entire planned contract. [S05 final qualification](S05_FINAL_QUALIFICATION.md) records the S05 evidence carry-forward, official Sonar results and residual security decisions; the R1 coverage addition changed only JVM tests. Earlier snapshots are retained as historical evidence. A07 signed release, physical devices and remaining integrated obligations are separate.

## S06 final — A07 bounded acceptance

Exact signed v1.0.0 APK phone and E Ink API35 runtime accepted, 16/16 groups each, 18/18 protected samples, original strict 15/36 visual matches and 21 owner-accepted differences. See [final evidence](../RELEASE_V1.0.0.md). This supersedes A07 Not run for executed scope only; physical hardware, complete accessibility and unsupported legacy development upgrade are not certified. Earlier A01–A06 evidence and explicit deferrals remain scoped.
