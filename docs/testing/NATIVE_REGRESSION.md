# Native V1 regression — S01-R8

Owner approved the actual R7.2 phone and E Ink visual appearance on 2026-12-05. All 36 PNGs in `docs/design/native-v1/` are the original uploaded screenshots, not browser mockups. The manifest records each original run and archive, source and APK SHA-256. The original V1 prototype and its contract remain immutable. No auto-update or tolerance relaxation is permitted. Git review plus explicit owner approval are required for any new native version. Do not commit personal screenshots, signing material or raw device logs.

## Local use on Mac only

Use Python 3.11–3.15 with the pinned Pillow 13.0.0 in a fresh isolated environment outside the checkout. SEC.DEP.1 updates the visual QA dependency for reported security advisories; do not use the vulnerable historical environment for new QA. Historical receipts retain their original tool and source identities. No production library is added. Run the following in the repository:

```sh
python3 -m venv "$HOME/.vaachak/qa-visual-v2"
source "$HOME/.vaachak/qa-visual-v2/bin/activate"
python -m pip install --only-binary=:all: -r tools/qa/requirements-visual.txt
python tools/qa/native_goldens.py verify
python tools/qa/test_native_goldens.py
bash tools/verify-local.sh
python tools/qa/run-local.py --profile eink --serial emulator-5554 --allow-other-devices --reset-debug-data
```

If no matching wheel exists, use an installed Python 3.14 to create a fresh venv at a new path; do not change the system Python or source-build a wheel as a workaround. Run the phone profile only for major UI changes affecting it, per the R9 owner policy. Explicit serial selection and physical-device guard remain unchanged. No remote testing or signing.

## Comparison policy

Exact RGB match outside fixed status/navigation system-bar rows: phone top 74, bottom 63; E Ink top 42, bottom 42. These rows correspond to the original portrait emulator captures. No app-content masks, no resizing, no blur, no tolerance. Native instrumentation checks system bar appearance separately. This is a strict initial policy, not a repeatability measurement. If new captures fail, inspect actual PNGs and red-pixel difference maps; do not regenerate approved references. Font scale 1.0, portrait, same Android emulator profile and system image are prerequisites. The synthetic QA profile name is now fixed separately for each profile to exactly match the approved screenshots; the original per-theme study-goal sequence is retained. CI without the local run ID retains random synthetic names. No production code changes.

The runner verifies the baseline before device operations, checks actual test APK identity and original design IDs, then performs pixel comparison before setting PASS. `visual-comparison.json` and any `visual-diffs/*.png` are included in the hashed evidence receipt. Comparison errors/missing images fail closed. A standalone `python tools/qa/native_goldens.py compare --profile phone --evidence PATH` can compare a **fresh copy** of a prior evidence directory; it does not qualify a new APK or mutate a receipt. CI lint runs baseline integrity and Python comparator tests; real pixel comparison remains owner-side on the dedicated Mac AVDs. Same-geometry differences between GPU/system-image versions can legitimately require investigation and requalification, never automatic approval.

## Diagnostic performance measurement (not a release benchmark)

After a passing R8 QA run, on the same AVD and checkout, use its exact receipt path:

```sh
python tools/qa/measure-local.py --profile phone --serial emulator-5554 --allow-other-devices --reset-debug-data --receipt "$HOME/Downloads/vaachak-study-qa/<run>-phone/receipt.json"
```

This explicitly reinstalls the exact passing **debug** APK, clears only its data on the dedicated emulator, then records five force-stopped starts and five HOME/resume starts with Android `am start -W`. The unmeasured initial launch initializes first-run state. It records Android launch state when available, PSS from meminfo and aggregate frame/jank counters from gfxinfo. Cold means process force-stopped, not cold disk cache. Resume is not claimed to be a warm launch. Gfxinfo covers the final process's activity, not every sample or a controlled scrolling benchmark. Raw package-specific diagnostic output and JSON remain in Downloads. No thresholds established; MEASURED is not PASS for release performance. Timing, jank, PSS are affected by emulator and concurrent host workloads. No CPU qualification, thermal/battery, physical e-paper refresh, or signed release benchmark is claimed. These remain separate acceptance tasks.

## Accessibility scope

R8 repeats the existing native geometry, touch target and selected navigation assertions under all three themes; this does not establish TalkBack/keyboard support, full contrast certification, large fonts or rotation. Larger-font/rotation native runs, physical-device acceptance, performance thresholds, release verification and official SonarCloud quality gate remain outstanding. Existing accessibility and security quality requirements are not waived.

