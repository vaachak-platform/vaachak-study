# S02.4 production EPUB reader — acceptance record

**Engineering disposition:** qualified for final PR and existing CI gates. Owner visual acceptance: December 8, 2026. Final merge and CI are not claimed by this record. Private-use milestone; no Play Store or public distribution claim.

## Exact candidate

- Branch at qualification: `feat/s02-epub-reader`; prerequisite HEAD `47c646b00c1a6d2ac9cb3b912cd27fa53f972f09`.
- R4.1 pre/post whole-source SHA-256: `0d4c375d52df10cc3e8aff4e608d3a1bb06fb18dcd132d4c57567e99f31729df`.
- Recorded debug APK SHA-256 on both profiles: `804a908afc1c53dbff5968d95a579c8b66792ed09832a8d4690b88ffbbd2465d`.
- Recorded unsigned release APK SHA-256: `bf5d9d5310280d965a595f342a7b2c145319bc425f329136e3734ac4b1e1b594`; build and package checks passed. Not a signed release or independently rehashed binary here.
- Source fingerprint includes QA/docs; R7 changes only documentation, QA tooling and approved reference files, not application code, manifests, Gradle, dependencies or production assets. The resulting full-tree fingerprint is therefore expected to change.

| Evidence | Phone | E Ink |
|---|---|---|
| Dedicated AVD | Vaachak_Phone_API35 | Vaachak_EInk_API35 |
| Archive run | 20261208-111618-phone | 20261208-113718-eink |
| Core / Study instrumentation | 20/20, 6/6 | 20/20, 6/6 |
| Historical shell/library / PDF images | 21/22, 7/7 | 21/22, 7/7 |
| Sole library detail difference | 51,425 pixels | 23,774 pixels |
| EPUB captures | 14/14 | 14/14 |
| Containment and renderer recovery | PASS | PASS |
| Isolated PDF coverage aggregation | PASS (+96 lines) | PASS (+96 lines) |
| Module instrumentation line coverage (not new-code coverage) | Core 93.95%; Study 87.17% | Core 93.95%; Study 86.83% |
| Original strict native receipt | FAIL (expected details delta) | FAIL (expected details delta) |
| Outer receipt | OWNER_REVIEW_REQUIRED | OWNER_REVIEW_REQUIRED |

Original receipt statuses remain unchanged. The owner approved both changed detail images and all 28 new EPUB reference images for these exact recorded source/APK identities, and directed preservation of historical baselines until controlled reconciliation. The [R7 overlay manifest](../design/native-s024-epub/manifest.json) records the archive and receipt hashes and exact PNG inventory. The old S01, S02.2 and PDF manifests and screenshots remain untouched. Offline replay of the archived frames against the overlay is distinct from a new live qualification. New EPUB pixel repeatability is not established.

## Executed scope and limits

UX-S02-LIBRARY, UX-S02-DETAIL, UX-S02-READER: admitted synthetic and three public reference publications, controls, chapter navigation, table of contents, search, bookmarks, display, focus, position resume, lifecycle and containment. Tests cover the supplied corpus, not universal EPUB compatibility or all V1 features. Actual renderer termination, closed-resource denial, provider negative/positive controls and measured viewport restoration passed on both profiles. The prior Compose slot-table crash did not recur. No claim of accessibility certification, hardware ghosting/refresh qualification or long-term stability.

Dependency scan at 2026-12-08 17:00 UTC: 151 Maven coordinates including desugar, zero OSV matches reported; not a complete APK SBOM, build tool or Android OS/WebView scan. Existing attribution bundle preserved. Further iterative license investigation closed by owner direction; platform-level release checklist must address applicable outstanding third-party attribution/source obligations before distribution. No legal clearance claimed. Private distribution is not a blanket license exemption.

## Owner scope decision

Additional API 30 emulator testing is waived for this milestone; minSdk 30 remains declared but is not independently qualified here. Further emulator runs on the unchanged candidate are not required. Separate manual TalkBack and physical E Ink qualification are deferred; baseline portrait API 35 evidence and existing automated coverage/security gates remain in force. No Play Store-specific qualification. Any actual CI regression still requires correction. Broader S02 and final signed release acceptance are not implied by this S02.4 record.

## Closure

Run existing static/QA tooling checks and replay previously captured images during R7; do not mutate original evidence. Stage the exact reviewed feature changes and R7 overlay/documentation/QA changes, create one PR, retain all five existing CI workflows and existing quality/security thresholds, and merge only after required checks pass and owner approval. Delete the feature branch after merge. Official CI coverage/duplication/security results are not inferred from module-wide local instrumentation coverage.

## R8 commit hygiene

Removed one redundant EOF newline from EpubRenderPage.kt. No executable Kotlin statements changed. Added two path-specific Git attributes to preserve the exact CRLF ledger and recovered notice bytes. Historical baselines, dependencies, production assets and security controls remain unchanged. Existing qualification evidence is retained with its original candidate fingerprints. No additional emulator run was performed.

## Merged disposition — 2026-12-08

PR #21 merged at `cba5e106ef1cebd544174f2bd30e4ba98da06c66`; all five required workflows passed. The accepted R4.1 debug scope and deferred obligations above remain unchanged. No new native or release qualification was inferred from the merge.
