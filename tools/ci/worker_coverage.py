#!/usr/bin/env python3
"""Regenerate AGP's Core device report from genuine host and isolated-worker data.

No XML counters are authored here. Only AGP/JaCoCo generates coverage reports.
The connected test task is excluded from the second, report-only invocation.
"""
import argparse
import hashlib
import json
import math
import os
from pathlib import Path
import re
import shutil
import subprocess
import struct
import sys
import tempfile
import time
import xml.etree.ElementTree as ET

sys.dont_write_bytecode = True
import worker_snapshot

ROOT = Path(__file__).resolve().parents[2]
RAW = Path('core/build/outputs/code_coverage/debugAndroidTest/connected')
EXTRA = Path('core/build/outputs/connected_android_test_additional_output/debugAndroidTest/connected')
TESTS = Path('core/build/outputs/androidTest-results/connected/debug')
REPORT = Path('core/build/reports/coverage/androidTest/debug/connected/report.xml')
PROOF = Path('core/build/reports/isolated-pdf-coverage')
TASK = ':core:createDebugAndroidTestCoverageReport'
EXCLUDED = ':core:connectedDebugAndroidTest'
CAPTURE_FLAGS = ('-Pandroid.enableAdditionalTestOutput=true',
                 '-Pandroid.testInstrumentationRunnerArguments.vaachakPdfCoverageCapture=true')
GRADLE_FLAGS = ('--no-daemon', '--no-configuration-cache', '--no-build-cache', '--console=plain', '--stacktrace')
REQUIRED_TESTS = {'nonExportedIsolatedManifest', 'actualWorkerUidAndReadOnlyDescriptor',
                  'isolatedRasterAndPageRejection', 'authorizedSessionRenderResumeAndRemoval',
                  'rejectsNonPdfMissingAndPendingCopies',
                  'studyToolsKeepBookmarksAndTextBoundToPrivateEdition'}
METRICS = ('pdf-worker-render-metrics.json', 'pdf-reader-render-metrics.json')
APP_PREFIX = b'org/vaachak/study/core/'


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def regular(path):
    if path.is_symlink() or path.resolve() != path or not path.is_file():
        raise ValueError(f'Missing or unsafe file: {path}')
    return path


def fresh(path, since):
    regular(path)
    if path.stat().st_mtime < since:
        raise ValueError(f'Stale coverage input: {path}')
    return path


def one(folder, pattern):
    matches = list(folder.rglob(pattern))
    if len(matches) != 1:
        raise ValueError(f'Expected one {pattern} under {folder}, found {len(matches)}')
    return regular(matches[0])


def source_id(root):
    paths = subprocess.check_output(['git', 'ls-files', '-z', '--cached', '--others', '--exclude-standard'], cwd=root)
    digest = hashlib.sha256()
    for raw in sorted(set(paths.split(b'\0')) - {b''}):
        digest.update(raw + b'\0' + bytes.fromhex(sha(regular(root / os.fsdecode(raw)))))
    return digest.hexdigest()


def class_id(raw):
    """JaCoCo CRC-64 class identity (including its Java 9 compatibility rule)."""
    if len(raw) < 10 or raw[:4] != b'\xca\xfe\xba\xbe':
        raise ValueError('Not a JVM class file')
    if raw[6:8] == b'\x00\x35':
        raw = raw[:7] + b'\x34' + raw[8:]
    value = 0
    for byte in raw:
        value ^= byte
        for _ in range(8):
            value = (value >> 1) ^ (0xd800000000000000 if value & 1 else 0)
    return f'{value:016x}'


def app_records(folder):
    records = {}
    for name in worker_snapshot.NAMES:
        raw = one(folder, name).read_bytes()
        for cls, (identity, count, bits) in worker_snapshot.inspect(raw, all_classes=True).items():
            if not cls.startswith(APP_PREFIX):
                if cls.startswith(b'org/vaachak/'):
                    raise ValueError('Unexpected application class in Core worker capture')
                continue
            if not re.fullmatch(rb'org/vaachak/study/core/[A-Za-z0-9_$/]+', cls):
                raise ValueError('Invalid worker class name')
            key = cls.decode('ascii')
            old_id, old_count, old_bits = records.get(key, (identity, count, 0))
            if (old_id, old_count) != (identity, count):
                raise ValueError(f'Mixed worker class identities: {key}')
            records[key] = (identity, count, old_bits | bits)
    return records


