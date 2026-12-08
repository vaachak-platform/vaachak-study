# Acceptance matrix

All cases start **Not run**. This is a plan, not test evidence. Record exact commit/APK SHA-256, device/OS, command, expected vs observed result and disposition. Add granular regression cases during implementation.

| ID | Milestone | Required scenario | Status |
|---|---|---|---|
| A01 | S01 | Clean checkout builds; five required workflows pass; debug install coexists with Leisure; local signing verifies correct identity; no secrets in CI. | Not run |
| A02 | S01 | Profile switch/lock and offline mode prevent unauthorized access; no sensitive diagnostics; database migration and lifecycle tests. | Not run |
| A03 | S02 | Valid PDF/EPUB imports and resumes; search/selection/navigation; bounded malformed imports; API 30, large and scanned docs with documented limitations. | Not run |
| A04 | S03 | Note/highlight/card source link resolves; edition changes flagged; export readable; isolated search and deletion. | Not run |
| A05 | S04 | Review scheduler handles clock/date boundaries; exams recover after restart; scores correct, negative marking explicit, self-review labeled. | Not run |
| A06 | S05 | Create curriculum, reject invalid prerequisite cycle, diagnostic, complete/resume offline lesson, plan revision from evidence. | Not run |
| A07 | S06 | Exact signed release APK passes phone/E Ink acceptance, accessibility, upgrade, signature/hash, release notes; all P0 cases qualified. | Not run |
| A08 | S07 | Grounded answer references verified; unsupported source labeled; consent, injection, credential, offline/lock/profile cancellation, draft review. | Not run |
| A09 | S08 | Two devices offline edit/review; sync replay/idempotency/conflicts, authenticated encryption, export and restore. | Not run |
| A10 | S09/S10 | OCR/advanced research/Tutor/stylus/voice scenarios individually qualified; document unsupported features. | Not run |

## S02.4 partial evidence for A03

See [S02.4 EPUB acceptance](S02_EPUB_ACCEPTANCE.md). The exact candidate passed the executed phone/E Ink tests and owner visual review. A03 is not fully certified: API 30, physical hardware, broader document coverage and untested features are not claimed. Owner deferred the additional API 30 and manual accessibility runs for this private-use milestone.

## S02.5 partial evidence for A03

[Integrated reader evidence](S02_INTEGRATED_READER_QA.md): 22 Core and 6 Study tests passed on E Ink API 35, including Room v4 migration and PDF study tools. One intended visual change approved. Phone S02.5, full source selection, embedded PDF outlines, relink, broader corpus, API 30 and physical acceptance are not certified. A03 is not fully closed.
