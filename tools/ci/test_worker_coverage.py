#!/usr/bin/env python3
"""Host-only synthetic tests for the collection guard; never application coverage data."""
import os
import json
from pathlib import Path
import struct
import subprocess
import sys
import tempfile
import time
import unittest
from unittest.mock import patch

sys.dont_write_bytecode = True
import worker_coverage as w
import worker_snapshot as snapshot


def utf(raw):
    return struct.pack('>H', len(raw)) + raw


def sample(classes, bits=3):
    return snapshot.HEADER + b'\x10' + utf(b'synthetic-only') + bytes(16) + b''.join(
        b'\x11' + bytes.fromhex(identity) + utf(name.encode()) + bytes([7, bits])
        for name, identity in classes.items())


def xml(covered=False, *, lose=False, remove=False, changed_total=False):
    root = w.ET.Element('report', name='synthetic-only')
    pkg = w.ET.SubElement(root, 'package', name='org/vaachak/study/core')
    source = w.ET.SubElement(pkg, 'sourcefile', name='IsolatedPdfService.kt')
    for i, name in enumerate(snapshot.REQUIRED, 1):
        c = 1 if covered else 0
        cls = w.ET.SubElement(pkg, 'class', name=name.decode(), sourcefilename='IsolatedPdfService.kt')
        w.ET.SubElement(cls, 'counter', type='LINE', missed=str(1-c), covered=str(c))
        if not remove or i != 2:
            w.ET.SubElement(source, 'line', nr=str(i), mi=str(1-c), ci=str(c), mb='0', cb='0')
    other = w.ET.SubElement(pkg, 'class', name='org/vaachak/study/core/Other', sourcefilename='Other.kt')
    w.ET.SubElement(other, 'counter', type='LINE', missed='1' if lose else '0', covered='0' if lose else '1')
    other_source = w.ET.SubElement(pkg, 'sourcefile', name='Other.kt')
    w.ET.SubElement(other_source, 'line', nr='1', mi='1' if lose else '0',
                    ci='0' if lose else ('2' if changed_total else '1'), mb='0', cb='0')
    return w.ET.tostring(root)