def class_files(root, records):
    result = {}
    # Match the original bytecode identity, not a similarly named instrumented class.
    for cls, (identity, _, _) in records.items():
        suffix = cls + '.class'
        candidates = sorted(p for folder in ('core/build/tmp/kotlin-classes/debug', 'core/build/intermediates')
                            for p in (root / folder).rglob(Path(suffix).name))
        matching = [p for p in candidates if p.as_posix().endswith('/' + suffix)
                    and not p.is_symlink() and p.resolve() == p and p.is_file()
                    and class_id(p.read_bytes()) == identity]
        if not matching or len({sha(p) for p in matching}) != 1:
            raise ValueError(f'No unambiguous original class matches worker ID {identity}: {cls}')
        result[cls] = matching[0]
    return result


def passed_tests(path):
    tree = ET.parse(regular(path)).getroot()
    cases = tree.findall('.//testcase')
    names = {c.get('name') for c in cases if c.get('classname', '').endswith(('.PdfIsolationTest', '.PdfRenderingTest'))}
    if not cases or not REQUIRED_TESTS <= names or any(
        case.find(tag) is not None for case in cases for tag in ('failure', 'error', 'skipped')
    ):
        raise ValueError('Missing, failed or skipped Core isolation tests')
    for suite in tree.iter('testsuite'):
        if any(int(suite.get(k, '0')) for k in ('errors', 'failures', 'skipped')):
            raise ValueError('Core instrumentation suite failed')
    return len(cases)


def report_inventory(path):
    tree = ET.parse(regular(path)).getroot()
    if tree.tag != 'report':
        raise ValueError('Not a JaCoCo XML report')
    classes, lines = {}, {}
    for package in tree.findall('.//package'):
        for cls in package.findall('class'):
            name = cls.attrib['name']
            if name in classes:
                raise ValueError(f'Duplicate class: {name}')
            classes[name] = (cls.get('sourcefilename'), {
                c.attrib['type']: (int(c.attrib['missed']), int(c.attrib['covered']))
                for c in cls.findall('counter')})
        for source in package.findall('sourcefile'):
            for line in source.findall('line'):
                key = (package.attrib['name'], source.attrib['name'], int(line.attrib['nr']))
                if key in lines:
                    raise ValueError(f'Duplicate source line: {key}')
                lines[key] = tuple(int(line.attrib.get(k, '0')) for k in ('mi', 'ci', 'mb', 'cb'))
    if not classes or not lines:
        raise ValueError('Empty device coverage report')
    return classes, lines


def compare_reports(before, after):
    a_classes, a_lines = report_inventory(before)
    b_classes, b_lines = report_inventory(after)
    if a_classes.keys() != b_classes.keys() or a_lines.keys() != b_lines.keys():
        raise ValueError('Class or source-line inventory changed during report regeneration')
    for key, old in a_lines.items():
        new = b_lines[key]
        if (sum(old[:2]), sum(old[2:])) != (sum(new[:2]), sum(new[2:])) or new[1] < old[1] or new[3] < old[3]:
            raise ValueError(f'Coverage lost or executable line changed: {key}')
    for key, (source, old) in a_classes.items():
        new_source, new = b_classes[key]
        if source != new_source or old.keys() != new.keys():
            raise ValueError(f'Class counter inventory changed: {key}')
        for kind, (missed, covered) in old.items():
            now_missed, now_covered = new[kind]
            if missed + covered != now_missed + now_covered or now_covered < covered:
                raise ValueError(f'Class coverage lost or changed: {key}/{kind}')
    workers = {}
    for name in worker_snapshot.REQUIRED:
        key = name.decode()
        old = a_classes[key][1]['LINE']
        new = b_classes[key][1]['LINE']
        if old[1] != 0 or new[1] <= 0:
            raise ValueError(f'Expected fresh zero-to-positive worker line coverage: {key}')
        workers[key] = {'before_covered': old[1], 'after_covered': new[1], 'lines': sum(new)}
    return {'class_count': len(a_classes), 'source_line_count': len(a_lines), 'workers': workers,
            'newly_covered_source_lines': sum(a_lines[k][1] == 0 and b_lines[k][1] > 0 for k in a_lines)}


