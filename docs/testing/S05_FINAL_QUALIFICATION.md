# S05 — Final qualification and acceptance record

## Identity and scope

- Implementation PR: [#42](https://github.com/vaachak-platform/vaachak-study/pull/42).
- Baseline: `fa9b0fb6629e9704616b656d03a8f0b7ca56ffcf`; qualified R1 head: `3790dd907d2b31b3b78a75f4cefc333570d18659`.
- Merge commit: `7909cba9d55b462fb069a87c7119e9fac9e4a732`.
- S05-UX V1 and D01–D12 were approved before implementation: [owner approval](../design/s05/OWNER_APPROVAL.md).
- Local qualified production and design paths matched the pre-R1 PR head `052ed7d07957d6afbdda03159c2293a688a045f9`. R1 added only `core/src/test/kotlin/org/vaachak/study/core/vault/TutorCoverageTest.kt` (284 lines, 11 defined tests); targeted Gradle execution succeeded. The original development worktree was preserved. This record does not claim a separately observed 11/11 XML result.

## Hosted quality qualification

| Metric | Result |
|---|---|
| New-code coverage before R1 | 76.2% |
| Official new-code coverage at R1 | 80.91524728093577% (threshold 80%) |
| New-code duplication | 0.0% |
| Test sources in reported production inventory | 0 |
| Security hotspots | 0 |
| Hosted PR checks | 8/8 successful |
| Sonar maintainability findings | Five reviewed and accepted by owner |

[Official Sonar workflow 49438340022](https://github.com/vaachak-platform/vaachak-study/actions/runs/49438340022). No production implementation, schema, visual reference, CI configuration or quality threshold changed for R1. Accepted findings: null-validation idioms in `TutorDiagnosticSession.kt`, `TutorLedger.kt`, `TutorLessonProgress.kt`; nested conditional in `TutorSession.kt`; redundant non-null check in `TutorTopicEditor.kt`. These are valid maintainability debt, not false positives.

## Static security disposition

No open CodeQL alerts were returned for the PR merge ref. Eight open MobSF alerts were returned; seven also existed on main. The owner accepted the following source reviews, not a global scanner suppression:

| Alert | Origin | Disposition |
|---|---|---|
| #105 | S05 | Fixed QA lifecycle logging in instrumentation only; false-positive sensitive-data concern |
| #102–104 | Inherited | Synthetic migration fixture: fixed SQL and bound parameter; no untrusted-input SQL injection established |
| #100–101 | Inherited | Compose UI item identifiers, not secrets |
| #99 | Inherited | Fixed production cleanup diagnostic, no sensitive payload; separate cleanup-retention risk remains |
| #2 | Inherited | Partially mitigated tapjacking-hardening risk; retain open, accepted as non-blocking for S05 |

[MobSF workflow 49438340071](https://github.com/vaachak-platform/vaachak-study/actions/runs/49438340071). Alert #2 is not the R4 redaction incident. Existing private-window protections do not establish application-wide or older-API mitigation. No GitHub alert dismissal is asserted by this record.

## Post-merge main qualification

The six workflows passed for merge commit `7909cba9d55b462fb069a87c7119e9fac9e4a732`: [Android CI](https://github.com/vaachak-platform/vaachak-study/actions/runs/49444149312), [Lint](https://github.com/vaachak-platform/vaachak-study/actions/runs/49444149142), [SonarCloud](https://github.com/vaachak-platform/vaachak-study/actions/runs/49444149163), [CodeQL](https://github.com/vaachak-platform/vaachak-study/actions/runs/49444149211), [MobSF](https://github.com/vaachak-platform/vaachak-study/actions/runs/49444149115), and [documentation/scope](https://github.com/vaachak-platform/vaachak-study/actions/runs/49444149582). The official main Sonar verification reported 83.4% coverage, 0.0% duplication and zero test sources in the production inventory. The remote delivery branch was deleted. These are hosted engineering results, not a new local qualification or evidence of redaction incident resolution.

## Existing local qualification and historical security disposition

### Receipt reconciliation (post-merge)

Reviewed the owner-supplied `s05-final-qualification-receipts.zip`, SHA-256 `2de4e81276556249e46f1b7f44674bfbf76d2a2c8d6905726491465224b1b878`. The ZIP passed integrity checking; all 20 JSON records parsed (five receipts and 15 summaries), and all 15 summary SHA-256 fingerprints matched the corresponding receipt inventories. These are archived results, not newly executed tests. The other original evidence files named in those inventories (including XML, logs and screenshots) were not supplied for this review; their content and hashes are not independently certified here.

| Existing run | Recorded result and scope |
|---|---|
| R4 integrated (`s05-b-final-r4-20261214-150208-504617Z`) | FAIL: 268/270 passed, two Phone Study failures. 89 Core tests passed per profile; E Ink Study 46/46, Phone Study 44/46. |
| R4 focused (`s05-b-r4-focused-20261214-154309-583086Z`) | Both independent fresh Phone API35 cases (`protection` and `shell`) passed. Same three APK hashes and same 108-path candidate inventory as R4. Overall receipt `REVIEW_REQUIRED`; full Phone Study coverage missing at that checkpoint. |
| R6.1 integrated (`s05-b-final-r6.1-20261214-185926-228264Z`) | Host 195/195 (172 Core, 23 Study). Integrated 275/276: 180 Core outcomes carried forward, Phone Study 48/48, E Ink Study 47/48. E Ink failure: `StudyLinkedNotesTest.epubNoteReturnsToAdmittedChapter`. Separate controlled scheduler pilot 3/3. Overall integrated status FAIL. |
| Final closure R2 Study (`s05-final-closure-r2-study-20261215-002916-038589Z`) | Fresh E Ink API35 Study 48/48 passed, including the previously failing linked-note method. Receipt records 180 prior Core and 96 prior Study outcomes; retained outcomes are not additional fresh executions. Overall receipt `REVIEW_REQUIRED`. |
| Final closure R2 adaptive (`s05-final-closure-r2-adaptive-20261215-004323-842428Z`) | 48/48 method/configuration executions, no failures, skips or not-run entries; all seven configuration summaries PASS. Phone and E Ink font 1.3/2.0, both landscape at 1.3, and compact Phone at 1.3. Phone font 2.0 contains six methods; each other configuration contains seven. Overall receipt `REVIEW_REQUIRED`. |

The R6.1 and final R2 receipts report the same production Study APK SHA-256 `b008dae43a044cdc54aff7b8f28742247d730c42ba92aa4fa5b1e8e86120bb73` and Core test APK SHA-256 `b9d598c9664781332f2f46aa0b22820be44ef036a719183d6d54a62af29c8dcc`. The Study test APK changed from `5c1d8351449622ceae6b49f97582742919e5d2e2d872123fe3e03f5d9dcf5cbc` (R6.1) to `e197d1ef93797f4b4228cbec2e416772f95a5060246c6964d1123767c2d5dc26` (final R2). The two final R2 candidate inventories match their expected 113-path inventories and each other. Relative to the R6.1 candidate inventory the additional path is `study/src/androidTest/kotlin/org/vaachak/reader/study/StudyNotesTest.kt`; no recorded production path fingerprint changed between R6.1 and final R2. The R6.1 and final R2 Study runs together establish scoped passing Phone and E Ink Study outcomes for the same recorded app APK, not one fresh 276/276 integrated run with the same test APKs. R6.1 records genuine process recovery as `ACCEPTED_HISTORICAL_R5.1_R5.2_SAME_APP_APK`; the underlying process-recovery logs were not part of this receipt bundle.

### R4 protected-redaction — historical security disposition

The original R4 receipt preserves Phone failures in `StudyAppTest.profileGoalThemeAndNavigation` and `StudyTutorCloseoutTest.epubTutorLinkReturnsToOriginalChapterAndReportsMissing`. It does not include the original assertion trace or enough diagnostic detail to independently classify the precise redaction event, its duration or its cause. The focused follow-up on the exact R4 APK set passed both cases, with zero source changes, but explicitly records `FOCUSED_PASS_ORIGINAL_FAILURE_REMAINS_UNEXPLAINED`. The R6.1 receipt records `PENDING_OWNER_SECURITY_REVIEW`; both final R2 receipts retain `security_disposition: PENDING`.

Both original failing methods passed on Phone and E Ink in R6.1 and again on E Ink in final closure R2. The protected-dialog touch-filter test also passed on both R6.1 profiles and on final R2 E Ink. This is reassuring follow-up evidence in the executed scenarios, not proof of the original failure's cause, a verified security fix, or comprehensive redaction guarantees. The production APK changed from R4 to R6.1; later R6.1/R2 production identity must not be confused with R4/focused identity. No new local run was performed for this reconciliation.

**Recorded disposition: follow-up passed; original incident remains unexplained; formal security closure not evidenced.** The owner's later acceptance of static-analysis findings and conditional S05 implementation approval does not establish an R4 waiver. PR #42 merged and main CI passed before this historical reconciliation was documented. Retain the original incident, explicit residual security review and final owner disposition as tracked S06 security/release prerequisites. Do not mark it fixed, false positive, risk accepted, or formally closed without supporting evidence or explicit owner decision. Existing test evidence should be reused; any additional work must be specifically justified by the residual risk, not a repetition of the S05 regression suite.

### Visual, accessibility and compatibility boundaries

R6.1 records 81/86 exact archived R6 comparisons and five differences, plus its own Phone 42/43 comparison. Both final R2 receipts record `R6.1_OWNER_ACCEPTED_NO_PROMOTION`. The final R2 E Ink summary records 39/43 exact against its normal comparison baseline and 41/43 exact against the accepted candidate comparison, with `promotion: NONE`. These counts refer to different comparisons. Preserve the original results and approved overlay; do not claim a fresh all-exact run or silently update references. The receipts do not supply the specific final disposition for the two remaining accepted-candidate comparison differences.

The R4 receipt records owner S05-A M04/M05/M06 as PASS, observations/configurations not supplied and no waiver. R6.1 manual accessibility is PENDING, and both final R2 receipts report `manual_acceptance: PENDING`, despite the automated adaptive passes. R6.1 also leaves contract disposition PENDING. No detailed final D07/D08 decisions, four underlying module/profile coverage XML files or complete manual accessibility observations were supplied here. Keep any unverified obligations in the acceptance register rather than infer blanket acceptance. The R6.1 and final R2 receipts record installed-app upgrade testing excluded by the owner for this pre-release milestone, API30/34 fresh-install compatibility `NOT_RUN_NOT_CERTIFIED`, and API35 Phone/E Ink clean-install scope. No upgrade, signed release, physical-device or comprehensive accessibility certification follows from the supplied records.

### Evidence index

The following are SHA-256 fingerprints of the archived `receipt.json` files within the reviewed bundle. Preserve the original archives privately; the documentation records only non-sensitive summaries and fingerprints.

| Receipt directory | Receipt SHA-256 |
|---|---|
| `s05-b-final-r4-20261214-150208-504617Z` | `99424154fb27307aebace1ca8170c656f88c59779d4a1d6d4002ea161696baa2` |
| `s05-b-r4-focused-20261214-154309-583086Z` | `4acf04ac77f275e5c0c29c0068b896505dbc0a9f4542b5cbf8fad0b61f238457` |
| `s05-b-final-r6.1-20261214-185926-228264Z` | `aa0db1016137f90a9517b544f30c784804dabb8162283f5c38eb9d607071742d` |
| `s05-final-closure-r2-study-20261215-002916-038589Z` | `36b4d55a62a5295a88ef0208199c719f190df1101fa0536fa975cfa19f5e034e` |
| `s05-final-closure-r2-adaptive-20261215-004323-842428Z` | `92387ff0925da37101fd2fe389315fc00670069163d7e539739baa00cbb436e5` |

Visual reconciliation is separately documented in [S05-A visual reconciliation](S05_A_VISUAL_RECONCILIATION.md): 58 original exact comparisons, 27 owner-approved overlay images and one focused historical match are 86 dispositions, not a single fresh 86/86 native run. Supplemental modal captures are review-only. Preserve original failures and evidence fingerprints; do not substitute screenshots of actual private data.

## Owner acceptance and release boundary

The owner accepted S05-SONAR-R1 quality, the MobSF #99–105 dispositions, inherited #2 residual risk, all five Sonar findings and carry-forward of previously accepted qualification without repeating local testing. Implementation approval was conditional on the historical R4 security reconciliation. PR #42 subsequently merged, but its description retained the earlier draft R6.1 snapshot. Merge and green main CI do not themselves demonstrate that this condition was met. The reviewed evidence and disposition above govern the remaining historical security status; any unresolved or unverified item must remain explicitly identified. The installed-app upgrade exclusion is not a successful upgrade test; API30/34 fresh-install, signed-release and physical-device certification are not inferred. Any residual D07/D08 or other contract exceptions are limited to the actual recorded owner decisions. S06 must reconcile remaining release obligations.

This documentation-only follow-up does not generate new coverage or application test evidence.
