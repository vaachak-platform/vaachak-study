#!/usr/bin/env python3
import importlib.util
import json
from pathlib import Path
import shutil
import sys
import tempfile
import unittest

sys.dont_write_bytecode = True
import native_goldens as golden

ROOT = Path(__file__).resolve().parents[2]


class BaselineTests(unittest.TestCase):
    def test_approved_inventory(self):
        self.assertEqual(sum(len(x['images']) for x in golden.verify(ROOT)['profiles'].values()), 36)

    def test_tampering(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            dest = root / 'docs/design/native-v1'
            shutil.copytree(ROOT / 'docs/design/native-v1', dest)
            file = dest / 'phone/today-light.png'
            raw = file.read_bytes()
            file.write_bytes(raw + b'changed')
            with self.assertRaisesRegex(ValueError, 'image changed'):
                golden.verify(root)
            file.write_bytes(raw)
            (dest / 'manifest.json').write_text('{}')
            with self.assertRaisesRegex(ValueError, 'manifest fingerprint'):
                golden.verify(root)

    def test_missing_or_redirected_reference(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            dest = root / 'docs/design/native-v1'
            shutil.copytree(ROOT / 'docs/design/native-v1', dest)
            file = dest / 'phone/today-light.png'
            file.unlink()
            with self.assertRaises(ValueError):
                golden.verify(root)
            file.symlink_to(ROOT / 'docs/design/native-v1/phone/today-light.png')
            with self.assertRaises(ValueError):
                golden.verify(root)


class PixelTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.Image, _ = golden.require_pillow()
        self.a = self.root / 'a.png'
        self.b = self.root / 'b.png'
        self.diff = self.root / 'diff.png'
        self.size = (100, 100)
        self.bars = (5, 5)
        with self.Image.new('RGB', self.size, 'white') as image:
            image.save(self.a)
            image.save(self.b)

    def change(self, xy):
        with self.Image.open(self.b) as image:
            image.load()
            image.putpixel(xy, (0, 0, 0))
            image.save(self.b)

    def compare(self):
        return golden.compare_image(self.a, self.b, self.size, self.bars, self.diff)

    def test_identical(self):
        self.assertEqual(self.compare()['changed_pixels'], 0)
        self.assertFalse(self.diff.exists())

    def test_system_bars_only(self):
        self.change((0, 4))
        self.change((99, 95))
        self.assertEqual(self.compare()['status'], 'PASS')

    def test_one_app_pixel_fails(self):
        self.change((0, 5))
        self.change((99, 94))
        result = self.compare()
        self.assertEqual((result['status'], result['changed_pixels'], result['max_channel_delta']), ('FAIL', 2, 255))
        self.assertTrue(self.diff.is_file())

    def test_missing_and_wrong_geometry(self):
        self.b.unlink()
        with self.assertRaises(ValueError):
            self.compare()
        with self.Image.new('RGB', (50, 50)) as image:
            image.save(self.b)
        with self.assertRaises(ValueError):
            self.compare()

    def test_all_real_references(self):
        for profile in golden.PROFILES:
            evidence = self.root / profile
            shutil.copytree(ROOT / 'docs/design/native-v1' / profile, evidence)
            result = golden.compare(ROOT, evidence, profile)
            self.assertEqual(result['status'], 'PASS')
            self.assertEqual(len(result['screens']), 18)
            with self.assertRaisesRegex(ValueError, 'fresh evidence'):
                golden.compare(ROOT, evidence, profile)

    def test_missing_screen_report(self):
        evidence = self.root / 'missing'
        evidence.mkdir()
        with self.assertRaises(ValueError):
            golden.compare(ROOT, evidence, 'phone')
        self.assertEqual(json.loads((evidence / 'visual-comparison.json').read_text())['status'], 'FAIL')


class MeasurementTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        spec = importlib.util.spec_from_file_location('perf', ROOT / 'tools/qa/measure-local.py')
        cls.perf = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(cls.perf)

    def test_timing(self):
        raw = f'Status: ok\nLaunchState: COLD\nActivity: {self.perf.COMPONENT}\nTotalTime: 321\nWaitTime: 333\n'
        self.assertEqual(self.perf.parse_start(raw)['total_ms'], 321)
        self.assertEqual(self.perf.summarize([{'total_ms': 5}, {'total_ms': 10}])['median_ms'], 7.5)
        with self.assertRaises(ValueError):
            self.perf.parse_start(raw.replace('Status: ok', 'Status: timeout'))

    def test_memory_and_frames(self):
        self.assertEqual(self.perf.parse_memory('TOTAL PSS: 123456 TOTAL RSS: 222'), 123456)
        self.assertEqual(self.perf.parse_frames('Total frames rendered: 10\nJanky frames: 2 (20%)')['janky_frames'], 2)
        for raw in ('', 'Total frames rendered: 0\nJanky frames: 0'):
            with self.assertRaises(ValueError):
                self.perf.parse_frames(raw)


if __name__ == '__main__':
    unittest.main()