def report_command(root):
    # Dry-run inspects the graph before any report-only execution; never run tests or install an APK here.
    cmd = ['./gradlew', TASK, '-x', EXCLUDED, *CAPTURE_FLAGS, *GRADLE_FLAGS]
    plan = subprocess.run([*cmd, '--dry-run'], cwd=root, check=True, capture_output=True, text=True, timeout=300)
    tasks = re.findall(r'(?m)^(:\S+)\s+SKIPPED\s*$', plan.stdout)
    if TASK not in tasks or any(re.search(r'(?i)(connected|manageddevice|device.*test|:install|:uninstall)', t)
                                for t in tasks):
        raise ValueError('Unexpected report-only Gradle task graph:\n' + plan.stdout)
    subprocess.run(cmd, cwd=root, check=True, timeout=900)


def proof_files(folder):
    result = {}
    for p in folder.rglob('*'):
        if p.is_symlink() or p.resolve() != p:
            raise ValueError('Unsafe coverage evidence path')
        if p.is_file() and p.name != 'proof.json':
            result[p.relative_to(folder).as_posix()] = sha(p)
    return result


def render_metrics(folder):
    worker = json.loads(one(folder, METRICS[0]).read_text())
    reader = json.loads(one(folder, METRICS[1]).read_text())
    valid_int = lambda v: type(v) is int
    samples = reader['render_ms']
    if (not isinstance(samples, list) or len(samples) != 3 or
            not all(valid_int(v) and 0 <= v < 60_000 for v in samples) or
            not valid_int(worker['worker_render_ms']) or not 0 <= worker['worker_render_ms'] < 60_000 or
            not all(valid_int(v) and v >= -1 for v in (worker['worker_post_render_pss_kib'],
                reader['host_pss_before_kib'], reader['host_pss_after_kib'])) or
            worker['raster_bytes'] != 612 * 792 * 4 or reader['raster_max_bytes'] != 612 * 792 * 4):
        raise ValueError('Invalid PDF rendering measurements')
    return {'worker': worker, 'reader': reader}


def verify(root=ROOT):
    root = Path(root).resolve(strict=True)
    folder = root / PROOF
    proof = json.loads(regular(folder / 'proof.json').read_text())
    if proof['status'] != 'PASS' or proof['source_sha256'] != source_id(root):
        raise ValueError('Worker report proof does not match current checkout')
    if proof['files'] != proof_files(folder):
        raise ValueError('Worker proof file integrity mismatch')
    if sha(regular(root / REPORT)) != sha(regular(folder / 'merged.xml')):
        raise ValueError('Combined Core report changed after qualification')
    if sha(one(root / RAW, 'coverage.ec')) != sha(regular(folder / 'main-process.ec')):
        raise ValueError('Main-process coverage changed after qualification')
    if sha(one(root / TESTS, 'TEST-*.xml')) != sha(regular(folder / 'tests.xml')):
        raise ValueError('Instrumentation result changed after qualification')
    if proof['test_count'] != passed_tests(folder / 'tests.xml'):
        raise ValueError('Worker test count mismatch')
    if proof['snapshots'] != worker_snapshot.verify(folder / 'snapshots'):
        raise ValueError('Worker snapshot proof mismatch')
    if proof['snapshots'] != worker_snapshot.verify(root / EXTRA):
        raise ValueError('Current worker snapshots differ from qualified data')
    if proof['render_metrics'] != render_metrics(folder) or proof['render_metrics'] != render_metrics(root / EXTRA):
        raise ValueError('PDF render measurements changed after qualification')
    records = app_records(folder / 'snapshots')
    classes = class_files(root, records)
    for cls, file in classes.items():
        if sha(file) != sha(regular(folder / 'classes' / (cls + '.class'))):
            raise ValueError(f'Compiled class changed after qualification: {cls}')
    if proof['comparison'] != compare_reports(folder / 'original.xml', folder / 'merged.xml'):
        raise ValueError('Worker report comparison proof mismatch')
    return proof


