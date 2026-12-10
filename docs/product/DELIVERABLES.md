# Integrated deliverable contracts

Replace earlier S00–S42 micro-deliverable numbering with S00–S10. Every implementation delivery includes scope/non-goals, branch, PR body, reproducible local commands, automated tests, CI evidence, security assessment, migration/rollback and acceptance. One substantial coherent PR by default; split only for explicit blocker, dependency or unreviewable risk.

| ID | Dependency | Exit evidence |
|---|---|---|
| S00 | None | All planning documents coherent; no code changes; owner review. |
| S01 | S00 | Build and install debug shell; profile/security/persistence tests; five CI workflows green; local signing and verification tooling; registration APK procedure; governance checks verified. |
| S02 | S01 | PDF/EPUB corpus and engine decision; import/read/search/navigation/relink; workspace and progress; memory and API 30/device checks. |
| S03 | S02 | Persistent annotations/notes with exact source jumps and changed-edition handling; search/export; research/manual metadata and profile tests; S03.3 offline handwriting and source-linked ink. |
| S04 | S03 | Create/import cards and questions, schedule review, run/restore exam, deterministic scoring, record attempts; scheduler and timing edge tests. |
| S05 | S04 | Create syllabus, diagnostic, offline lessons, resume, practice and evidence-driven recommendations/planner; prerequisite and lifecycle tests. |
| S06 | S01–S05 | All P0 acceptance, migration and security review, physical phone/E Ink including BOOX stylus acceptance, exact locally signed artifact and release documentation. |
| S07 | S06 | Provider qualification, context consent, cancellation, local retrieval, citations, injection tests and Tutor workflows; no live secrets in CI. |
| S08 | S07 or stable schemas | Protocol review, encryption/conflicts/replay, offline reconciliation, export/restore and integrations. |
| S09 | S07/S08 as applicable | Academic corpus, OCR/citation validation, advanced PDF/research/manual workflows and specialized Tutor acceptance. |
| S10 | S09 | Hardware/model/license feasibility and bounded security; separately qualify actual supported features. |

## UI/UX exit evidence

Use the [approved design baseline](../design/README.md) and [screen matrix](../design/SCREEN_MATRIX.md). Each UI delivery cites applicable UX IDs, exact candidate phone/E Ink QA evidence, and any non-observed or deferred behavior. Owner approves material design changes and native golden baselines; do not substitute browser mockups for native pixel goldens.
