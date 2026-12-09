# S01-R9 — E Ink-first qualification policy

Owner decision (2026-12-05): routine local Android qualification uses the dedicated E Ink emulator only. Retain the phone AVD, tests and all 36 owner-approved native PNGs. Run the phone profile when a major UI change affects phone navigation, layout, typography, reader interaction or responsive behavior. Record the reason for running or omitting phone QA in each PR. Existing five CI workflows, coverage/security thresholds, release signing and physical-device acceptance are not reduced. All local testing/building/signing is on the Mac; independent GitHub CI is unchanged except for added pure diagnostic tests.

## Accepted baseline

R8.1 `20261205-195609-eink`: 5 native tests, 18 exact screenshots, 280 dpi, approved design and native baseline manifest intact. The R7.2 native phone appearance remains approved; a fresh phone exact-pixel R8 comparison was not performed. Its focused Today editor can produce a transient cursor; do not rewrite its baseline silently.

The first performance observation `20261205-200049-perf-eink` matches the R8.1 source/APK. It is **MEASURED**, not a release performance pass. Five cold launches: 1203, 1358, 1146, 1190, 1237 ms; five hot resumes: 157, 130, 127, 355, 123 ms; PSS 80055 KiB. Final process gfxinfo: 9 frames, 8 janky, p50 97 ms, p90 850 ms. This small startup-heavy sample warrants investigation; it is not representative navigation performance. Raw evidence remains outside Git. The JSON record is a sanitized observation, not signed attestation.

## Provisional debug investigation budgets

These proposed engineering budgets use headroom above one measured foundation run; they are not statistical release limits. A breach stops the R9 diagnostic and requires review, not automatic threshold relaxation. Compare only on the same AVD, system image, app build class and similar host workload. Record concurrent testing or unusual load. Do not use timing budgets from S01 for future large-document workloads without a reviewed workload-specific baseline.

| Metric | Budget |
|---|---:|
| Cold median | 1800 ms |
| Cold maximum (5 samples) | 2500 ms |
| Hot resume median | 250 ms |
| Hot resume maximum (5 samples) | 750 ms |
| Post-resume PSS | 122880 KiB (120 MiB) |

Run routine E Ink QA first; the full checkout fingerprint includes docs and scripts, so after installing R9 an R8.1 receipt is not sufficient even when the APK is unchanged. Use the exact fresh receipt with `qualify-local.py`. The new probe measures five cold and five hot launches, checks launch classifications, measures PSS, warms all destinations, and drives 60 verified navigation transitions in one process. It calculates gfxinfo frame deltas between two snapshots with the same statistics epoch. No jank tolerance is established: fewer than 100 diagnostic frames means INSUFFICIENT_SAMPLE; otherwise REVIEW_REQUIRED. CPU snapshot is package-filtered and observational, not a CPU benchmark. UIAutomator overhead and debug instrumentation preclude using these numbers as release latency or frame budgets. A release-equivalent profileable Macrobenchmark/Perfetto workload and physical E Ink evaluation remain outstanding. See https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview and https://developer.android.com/tools/dumpsys.

## Adaptive smoke checks

Only on the dedicated unlocked synthetic-data E Ink AVD. Verify portrait baseline first; use an explicit serial and reset flag. The diagnostic changes font scale and user rotation only after saving their exact previous values. It exercises portrait at 1.5x, landscape at 1.0x and landscape at 1.5x. It checks accessible labels, enabled controls, viewport bounds, 48dp targets (with 2px rounding tolerance), navigation orientation, navigation destination markers, and Settings drill-down/split behavior. It captures Today and Appearance for manual review in each configuration. It restores the original settings in a finally block and verifies restored values; if interrupted or disconnected, use original-settings.json to restore only that AVD before another QA run. No production or physical device settings are changed. No alternate-font or landscape pixels are compared to portrait goldens. These checks do not establish full clipping/contrast, TalkBack, keyboard, 2.0x or complete accessibility qualification.

## Completion and reporting

`MEASURED` means the probe completed, provisional startup budgets and adaptive smoke passed; rendering, CPU, physical refresh and release performance are still open. A failed probe does not supersede the functional/golden receipt. Inspect all reports before release. Do not change approved assets or widen visual tolerance automatically. Future major UI changes require owner review of affected native goldens. Existing S01 release and security gates remain mandatory.

## R9.1 — selected navigation accessibility correction

R9 routine QA `20261205-201455-eink` returned PASS. The extended run `20261205-202528-qual-eink` completed all 60 measured transitions and all five provisional startup/PSS checks, then stopped at the first adaptive configuration. The actual `ui-068.xml` hierarchy shows the selected Today tab is enabled, focusable and selected but has no accessibility click action; bounds [0,1703][196,1816] satisfy the existing minimum size. This behavior is also present in `ui-067.xml` at standard font. The selected tab must be uniquely identifiable, selected, enabled, focusable and within viewport with the same size check; every other destination and header action must still be clickable. No production UI changes, golden changes or relaxed geometry checks. The original setting values (1.0, auto rotation 1, user rotation 0) were restored and verified.

Observed performance: cold median/max 1153/1218 ms, hot median/max 146/181 ms, startup PSS 81867 KiB, post-navigation PSS 92678 KiB. Same process and statistics epoch: frames 319 to 3475, janky frames 29 to 162; delta 3156 frames, 133 janky (4.214%). The raw archive is retained outside Git. This debug AVD workload is not release certification; jank remains REVIEW_REQUIRED, no threshold changes. R9.1 must complete all three adaptive cases and preserve the golden gate. Because the full source fingerprint changes, collect a fresh routine receipt before extended qualification.

## Impact-based development and CI-first regression — 2026-12-08

Owner decision: during feature development and remediation, test new code and directly impacted workflows rather than repeating full local native qualification for each iteration. Keep the complete host quality checks, generated schemas, instrumentation compilation and all existing hosted CI workflows and thresholds. Use a class or method filter for focused native tests; record the exact filter and candidate. A targeted result is not a full native or golden receipt.

After the required hosted CI checks are green for the exact candidate, execute the existing full E Ink native regression and strict visual comparison before merge. Run the phone profile when the existing major-UI-change policy requires it. Retain the dedicated AVD, explicit device targeting and synthetic debug data. If subsequent source changes affect the candidate, review the impact, rerun required CI, and establish final regression evidence for that candidate. No skipped required tests, weakened security controls, modified thresholds or automatic golden promotion. Keep historical failures and approvals intact.
