import importlib.util
import json
import shutil
import os
import struct
import sys
import tempfile
import unittest
import zlib
from pathlib import Path
from unittest.mock import patch

sys.dont_write_bytecode = True
ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))
import design_contract
spec = importlib.util.spec_from_file_location('qa', ROOT / 'tools/qa/run-local.py')
qa = importlib.util.module_from_spec(spec)
spec.loader.exec_module(qa)
RUN = 'a' * 32
HASH = 'b' * 64
DESIGN = 'd' * 64


def png(width, height):
    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))
    header = struct.pack('>IIBBBBB', width, height, 8, 0, 0, 0, 0)
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', header)
            + chunk(b'IDAT', zlib.compress(b'\0' * ((width + 1) * height))) + chunk(b'IEND', b''))


class EvidenceTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.output = self.root / 'study/build/outputs/connected_android_test_additional_output/debugAndroidTest/connected/phone'
        self.output.mkdir(parents=True)
        self.evidence = self.root / 'evidence'
        self.evidence.mkdir()
        self.patcher = patch.object(qa, 'ROOT', self.root)
        self.patcher.start()
        self.addCleanup(self.patcher.stop)

    def make(self, name, raw):
        (self.output / f'{RUN}-{name}').write_bytes(raw)

    def identity(self, hash_value=HASH):
        self.make('apk-sha256.txt', (hash_value + '\n').encode())
        self.make('design-checks.json', json.dumps({'version': 'V1', 'contract_sha256': DESIGN,
                                                   'checks': design_contract.CHECKS}).encode())

    def collect(self, complete=True):
        qa.collect(self.evidence, RUN, HASH, 'phone', require_complete=complete, design_hash=DESIGN)

    def test_after_uninstall(self):
        self.identity()
        image = png(1080, 2400)
        for screen in (*qa.SCREENS, *qa.S026_SCREENS):
            self.make(screen + '.png', image)
        with patch.object(qa, 'run', side_effect=AssertionError('No ADB required after cleanup')):
            self.collect()
        self.assertEqual(qa.S026_SCREENS, ('s026-workspace', 's026-metadata'))
        self.assertEqual(len(list(self.evidence.glob('*.png'))), 24)
        self.assertEqual(
            {path.name for path in self.evidence.glob('*.png')},
            {screen + '.png' for screen in (*qa.SCREENS, *qa.S026_SCREENS)},
        )
        self.assertEqual((self.evidence / 'apk-sha256.txt').read_text().strip(), HASH)

    def test_missing_populated_library_frame(self):
        self.identity()
        image = png(1080, 2400)
        for screen in (*qa.SCREENS, *qa.S026_SCREENS):
            if screen != 'library-populated-light':
                self.make(screen + '.png', image)
        with self.assertRaisesRegex(ValueError, 'Missing native screenshot evidence: library-populated-light'):
            self.collect()

    def test_missing_s026_frame(self):
        self.identity()
        image = png(1080, 2400)
        for missing in ('s026-workspace', 's026-metadata'):
            with self.subTest(screen=missing):
                for screen in (*qa.SCREENS, *qa.S026_SCREENS):
                    self.make(screen + '.png', image)
                (self.output / f'{RUN}-{missing}.png').unlink()
                with self.assertRaisesRegex(
                    ValueError, f'Missing native screenshot evidence: {missing}'
                ):
                    self.collect()

    def test_missing_identity(self):
        with self.assertRaisesRegex(ValueError, 'Missing in-test'):
            self.collect()

    def test_wrong_hash(self):
        self.identity('c' * 64)
        with self.assertRaisesRegex(ValueError, 'identity differs'):
            self.collect()

    def test_stale_run_ignored(self):
        (self.output / ('c' * 32 + '-apk-sha256.txt')).write_text(HASH)
        with self.assertRaisesRegex(ValueError, 'Missing in-test'):
            self.collect()

    def test_partial(self):
        self.identity()
        self.make('today-light-rejected.png', png(1080, 2400))
        self.collect(False)
        self.assertTrue((self.evidence / 'today-light-rejected.png').exists())
        with self.assertRaisesRegex(ValueError, 'Missing native screenshot'):
            self.collect()

    def test_wrong_geometry(self):
        self.identity()
        self.make('today-light.png', png(720, 720))
        with self.assertRaisesRegex(ValueError, 'geometry'):
            self.collect()

    def test_missing_design_report(self):
        self.identity()
        (self.output / f'{RUN}-design-checks.json').unlink()
        with self.assertRaisesRegex(ValueError, 'Missing native design checks'):
            self.collect()

    def test_wrong_design_report(self):
        self.identity()
        self.make('design-checks.json', b'{"version":"V2"}')
        with self.assertRaisesRegex(ValueError, 'Native design evidence'):
            self.collect()

    def test_incomplete_design_report(self):
        self.identity()
        self.make('design-checks.json', json.dumps({'version': 'V1', 'contract_sha256': DESIGN,
                                                   'checks': design_contract.CHECKS[:-1]}).encode())
        with self.assertRaisesRegex(ValueError, 'Native design evidence'):
            self.collect()

    def test_duplicate_output(self):
        self.identity()
        another = self.output.parent / 'other'
        another.mkdir()
        (another / f'{RUN}-apk-sha256.txt').write_text(HASH)
        with self.assertRaisesRegex(ValueError, 'Ambiguous'):
            self.collect()