class ParserTests(unittest.TestCase):
    def setUp(self):
        self.classes = {n.decode(): f'{i+1:016x}' for i,n in enumerate(snapshot.REQUIRED)}

    def test_valid(self):
        self.assertEqual(len(snapshot.inspect(sample(self.classes))), len(snapshot.REQUIRED))

    def test_bad_header(self):
        with self.assertRaises(ValueError): snapshot.inspect(b'wrong')

    def test_truncated(self):
        with self.assertRaises(ValueError): snapshot.inspect(sample(self.classes)[:-1])

    def test_no_hits(self):
        with self.assertRaises(ValueError): snapshot.inspect(sample(self.classes, 0))

    def test_padding(self):
        with self.assertRaises(ValueError): snapshot.inspect(sample(self.classes, 128))

    def test_missing(self):
        with tempfile.TemporaryDirectory() as tmp:
            with self.assertRaises(ValueError): snapshot.verify(Path(tmp))

    def test_mixed_id(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for i, name in enumerate(snapshot.NAMES):
                (root / name).write_bytes(sample(self.classes, 1 << (i % 7)))
            self.assertEqual(snapshot.verify(root)['union'][snapshot.REQUIRED[0].decode()]['hit_probes'], 7)
            changed = dict(self.classes)
            changed[next(iter(changed))] = '0000000000000009'
            (root / snapshot.NAMES[0]).write_bytes(sample(changed))
            with self.assertRaisesRegex(ValueError, 'Mixed worker'): snapshot.verify(root)

    def test_crc_java9_rule_and_bad_header(self):
        raw = bytes.fromhex('cafebabe000000340001') + b'synthetic'
        self.assertEqual(w.class_id(raw), w.class_id(raw[:7]+b'\x35'+raw[8:]))
        self.assertNotEqual(w.class_id(raw), w.class_id(raw+b'changed'))
        with self.assertRaises(ValueError): w.class_id(b'invalid')


class AggregationTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name).resolve()
        subprocess.run(['git','init','-q'], cwd=self.root, check=True)
        (self.root / '.gitignore').write_text('core/build/\n')
        (self.root / 'source.kt').write_text('synthetic source\n')
        self.since = time.time()-1
        self.main = self.put(w.RAW/'emulator/coverage.ec', b'original-main-process-execution-data')
        self.report = self.put(w.REPORT, xml())
        tests = w.ET.Element('testsuite', tests='5', failures='0', errors='0', skipped='0')
        for name in w.REQUIRED_TESTS:
            cls = 'PdfIsolationTest' if name in ('nonExportedIsolatedManifest', 'actualWorkerUidAndReadOnlyDescriptor') else 'PdfRenderingTest'
            w.ET.SubElement(tests, 'testcase', classname='org.vaachak.study.core.' + cls, name=name)
        self.tests = self.put(w.TESTS/'TEST-core.xml', w.ET.tostring(tests))
        self.put(w.EXTRA/'emulator'/w.METRICS[0], json.dumps({'worker_render_ms': 100,
            'worker_post_render_pss_kib': 2000, 'raster_bytes': 612*792*4}).encode())
        self.put(w.EXTRA/'emulator'/w.METRICS[1], json.dumps({'render_ms': [100, 150, 120],
            'host_pss_before_kib': 1000, 'host_pss_after_kib': 1100, 'raster_max_bytes': 612*792*4}).encode())
        self.classes = {}
        for i,name in enumerate(snapshot.REQUIRED):
            cls = name.decode()
            data = bytes.fromhex('cafebabe0000003d0001') + b'synthetic-bytecode-only' + bytes([i])
            p = self.put(Path('core/build/tmp/kotlin-classes/debug')/(cls+'.class'), data)
            self.classes[cls] = w.class_id(p.read_bytes())
        for name in snapshot.NAMES:
            self.put(w.EXTRA/'emulator'/name, sample(self.classes))
        self.original = self.report.read_bytes()
        self.raw = self.main.read_bytes()

    def put(self, path, raw):
        p = self.root/path
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_bytes(raw)
        return p

    def mock_report(self, root):
        self.assertEqual(root, self.root)
        self.assertEqual(self.main.read_bytes(), self.raw)
        self.assertFalse(self.report.exists())
        for name in snapshot.NAMES:
            self.assertEqual((self.main.parent/('vaachak-'+name)).read_bytes(),
                             (self.root/w.EXTRA/'emulator'/name).read_bytes())
        self.put(w.REPORT, xml(True))

    def aggregate(self):
        with patch.object(w,'report_command', side_effect=self.mock_report), patch('builtins.print'):
            return w.aggregate(self.root,self.since)

    def test_aggregation_and_verification(self):
        result = self.aggregate()
        self.assertEqual(result['comparison']['newly_covered_source_lines'], len(snapshot.REQUIRED))
        self.assertEqual(w.verify(self.root), result)
        self.assertEqual(list(self.main.parent.iterdir()), [self.main])
        self.assertEqual(self.main.read_bytes(),self.raw)
        self.assertEqual((self.root/w.PROOF/'original.xml').read_bytes(),self.original)

    def test_stale_snapshot(self):
        path = self.root/w.EXTRA/'emulator'/snapshot.NAMES[0]
        os.utime(path,(self.since-10,self.since-10))
        with self.assertRaisesRegex(ValueError,'Stale coverage'): self.aggregate()

    def test_wrong_class_id(self):
        path = next((self.root/'core/build/tmp').rglob('*.class'))
        path.write_bytes(path.read_bytes()+b'changed')
        with self.assertRaisesRegex(ValueError,'No unambiguous original class'): self.aggregate()

    def test_duplicate_snapshot(self):
        name = snapshot.NAMES[0]
        self.put(w.EXTRA/'other'/name,sample(self.classes))
        with self.assertRaisesRegex(ValueError,'Expected one'): self.aggregate()

    def test_missing_render_snapshot(self):
        (self.root/w.EXTRA/'emulator'/'worker-render.ec').write_bytes(sample({k: v for k,v in self.classes.items()
            if k != snapshot.RENDER_CLASS.decode()}))
        with self.assertRaisesRegex(ValueError,'No executed renderer probes'): self.aggregate()

    def test_missing_text_snapshot(self):
        (self.root/w.EXTRA/'emulator'/'worker-text.ec').write_bytes(sample({k: v for k,v in self.classes.items()
            if k != snapshot.TEXT_CLASS.decode()}))
        with self.assertRaisesRegex(ValueError, 'No executed PDF text probes'): self.aggregate()

    def test_missing_measurements(self):
        (self.root/w.EXTRA/'emulator'/w.METRICS[0]).unlink()
        with self.assertRaisesRegex(ValueError,'Expected one'): self.aggregate()

    def test_invalid_measurement(self):
        path = self.root/w.EXTRA/'emulator'/w.METRICS[1]
        data = json.loads(path.read_text()); data['render_ms'] = [True, 2, 3]
        path.write_text(json.dumps(data))
        with self.assertRaisesRegex(ValueError,'Invalid PDF rendering measurements'): self.aggregate()

    def test_missing_tests(self):
        self.tests.write_text('<testsuite/>')
        with self.assertRaisesRegex(ValueError,'Missing, failed or skipped'): self.aggregate()

    def test_preexisting_worker_data(self):
        self.put(w.RAW/'extra.ec',b'old')
        with self.assertRaisesRegex(ValueError,'Unexpected pre-existing'): self.aggregate()

    def test_report_failure_restores_original(self):
        def failure(root):
            self.put(w.REPORT,b'partial')
            raise subprocess.CalledProcessError(1,['gradlew'])
        with patch.object(w,'report_command',side_effect=failure):
            with self.assertRaises(subprocess.CalledProcessError): w.aggregate(self.root,self.since)
        self.assertEqual(self.report.read_bytes(),self.original)
        self.assertEqual(list(self.main.parent.iterdir()),[self.main])
        self.assertFalse((self.root/w.PROOF/'proof.json').exists())

    def test_no_worker_coverage_fails_and_restores(self):
        with patch.object(w,'report_command',side_effect=lambda root:self.put(w.REPORT,xml())):
            with self.assertRaisesRegex(ValueError,'zero-to-positive'): w.aggregate(self.root,self.since)
        self.assertEqual(self.report.read_bytes(),self.original)
        self.assertEqual(list(self.main.parent.iterdir()),[self.main])

    def test_regression_fails(self):
        new = self.put(Path('core/build/new.xml'),xml(True,lose=True))
        with self.assertRaisesRegex(ValueError,'Coverage lost'): w.compare_reports(self.report,new)

    def test_inventory_loss(self):
        new = self.put(Path('core/build/new.xml'),xml(True,remove=True))
        with self.assertRaisesRegex(ValueError,'inventory changed'): w.compare_reports(self.report,new)

    def test_changed_executable_line(self):
        new = self.put(Path('core/build/new.xml'),xml(True,changed_total=True))
        with self.assertRaisesRegex(ValueError,'executable line changed'): w.compare_reports(self.report,new)

    def test_source_change_after_merge(self):
        self.aggregate()
        (self.root/'source.kt').write_text('different source')
        with self.assertRaisesRegex(ValueError,'current checkout'): w.verify(self.root)

    def test_sonar_entrypoints_preserve_worker_proof(self):
        # No bytecode ignore in this fixture: the entrypoints must prevent writes themselves.
        (self.root / '.gitignore').write_text('core/build/\nstudy/build/\n')
        scripts = Path(__file__).resolve().parent
        names = ('test_sonar_quality.py', 'sonar_quality.py', 'coverage-paths.py',
                 'worker_coverage.py', 'worker_snapshot.py', 'ci_scope.py')
        for name in names:
            self.put(Path('tools/ci') / name, (scripts / name).read_bytes())
        unit = Path('build/reports/jacoco/jacocoDebugUnitTestReport/jacocoDebugUnitTestReport.xml')
        self.put(Path('core') / unit, xml(True))
        self.put(Path('study') / unit, xml(True))
        self.put(Path('study') / w.REPORT.relative_to('core'), xml(True))
        proof = self.aggregate()
        env = dict(os.environ)
        for key in ('PYTHONDONTWRITEBYTECODE', 'PYTHONPYCACHEPREFIX', 'PYTHONPATH'):
            env.pop(key, None)
        for args in (['test_sonar_quality.py'], ['coverage-paths.py', '--local-paths']):
            result = subprocess.run([sys.executable, str(self.root / 'tools/ci' / args[0]), *args[1:]],
                                    cwd=self.root, env=env, capture_output=True, text=True, timeout=60)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            self.assertFalse(list(self.root.rglob('__pycache__')))
            self.assertEqual(w.verify(self.root), proof)

    def test_generated_cache_ignored_but_tracked_change_rejected(self):
        # Use the actual repository ignore policy, not an invented fixture rule.
        (self.root / '.gitignore').write_bytes((w.ROOT / '.gitignore').read_bytes())
        proof = self.aggregate()
        path = Path('tools/ci/__pycache__/sonar_quality.cpython-test.pyc')
        self.put(path, b'synthetic generated cache')
        self.assertEqual(w.verify(self.root), proof)
        subprocess.run(['git', 'add', '-f', str(path)], cwd=self.root, check=True)
        with self.assertRaisesRegex(ValueError, 'current checkout'):
            w.verify(self.root)

    def test_raw_data_change_after_merge(self):
        self.aggregate()
        self.main.write_bytes(b'different raw data')
        with self.assertRaisesRegex(ValueError,'Main-process coverage changed'): w.verify(self.root)

    def test_report_change_after_merge(self):
        self.aggregate()
        self.report.write_bytes(self.original)
        with self.assertRaisesRegex(ValueError,'Combined Core report changed'): w.verify(self.root)

    def test_worker_class_replaced_after_merge(self):
        self.aggregate()
        path = next((self.root/'core/build/tmp').rglob('*.class'))
        path.write_bytes(path.read_bytes()+b'changed')
        with self.assertRaisesRegex(ValueError,'No unambiguous original class'): w.verify(self.root)

    def test_proof_file_tamper(self):
        self.aggregate()
        (self.root/w.PROOF/'snapshots'/snapshot.NAMES[0]).write_bytes(b'tampered')
        with self.assertRaisesRegex(ValueError,'integrity mismatch'): w.verify(self.root)

    def test_report_graph_rejects_device_task(self):
        plan = subprocess.CompletedProcess([],0,stdout=f'{w.TASK} SKIPPED\n{w.EXCLUDED} SKIPPED\n')
        with patch.object(w.subprocess,'run',return_value=plan) as run:
            with self.assertRaisesRegex(ValueError,'Unexpected report-only'): w.report_command(self.root)
            run.assert_called_once()

    def test_report_graph_accepts_report_only(self):
        plan = subprocess.CompletedProcess([],0,stdout=f':core:compileDebugKotlin SKIPPED\n{w.TASK} SKIPPED\n')
        with patch.object(w.subprocess,'run',side_effect=[plan,subprocess.CompletedProcess([],0)]) as run:
            w.report_command(self.root)
            self.assertEqual(run.call_count,2)
            self.assertIn(w.EXCLUDED,run.call_args.args[0])
            self.assertIn('-x',run.call_args.args[0])


if __name__ == '__main__':
    unittest.main()
