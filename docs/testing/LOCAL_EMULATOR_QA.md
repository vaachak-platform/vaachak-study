# Local Mac emulator QA (S01 R9)

Use Android Studio Device Manager to create dedicated AVDs, not your existing personal AVDs.
Both use API 35 Google APIs, native host ABI, 4 GiB RAM if available, portrait, font scale 1.0.

| Name | Physical pixels | Density |
|---|---|---|
| Vaachak_Phone_API35 | 1080 x 2400 | 420 dpi |
| Vaachak_EInk_API35 | 1404 x 1872 | 280 dpi |

Create custom hardware profiles, set exact resolution and density, verify with adb shell wm size/density.
Set a disposable device PIN using Settings and unlock before execution. Do not disclose the PIN.
Run Study QA on one emulator at a time. By default the runner requires one connected device. To keep a physical
device connected for separate tests, explicitly pass `--allow-other-devices`. ADB commands are
serial-scoped (`adb -s SERIAL`) and Gradle instrumentation uses a subprocess-scoped
`ANDROID_SERIAL` set to that same serial. Do not pass the Gradle connected-test `--serial` option:
AGP 8.13.2 failed in `getFilteredDevices` when trying to remove an element from an immutable list.
The runner never falls back to an unfiltered invocation. Coverage tasks still execute connected tests. Other automation must also select its own
device explicitly and must not restart the shared ADB server. Do not run two Study QA jobs from
the same checkout at once because they share build/report paths. Do not use display overrides. No Ubuntu, SSH,
remote runner or signing access. GitHub Actions remains independent and mandatory.

```
adb devices -l
python3 tools/qa/run-local.py --profile eink --serial emulator-5554 --reset-debug-data
```

For major UI changes affecting phone layout, switch to the phone AVD and substitute its actual serial:

```
python3 tools/qa/run-local.py --profile phone --serial emulator-5554 --reset-debug-data
```

With another device attached, append `--allow-other-devices` to either command above.
The explicit reset flag clears only the debug app on the named disposable AVD. Never run on a personal
AVD. Runner builds/checks local source, runs both modules' Android instrumentation and coverage, verifies
installed base APK hash before the test, and checks the running APK hash inside Study instrumentation, records source content identity and saves evidence outside the repository.
The run stops on failures. Screenshots are native captures of the app with synthetic test data, and
require two consecutive matching sampled frames with light/dark contrast checks. These checks are not
full clipping or pixel golden comparisons. The approved V1 shell tests assert selected navigation, viewport-specific rail/bottom bar, header touch targets, Settings categories and available controls. Full per-screen clipping checks, large-font and rotation qualification remain outstanding.
Test results, coverage and receipt are stored in ~/Downloads/vaachak-study-qa. On failure, inspect
console logs and Gradle reports; partial screenshots are retrieved when possible from Gradle additional test output. AGP may uninstall the app after tests; no post-run app presence is required. Each output filename includes a unique run ID; missing or ambiguous identity, hash mismatch, or missing/wrong-size required screenshot fails QA. Only synthetic data is exported. CI without the local run ID retains the existing private capture behavior. Run only after
S01 R1 through R7 are installed. Native tests also run in existing CI; lint now verifies the approved artifact inventory and contract.

Physical e-paper ghosting, refresh, stylus, key behavior and battery are NOT OBSERVED on AVDs.
Physical signed APK acceptance remains required. Rotation, larger fonts, golden comparison,
expanded viewport checks and external release APK automation are subsequent enhancements.

## Approved design V1 evidence

The runner verifies `docs/design/contract-v1.json` and every original V1 artifact before testing,
passes its SHA-256 to native instrumentation, and requires run-specific `design-checks.json` with
all five S01 requirement IDs. Each profile requires 18 native images (six destinations × Light,
Dark, E Ink), plus APK identity, test and coverage reports. Basic sampled monochrome and frame
stability checks apply; no pixel-golden comparison is performed. The receipt explicitly records
`native_golden_comparison: NOT_ESTABLISHED`. Owner review of actual Android images is required.
Future UX IDs in the [matrix](../design/SCREEN_MATRIX.md) are not marked passed by S01.

### R7.1 package and frame validation

Canonical checkout roots may be accessed through a host path alias (including macOS temporary directories). The design checker still rejects redirected paths within the checkout and validates exact approved bytes. Native capture requires two consecutive qualifying sampled frames and writes only the accepted PNG, or the final rejected frame on timeout. Attempt count, sample thresholds and time bounds are unchanged. No native golden baseline is established by this correction.

## R8 supersedes the NOT_ESTABLISHED statements above

The approved R7.2 native baseline is now required by the local runner. See [native regression procedure](NATIVE_REGRESSION.md) for the dedicated Python environment, exact comparison policy, diagnostic reports and limitations. The receipt records physical geometry/density and baseline hash, and cannot PASS on a visual mismatch.

## R9 owner policy

[Qualification policy](QUALIFICATION_POLICY.md) supersedes routine dual-profile testing. E Ink is mandatory; phone is conditional on major UI changes. Exact portrait visual regression remains mandatory. The R9 separate adaptive/diagnostic probe requires a fresh E Ink PASS receipt.
