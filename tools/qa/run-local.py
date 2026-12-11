#!/usr/bin/env python3
"""Mac local emulator QA: one explicitly selected, dedicated AVD; no signing or remote host."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import platform
import re
import shutil
import subprocess
import sys
import struct
import uuid
import time
from xml.etree import ElementTree as ET

sys.dont_write_bytecode = True
from design_contract import verify as verify_design, verify_report
import native_goldens
from device_readiness import verify as verify_device_readiness

SCREENS = native_goldens.ALL_SCREENS
S026_SCREENS = ('s026-workspace', 's026-metadata')
READER_SCREENS = native_goldens.READER_SCREENS

ROOT = Path(__file__).resolve().parents[2]
APP = 'org.vaachak.reader.study.debug'
PROFILES = {'phone': ('Vaachak_Phone_API35', '1080x2400', '420'),
            'eink': ('Vaachak_EInk_API35', '1404x1872', '280')}
FLAGS = ['--no-daemon', '--no-configuration-cache', '--console=plain', '--stacktrace']


def run(args, timeout=60, **kwargs):
    return subprocess.run(args, cwd=ROOT, check=True, timeout=timeout, **kwargs)


def output(args):
    return run(args, capture_output=True, text=True).stdout.strip()


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def source_id():
    # Include staged and unstaged candidate changes, including nonignored new files.
    paths = run(['git', 'ls-files', '-z', '--cached', '--others', '--exclude-standard'],
                capture_output=True).stdout.split(b'\0')
    h = hashlib.sha256()
    for raw in sorted(set(paths) - {b''}):
        path = ROOT / os.fsdecode(raw)
        if path.is_symlink() or not path.is_file():
            raise ValueError(f'Unsupported missing or symlink source: {path}')
        h.update(raw + b'\0' + bytes.fromhex(digest(path)))
    return h.hexdigest()


def target(serial, profile, allow_other_devices=False):
    if not re.fullmatch(r'emulator-[0-9]+', serial):
        raise ValueError('Only emulator serials are allowed')
    devices = output(['adb', 'devices']).splitlines()[1:]
    entries = [line.split() for line in devices if line.strip()]
    matches = [entry for entry in entries if entry[0] == serial]
    if matches != [[serial, 'device']]:
        raise ValueError('Selected emulator must be uniquely present and online')
    if not allow_other_devices and len(entries) != 1:
        raise ValueError('Other devices attached; use --allow-other-devices to opt in')
    adb = ['adb', '-s', serial]
    name, size, density = PROFILES[profile]
    actual = output(adb + ['emu', 'avd', 'name']).splitlines()[0]
    if actual != name:
        raise ValueError(f'Expected dedicated AVD {name}; got {actual}')
    props = {k: output(adb + ['shell', 'getprop', k]) for k in
             ['ro.kernel.qemu', 'ro.build.version.sdk', 'sys.boot_completed', 'ro.product.cpu.abi']}
    expected_abi = 'arm64-v8a' if platform.machine() == 'arm64' else 'x86_64'
    if list(props.values()) != ['1', '35', '1', expected_abi]:
        raise ValueError(f'Unexpected emulator runtime: {props}')
    actual_size = output(adb + ['shell', 'wm', 'size'])
    actual_density = output(adb + ['shell', 'wm', 'density'])
    if actual_size != f'Physical size: {size}' or actual_density != f'Physical density: {density}':
        raise ValueError(f'Unexpected viewport: {actual_size}; {actual_density}')
    if output(adb + ['shell', 'settings', 'get', 'system', 'font_scale']) not in ('1.0', '1', 'null'):
        raise ValueError('Set baseline font scale to 1.0 in the dedicated AVD')
    verify_device_readiness(adb, output)
    return adb, props


def report_files(module, since):
    directory = ROOT / module / 'build/outputs/androidTest-results/connected'
    files = [f for f in directory.rglob('*.xml') if f.stat().st_mtime >= since]
    if not files:
        raise ValueError(f'No fresh instrumentation results for {module}')
    count = 0
    for file in files:
        tree = ET.parse(file)
        cases = tree.findall('.//testcase')
        count += len(cases)
        for case in cases:
            if any(case.find(tag) is not None for tag in ('failure', 'error', 'skipped')):
                raise ValueError(f'Failed or skipped test in {file}')
    if not count:
        raise ValueError(f'No executed tests for {module}')
    return files, count


def verify_installed(adb, expected):
    installed = output(adb + ['shell', 'pm', 'path', APP]).splitlines()
    if len(installed) != 1 or not installed[0].startswith('package:'):
        raise ValueError('Expected one installed base APK')
    raw = run(adb + ['exec-out', 'cat', installed[0][8:]], capture_output=True).stdout
    if hashlib.sha256(raw).hexdigest() != expected:
        raise ValueError('Installed APK differs from built candidate')


def collect(evidence, run_id, expected_hash, profile, require_complete=False, design_hash=None):
    # Read the run-specific artifacts exported by AGP before APK cleanup.
    directory = ROOT / 'study/build/outputs/connected_android_test_additional_output'
    def locate(name):
        matches = list(directory.rglob(f'{run_id}-{name}'))
        if len(matches) > 1:
            raise ValueError(f'Ambiguous test artifact: {name}')
        if matches and (matches[0].is_symlink() or not matches[0].is_file()):
            raise ValueError(f'Invalid test artifact: {name}')
        return matches[0] if matches else None

    identity = locate('apk-sha256.txt')
    if identity is None:
        if require_complete:
            raise ValueError('Missing in-test APK identity evidence')
        return
    if identity.read_text().strip() != expected_hash:
        raise ValueError('In-test APK identity differs from built candidate')
    shutil.copy2(identity, evidence / 'apk-sha256.txt')
    report = locate('design-checks.json')
    if report is None:
        if require_complete:
            raise ValueError('Missing native design checks')
    else:
        verify_report(report, design_hash)
        shutil.copy2(report, evidence / 'design-checks.json')
    expected_size = tuple(map(int, PROFILES[profile][1].split('x')))
    for screen in (*SCREENS, *S026_SCREENS):
        for suffix in ('', '-rejected'):
            name = screen + suffix + '.png'
            file = locate(name)
            if file is None:
                if require_complete and not suffix:
                    raise ValueError(f'Missing native screenshot evidence: {name}')
                continue
            raw = file.read_bytes()
            if (len(raw) < 33 or raw[:8] != b'\x89PNG\r\n\x1a\n' or raw[12:16] != b'IHDR'
                    or struct.unpack('>II', raw[16:24]) != expected_size):
                raise ValueError(f'Invalid screenshot header or geometry: {name}')
            if screen in S026_SCREENS:
                native_goldens.read_rgb(file, expected_size).close()
            (evidence / name).write_bytes(raw)


def collect_reader(evidence, run_id, profile):
    """Collect fresh reader captures; the separate strict comparator never modifies references."""
    directory = ROOT / 'study/build/outputs/connected_android_test_additional_output'
    expected_size = tuple(map(int, PROFILES[profile][1].split('x')))
    dest = evidence / 'reader-candidate'
    dest.mkdir(exist_ok=True)
    for screen in READER_SCREENS:
        name = f'reader-{screen}.png'
        matches = list(directory.rglob(f'{run_id}-{name}'))
        if len(matches) != 1 or matches[0].is_symlink() or not matches[0].is_file():
            raise ValueError(f'Missing or ambiguous reader candidate: {name}')
        raw = matches[0].read_bytes()
        if (len(raw) < 33 or raw[:8] != b'\x89PNG\r\n\x1a\n' or raw[12:16] != b'IHDR'
                or struct.unpack('>II', raw[16:24]) != expected_size):
            raise ValueError(f'Invalid reader candidate geometry: {name}')
        from PIL import Image
        with Image.open(matches[0]) as image:
            image.verify()
        (dest / name).write_bytes(raw)
    return len(READER_SCREENS)


def run_instrumentation(module, serial, run_id=None, expected_hash=None, design_hash=None):
    # ANDROID_SERIAL is the proven AGP 8.13.2 targeting path; no --serial or fallback.
    if module not in ('core', 'study') or not re.fullmatch(r'emulator-[0-9]+', serial):
        raise ValueError('Invalid instrumentation target')
    extra = ['-Pandroid.enableAdditionalTestOutput=true',
             '-Pandroid.testInstrumentationRunnerArguments.vaachakPdfCoverageCapture=true'] if module == 'core' else []
    if module == 'study':
        if not re.fullmatch(r'[0-9a-f]{32}', run_id or '') or not re.fullmatch(r'[0-9a-f]{64}', expected_hash or ''):
            raise ValueError('Missing QA run identity or candidate SHA-256')
        if not re.fullmatch(r'[0-9a-f]{64}', design_hash or ''):
            raise ValueError('Missing design contract SHA-256')
        extra = ['-Pandroid.enableAdditionalTestOutput=true',
                 f'-Pandroid.testInstrumentationRunnerArguments.vaachakQaRunId={run_id}',
                 f'-Pandroid.testInstrumentationRunnerArguments.vaachakQaApkSha256={expected_hash}',
                 f'-Pandroid.testInstrumentationRunnerArguments.vaachakQaDesignSha256={design_hash}']
    env = dict(os.environ, ANDROID_SERIAL=serial)
    print(f'Running {module} coverage with ANDROID_SERIAL={serial}', flush=True)
    run(['./gradlew', f':{module}:createDebugAndroidTestCoverageReport', *extra, *FLAGS],
        timeout=1800, env=env)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--profile', choices=PROFILES, required=True)
    parser.add_argument('--serial', required=True)
    parser.add_argument('--reset-debug-data', action='store_true', required=True,
                        help='Explicit permission to clear only Study DEBUG data on the dedicated emulator')
    parser.add_argument('--allow-other-devices', action='store_true',
                        help='Leave other devices connected; target only the selected AVD')
    args = parser.parse_args()
    if platform.system() != 'Darwin' or os.getenv('CI'):
        raise ValueError('Mac owner-side execution only')
    design_hash = verify_design(ROOT)
    baseline = native_goldens.verify(ROOT)
    native_goldens.require_pillow()
    adb, props = target(args.serial, args.profile, args.allow_other_devices)
    evidence = Path.home() / 'Downloads/vaachak-study-qa' / (time.strftime('%Y%m%d-%H%M%S') + '-' + args.profile)
    evidence.mkdir(parents=True, exist_ok=False)
    receipt = {'status': 'FAIL', 'profile': args.profile, 'serial': args.serial, 'runtime': props,
               'head': output(['git', 'rev-parse', 'HEAD']),
               'allow_other_devices': args.allow_other_devices,
               'instrumentation_targeting': 'ANDROID_SERIAL',
               'instrumentation_serial': args.serial,
               'design_version': 'V1', 'design_contract_sha256': design_hash,
               'native_golden_comparison': 'NOT_RUN', 'design_scope': 'S02.3 portrait baseline font',
               'library_golden_comparison': 'NOT_RUN', 'reader_golden_comparison': 'NOT_RUN',
               'reader_baseline_sha256': native_goldens.READER_SHA256,
               'native_baseline_sha256': native_goldens.APPROVED_SHA256,
               'ux02_overlay_sha256': native_goldens.ux02_goldens.MANIFEST_SHA256,
               'epub_overlay_sha256': native_goldens.EPUB_SHA256,
               'integrated_reader_overlay_sha256': native_goldens.INTEGRATED_SHA256,
               'library_closure_overlay_sha256': native_goldens.LIBRARY_CLOSURE_SHA256,
               'physical_size': PROFILES[args.profile][1], 'physical_density': int(PROFILES[args.profile][2])}
    started = time.time()
    run_id = uuid.uuid4().hex
    receipt['qa_run_id'] = run_id
    study_started = False
    try:
        run(['bash', 'tools/verify-local.sh'], timeout=1800)
        run(['./gradlew', ':core:assembleDebugAndroidTest', ':study:assembleDebugAndroidTest', *FLAGS], timeout=1800)
        receipt['source_sha256'] = source_id()  # Includes freshly generated Room schema.
        apk = ROOT / 'study/build/outputs/apk/debug/study-debug.apk'
        receipt['apk_sha256'] = digest(apk)
        target(args.serial, args.profile, args.allow_other_devices)
        run(adb + ['install', '-r', str(apk)], timeout=120)
        target(args.serial, args.profile, args.allow_other_devices)
        verify_installed(adb, receipt['apk_sha256'])
        if output(adb + ['shell', 'pm', 'clear', APP]) != 'Success':
            raise ValueError('Debug data reset failed')
        for module in ('core', 'study'):
            target(args.serial, args.profile, args.allow_other_devices)
            since = time.time() - 1
            if module == 'study':
                study_started = True
            run_instrumentation(module, args.serial, run_id, receipt['apk_sha256'], design_hash)
            files, count = report_files(module, since)
            receipt[module + '_tests'] = count
            if module == 'core':
                run(['python3', 'tools/ci/worker_coverage.py', 'aggregate', '--since', str(since)],
                    timeout=1500, env=dict(os.environ, ANDROID_SERIAL=args.serial))
                proof_dir = ROOT / 'core/build/reports/isolated-pdf-coverage'
                shutil.copytree(proof_dir, evidence / proof_dir.relative_to(ROOT))
                receipt['isolated_worker_coverage'] = json.loads((proof_dir / 'proof.json').read_text())['comparison']
            for file in files:
                relative = file.relative_to(ROOT)
                destination = evidence / relative
                destination.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(file, destination)
        target(args.serial, args.profile, args.allow_other_devices)
        if source_id() != receipt['source_sha256'] or digest(apk) != receipt['apk_sha256']:
            raise ValueError('Source or APK changed during QA')
        reports = output(['python3', 'tools/ci/coverage-paths.py', '--local-paths']).split(',')
        for item in reports:
            file = Path(item)
            # Require fresh instrumented coverage; JVM can be reused by Gradle for identical inputs.
            if '/coverage/androidTest/' in str(file) and file.stat().st_mtime < started - 1:
                raise ValueError(f'Stale instrumentation coverage: {file}')
            dest = evidence / file.relative_to(ROOT)
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(file, dest)
        target(args.serial, args.profile, args.allow_other_devices)
        collect(evidence, run_id, receipt['apk_sha256'], args.profile, require_complete=True, design_hash=design_hash)
        receipt['s026_candidate_frames'] = list(S026_SCREENS)
        receipt['reader_candidate_frames'] = collect_reader(evidence, run_id, args.profile)
        receipt['reader_candidate_status'] = 'OWNER_APPROVED_REPEATABILITY_REQUIRED'
        receipt['design_checks'] = verify_report(evidence / 'design-checks.json', design_hash)['checks']
        receipt['tested_apk_sha256'] = receipt['apk_sha256']
        visual = native_goldens.compare(ROOT, evidence, args.profile, baseline)
        receipt['library_golden_comparison'] = visual['status']
        receipt['native_golden_comparison'] = 'FAIL'
        reader_visual = native_goldens.compare_reader(ROOT, evidence, args.profile, baseline)
        receipt['reader_golden_comparison'] = reader_visual['status']
        if visual['status'] != 'PASS' or reader_visual['status'] != 'PASS':
            raise ValueError('Native visual regression; review both comparison reports and diff images')
        receipt['reader_candidate_status'] = 'OWNER_APPROVED_EXACT_MATCH'
        receipt['native_golden_comparison'] = 'PASS'
        receipt['status'] = 'PASS'
    except Exception as exc:
        receipt['error'] = str(exc)
        raise
    finally:
        try:
            if study_started and receipt['status'] != 'PASS':
                collect(evidence, run_id, receipt['apk_sha256'], args.profile, design_hash=design_hash)
        except (ValueError, OSError, subprocess.SubprocessError) as exc:
            print(f'Evidence collection incomplete: {exc}', file=sys.stderr)
        receipt['files'] = {str(f.relative_to(evidence)): digest(f) for f in evidence.rglob('*') if f.is_file()}
        (evidence / 'receipt.json').write_text(json.dumps(receipt, indent=2) + '\n')
        print(f"{receipt['status']}: {evidence}")


if __name__ == '__main__':
    try:
        main()
    except (ValueError, OSError, subprocess.SubprocessError) as exc:
        sys.exit(f'STOP: {exc}')