## R8.1 — wide E Ink goal focus fixture

Run `20261205-194245-eink` matched 17 of 18 approved application images exactly. The remaining Today E Ink frame differed by 2,272 pixels (0.0905% of compared pixels); its saved goal editor was focused, whereas the approved wide E Ink image was unfocused. The APK hash matched R7.2. R8.1 changes instrumentation only: after saving the goal in the wide layout, navigate to Library and back, verify the persisted goal and assert the editor is not focused before the E Ink capture sequence. Destination content is keyed by destination, so navigating away disposes the editor. The phone fixture is intentionally unchanged because its original approved Today E Ink frame contains a focused editor and visible caret. Phone exact repeatability remains unqualified; if the caret or focus fails comparison, preserve the evidence and request owner approval of a deterministic unfocused phone reference, rather than masking application pixels or automatically replacing any reference. No comparator, approved manifest, PNG, production code or tolerance change. The original failed receipt remains evidence of the focus discrepancy. Fresh native execution is required to verify the correction.

## R9 policy

See [qualification policy](QUALIFICATION_POLICY.md) for E Ink-first routine testing and the separate extended diagnostic. R8.1 achieved 18 exact E Ink comparisons; preserve every approved phone and E Ink golden. No pixel tolerance changes.

## S02.3-C-R3 reader overlay

The normal debug runner now requires 22 legacy and seven reader frames, with separate exact comparison reports. The [reader QA procedure](S02_PDF_READER_QA.md) supersedes earlier debug frame counts. Existing shell-only release scope is unchanged; it does not qualify the reader. The original R2 captures are owner-approved; live repeatability is pending. No new masks or pixel tolerance.

## S02.4 EPUB overlay — December 8, 2026

The [overlay manifest](../design/native-s024-epub/manifest.json) pins 30 approved frames. Only `library-details-eink` resolves through the overlay on both profiles. The original S01, library and PDF manifests and images remain immutable; 22 shell/library and seven PDF exact comparisons per profile are still required by the debug runner. The overlay hash is also recorded. The other 14 EPUB frames per profile are owner-approved references; repeatability of new EPUB pixel comparisons is not yet established. Optional offline comparison: `python tools/qa/native_goldens.py compare-epub --profile eink --evidence PATH` with a fresh directory containing `epub-candidate/`. Existing tolerances and system-bar exclusions are unchanged. Replay of the already captured evidence is not a new live run.

## S02.5 E Ink reader overlay — 2026-12-08

[One approved native override](../design/native-s025-reader/manifest.json) changes only E Ink `reader-jump.png`. The historical PDF manifest and all prior baselines remain immutable. All seven PDF frames per profile remain strict; the phone still compares against its historical reference and is not S02.5-qualified. The original E Ink receipt is FAIL for the approved pixel difference. Archived replay on a fresh copy is not a fresh instrumented PASS or release receipt. Future live runs and release qualification require the current overlay identity. See [S02.5 acceptance](S02_INTEGRATED_READER_QA.md).

## S02.6 supplemental modal evidence

The runner also collects `s026-workspace.png` and `s026-metadata.png` from the same native test session. These are owner-review candidates, not extra exact-comparison goldens. The existing 22 shell/library + seven reader comparisons, baseline fingerprints and system-bar policy remain unchanged. Modal-only stable capture requires monochrome and dark/bright content without the majority-bright condition used by normal light screens, because the Android modal background is dimmed. Normal screenshot policy is unchanged. Preserve the original receipt and review actual diffs; never auto-approve new PNGs. See [S02.6 QA](S02_LIBRARY_CLOSURE_QA.md).

## S02.6 owner-approved E Ink overlay

[Overlay manifest](../design/native-s026-library/manifest.json) pins eight strict overrides and two supplemental frames. Phone routing, all prior reference bytes and system-bar exclusions remain unchanged. Archived replay is not a new device PASS; future live qualification requires the current overlay identity.

## SEC.DEP.1 visual dependency qualification

The requirements pin and comparator version gate move together. Use binary wheels only. Validate the existing comparator and host QA tests, replay the accepted S02.SEC E Ink archive (22 shell/library plus seven reader comparisons) and the final R3 supplemental differences with the patched dependency. The known differences must still be detected. Preserve approved reference bytes, masks, tolerances and all original receipts. This is offline comparator compatibility evidence, not a fresh native or release qualification. All CI workflows remain required for dependency/tool changes. Verify the actual Dependabot inventory after merge; do not dismiss findings to simulate remediation.