def aggregate(root, since):
    root = Path(root).resolve(strict=True)
    if not math.isfinite(since) or not 0 < since <= time.time():
        raise ValueError('Invalid test start timestamp')
    main = fresh(one(root / RAW, 'coverage.ec'), since)
    if {p for p in (root / RAW).rglob('*') if p.is_file()} != {main}:
        raise ValueError('Unexpected pre-existing execution data; run fresh Core instrumentation')
    tests = fresh(one(root / TESTS, 'TEST-*.xml'), since)
    count = passed_tests(tests)
    original = fresh(root / REPORT, since)
    captures = {name: fresh(one(root / EXTRA, name), since) for name in worker_snapshot.NAMES}
    metrics = {name: fresh(one(root / EXTRA, name), since) for name in METRICS}
    measurements = render_metrics(root / EXTRA)
    snapshots = worker_snapshot.verify(root / EXTRA)
    records = app_records(root / EXTRA)
    classes = class_files(root, records)
    fingerprint = source_id(root)
    # Retain unmodified raw data, matching classes and reports under build/reports for local receipts and CI artifacts.
    folder = root / PROOF
    if folder.resolve() != folder or folder.is_symlink():
        raise ValueError('Unsafe worker evidence directory')
    if folder.exists():
        if not folder.is_dir():
            raise ValueError('Unexpected worker evidence path')
        shutil.rmtree(folder)
    folder.mkdir(parents=True)
    (folder / 'snapshots').mkdir()
    shutil.copy2(main, folder / 'main-process.ec')
    shutil.copy2(tests, folder / 'tests.xml')
    shutil.copy2(original, folder / 'original.xml')
    for name, file in captures.items():
        shutil.copy2(file, folder / 'snapshots' / name)
    for name, file in metrics.items():
        shutil.copy2(file, folder / name)
    for cls, file in classes.items():
        dest = folder / 'classes' / (cls + '.class')
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(file, dest)
    staged = []
    report_dir = original.parent
    with tempfile.TemporaryDirectory(prefix='vaachak-original-report-', dir=report_dir.parent) as temp:
        backup = Path(temp) / 'connected'
        report_dir.rename(backup)
        success = False
        try:
            for name in worker_snapshot.NAMES:
                dest = main.parent / ('vaachak-' + name)
                with dest.open('xb') as stream:
                    staged.append(dest)
                    stream.write((folder / 'snapshots' / name).read_bytes())
            report_command(root)
            comparison = compare_reports(folder / 'original.xml', original)
            if sha(main) != sha(folder / 'main-process.ec') or fingerprint != source_id(root):
                raise ValueError('Source or original execution data changed during aggregation')
            shutil.copy2(original, folder / 'merged.xml')
            proof = {'status': 'PASS', 'source_sha256': fingerprint, 'test_count': count,
                     'since': since, 'snapshots': snapshots, 'comparison': comparison,
                     'render_metrics': measurements,
                     'files': proof_files(folder)}
            (folder / 'proof.json').write_text(json.dumps(proof, indent=2) + '\n')
            verify(root)
            success = True
        finally:
            for dest in staged:
                dest.unlink(missing_ok=True)
            if not success:
                (folder / 'proof.json').unlink(missing_ok=True)
                if report_dir.exists():
                    shutil.rmtree(report_dir)
                backup.rename(report_dir)
    print(json.dumps(comparison, indent=2))
    print('PASS: genuine isolated worker probes aggregated by AGP; original coverage retained')
    return proof


if __name__ == '__main__':
    try:
        parser = argparse.ArgumentParser(description=__doc__)
        parser.add_argument('command', choices=('aggregate', 'verify'))
        parser.add_argument('--since', type=float)
        args = parser.parse_args()
        if args.command == 'aggregate':
            if args.since is None:
                parser.error('aggregate requires --since from the fresh Core test start')
            aggregate(ROOT, args.since)
        else:
            verify(ROOT)
            print('PASS: current Core report has verified isolated-worker execution data')
    except (OSError, ValueError, KeyError, TypeError, ET.ParseError, struct.error, subprocess.SubprocessError) as exc:
        sys.exit(f'STOP: {exc}')