class TargetingTest(unittest.TestCase):
    def test_coverage_commands(self):
        with patch.dict(os.environ, {'ANDROID_SERIAL': 'TITAN2'}), patch.object(qa, 'run') as run:
            for module in ('core', 'study'):
                qa.run_instrumentation(module, 'emulator-5554', RUN, HASH, DESIGN)
                args, kwargs = run.call_args
                self.assertIn(f':{module}:createDebugAndroidTestCoverageReport', args[0])
                self.assertNotIn('--serial', args[0])
                self.assertEqual(kwargs['env']['ANDROID_SERIAL'], 'emulator-5554')
                self.assertEqual(os.environ['ANDROID_SERIAL'], 'TITAN2')
                self.assertIn('-Pandroid.enableAdditionalTestOutput=true', args[0])
                self.assertEqual(
                    '-Pandroid.testInstrumentationRunnerArguments.vaachakPdfCoverageCapture=true' in args[0],
                    module == 'core')
                if module == 'study':
                    self.assertIn(f'-Pandroid.testInstrumentationRunnerArguments.vaachakQaRunId={RUN}', args[0])
                    self.assertIn(f'-Pandroid.testInstrumentationRunnerArguments.vaachakQaApkSha256={HASH}', args[0])
                    self.assertIn(f'-Pandroid.testInstrumentationRunnerArguments.vaachakQaDesignSha256={DESIGN}', args[0])
    def test_reject_bad_targets(self):
        with patch.object(qa, 'run') as run:
            for module, serial in [('core', 'TITAN2'), ('study', 'emulator-5554,TITAN2'), ('other', 'emulator-5554')]:
                with self.assertRaises(ValueError):
                    qa.run_instrumentation(module, serial, RUN, HASH, DESIGN)
            with self.assertRaises(ValueError):
                qa.run_instrumentation('study', 'emulator-5554')
            run.assert_not_called()
    def test_failed_gradle_not_retried(self):
        with patch.object(qa, 'run', side_effect=qa.subprocess.CalledProcessError(1, ['gradlew'])) as run:
            with self.assertRaises(qa.subprocess.CalledProcessError):
                qa.run_instrumentation('core', 'emulator-5554')
            run.assert_called_once()
    def test_concurrent_preflight(self):
        values = ['List of devices attached\nTITAN2 device\nemulator-5554 device', 'Vaachak_Phone_API35\nOK',
                  '1', '35', '1', 'arm64-v8a', 'Physical size: 1080x2400', 'Physical density: 420', '1.0',
                  '0', 'Started users state: [0=RUNNING_UNLOCKED]', 'showing=false\nsecure=true',
                  'mWakefulness=Awake', 'package:/system/framework/framework-res.apk']
        with patch.object(qa.platform, 'machine', return_value='arm64'), patch.object(qa, 'output', side_effect=values) as output:
            adb, _ = qa.target('emulator-5554', 'phone', True)
            self.assertEqual(adb, ['adb', '-s', 'emulator-5554'])
            for call in output.call_args_list[1:]:
                self.assertEqual(call.args[0][:3], adb)
        with patch.object(qa, 'output', return_value=values[0]):
            with self.assertRaises(ValueError):
                qa.target('emulator-5554', 'phone', False)

class DesignContractTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.design = self.root / 'docs/design'
        shutil.copytree(ROOT / 'docs/design', self.design)

    def test_baseline(self):
        self.assertEqual(len(design_contract.verify(self.root)), 64)

    def test_root_alias_accepted(self):
        actual = self.root / 'real-checkout'
        shutil.copytree(self.design, actual / 'docs/design')
        alias = self.root / 'aliased-checkout'
        alias.symlink_to(actual.resolve(), target_is_directory=True)
        self.assertEqual(design_contract.verify(alias), design_contract.APPROVED_V1_SHA256)

    def test_asset_symlink_rejected_even_with_identical_bytes(self):
        asset = self.design / 'v1/index.html'
        original = self.root / 'same.html'
        asset.rename(original)
        asset.symlink_to(original.resolve())
        with self.assertRaisesRegex(ValueError, 'Approved design asset changed'):
            design_contract.verify(self.root)

    def test_design_directory_symlink_rejected(self):
        original = self.root / 'redirected-design'
        self.design.rename(original)
        self.design.symlink_to(original.resolve(), target_is_directory=True)
        with self.assertRaisesRegex(ValueError, 'Unsafe design path'):
            design_contract.verify(self.root)

    def test_contract_symlink_rejected(self):
        contract = self.design / 'contract-v1.json'
        original = self.root / 'contract-copy.json'
        contract.rename(original)
        contract.symlink_to(original.resolve())
        with self.assertRaisesRegex(ValueError, 'Unsafe design path'):
            design_contract.verify(self.root)

    def test_matrix_symlink_rejected(self):
        matrix = self.design / 'SCREEN_MATRIX.md'
        original = self.root / 'matrix-copy.md'
        matrix.rename(original)
        matrix.symlink_to(original.resolve())
        with self.assertRaisesRegex(ValueError, 'Unsafe design path'):
            design_contract.verify(self.root)

    def test_modified_prototype_rejected(self):
        path = self.design / 'v1/index.html'
        path.write_text(path.read_text() + '<!-- changed -->')
        with self.assertRaisesRegex(ValueError, 'Approved design asset changed'):
            design_contract.verify(self.root)

    def test_matrix_drift_rejected(self):
        path = self.design / 'SCREEN_MATRIX.md'
        path.write_text(path.read_text().replace('UX-S01-NAV', 'UX-S01-OTHER'))
        with self.assertRaisesRegex(ValueError, 'Screen matrix IDs'):
            design_contract.verify(self.root)

    def test_contract_rewrite_rejected(self):
        path = self.design / 'contract-v1.json'
        path.write_text(path.read_text() + '\n')
        with self.assertRaisesRegex(ValueError, 'contract fingerprint'):
            design_contract.verify(self.root)

    def test_missing_asset_rejected(self):
        (self.design / 'v1/phone-today.png').unlink()
        with self.assertRaisesRegex(ValueError, 'asset inventory'):
            design_contract.verify(self.root)

if __name__ == '__main__':
    unittest.main()
