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
        self.assertEqual(sum(len(x['images']) for x in golden.verify_historical(ROOT)['profiles'].values()), 36)

    def test_active_inventory(self):
        data = golden.verify(ROOT)
        self.assertEqual(len(golden.ALL_SCREENS), 22)
        self.assertEqual(sum(len(x['images']) for x in data['active']['profiles'].values()), 20)

    def test_epub_overlay_inventory_and_routing(self):
        data = golden.verify(ROOT)
        self.assertEqual(sum(len(p['images']) for p in data['epub']['profiles'].values()), 30)
        self.assertEqual(len(golden.EPUB_SCREENS), 14)
        for profile in golden.PROFILES:
            folder = ROOT / 'docs/design/native-s026-library/eink'
            details = folder / 'library-details-eink.png' if profile == 'eink' else golden.historical_epub_reference_path(
                ROOT, profile, 'library-details-eink')
            populated = folder / 'library-populated-light.png' if profile == 'eink' else (
                ROOT / 'docs/design/native-s032-notes' / profile / 'library-populated-light.png')
            self.assertEqual(golden.historical_reference_path(ROOT, profile, 'library-details-eink'), details)
            self.assertEqual(golden.historical_reference_path(ROOT, profile, 'library-populated-light'), populated)

    def test_library_closure_overlay_routing(self):
        data = golden.verify(ROOT)['library_closure']
        self.assertEqual(set(data['profiles']), {'eink'})
        self.assertEqual(len(data['profiles']['eink']['images']), 8)
        self.assertEqual(len(data['profiles']['eink']['supplemental']), 2)
        folder = ROOT / 'docs/design/native-s026-library/eink'
        for screen in golden.LIBRARY_CLOSURE_SCREENS:
            if screen == 'reader-details':
                self.assertEqual(golden.historical_reader_reference_path(ROOT, 'eink', 'details'), folder / 'reader-details.png')
                self.assertEqual(golden.historical_reader_reference_path(ROOT, 'phone', 'details'),
                                 ROOT / 'docs/design/native-s02-reader/phone/reader-details.png')
            else:
                self.assertEqual(golden.historical_reference_path(ROOT, 'eink', screen), folder / (screen + '.png'))
                self.assertNotEqual(golden.historical_reference_path(ROOT, 'phone', screen), folder / (screen + '.png'))
        self.assertEqual(golden.historical_reader_reference_path(ROOT, 'eink', 'jump'),
                         ROOT / 'docs/design/native-s025-reader/eink/reader-jump.png')

    def test_library_closure_tamper_fails(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            folder = root / 'docs/design/native-s026-library'
            shutil.copytree(ROOT / 'docs/design/native-s026-library', folder)
            for name in ('eink/library-light.png', 'supplemental/s026-metadata.png'):
                image = folder / name
                original = image.read_bytes()
                image.write_bytes(original + b'changed')
                with self.assertRaisesRegex(ValueError, 'Library closure overlay image changed'):
                    golden.verify_library_closure(root)
                image.write_bytes(original)
            (folder / 'manifest.json').write_text('{}')
            with self.assertRaisesRegex(ValueError, 'Library closure overlay manifest fingerprint'):
                golden.verify_library_closure(root)

    def test_epub_overlay_tamper_fails(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            folder = root / 'docs/design/native-s024-epub'
            shutil.copytree(ROOT / 'docs/design/native-s024-epub', folder)
            path = folder / 'phone/epub-reader.png'
            path.write_bytes(path.read_bytes() + b'changed')
            with self.assertRaisesRegex(ValueError, 'EPUB overlay image changed'):
                golden.verify_epub(root)

    def test_epub_overlay_manifest_tamper_fails(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            folder = root / 'docs/design/native-s024-epub'
            shutil.copytree(ROOT / 'docs/design/native-s024-epub', folder)
            (folder / 'manifest.json').write_text('{}')
            with self.assertRaisesRegex(ValueError, 'EPUB overlay manifest fingerprint'):
                golden.verify_epub(root)

    def test_active_tampering(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            for folder in ('native-v1', 'native-s02-library'):
                shutil.copytree(ROOT / 'docs/design' / folder, root / 'docs/design' / folder)
            file = root / 'docs/design/native-s02-library/phone/library-populated-light.png'
            file.write_bytes(file.read_bytes() + b'changed')
            with self.assertRaisesRegex(ValueError, 'Active native baseline image changed'):
                golden.verify(root)

    def test_tampering(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            dest = root / 'docs/design/native-v1'
            shutil.copytree(ROOT / 'docs/design/native-v1', dest)
            file = dest / 'phone/today-light.png'
            raw = file.read_bytes()
            file.write_bytes(raw + b'changed')
            with self.assertRaisesRegex(ValueError, 'image changed'):
                golden.verify_historical(root)
            file.write_bytes(raw)
            (dest / 'manifest.json').write_text('{}')
            with self.assertRaisesRegex(ValueError, 'manifest fingerprint'):
                golden.verify_historical(root)

    def test_missing_or_redirected_reference(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            dest = root / 'docs/design/native-v1'
            shutil.copytree(ROOT / 'docs/design/native-v1', dest)
            file = dest / 'phone/today-light.png'
            file.unlink()
            with self.assertRaises(ValueError):
                golden.verify_historical(root)
            file.symlink_to(ROOT / 'docs/design/native-v1/phone/today-light.png')
            with self.assertRaises(ValueError):
                golden.verify_historical(root)


class S032OverlayTests(unittest.TestCase):
    def test_scope_and_routing(self):
        data = golden.verify(ROOT)['s032_notes']
        for profile, expected in (('eink', 3), ('phone', 11)):
            self.assertEqual(len(data['profiles'][profile]['images']), expected)
            for screen in golden.ALL_SCREENS:
                actual = golden.historical_reference_path(ROOT, profile, screen)
                self.assertEqual('native-s032-notes' in actual.parts,
                                 screen + '.png' in golden.s032_goldens.IMAGES[profile])
            for screen in golden.READER_SCREENS:
                actual = golden.historical_reader_reference_path(ROOT, profile, screen)
                self.assertEqual('native-s032-notes' in actual.parts, (profile, screen) == ('phone', 'jump'))

    def test_overlay_tamper_and_extra_file_fail(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            folder = root / golden.s032_goldens.FOLDER
            shutil.copytree(ROOT / golden.s032_goldens.FOLDER, folder)
            verify = lambda: golden.s032_goldens.verify(root, golden.PROFILES, golden.APPROVED_V1_SHA256)
            image = folder / 'eink/notes-light.png'
            original = image.read_bytes()
            image.write_bytes(original + b'changed')
            with self.assertRaisesRegex(ValueError, 'S03.2 overlay fingerprint mismatch'):
                verify()
            image.write_bytes(original)
            (folder / 'extra.png').write_bytes(original)
            with self.assertRaisesRegex(ValueError, 'inventory mismatch'):
                verify()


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
            evidence.mkdir()
            for screen in golden.ALL_SCREENS:
                shutil.copy2(golden.reference_path(ROOT, profile, screen), evidence / (screen + '.png'))
            result = golden.compare(ROOT, evidence, profile)
            self.assertEqual(result['status'], 'PASS')
            self.assertEqual(len(result['screens']), 22)
            with self.assertRaisesRegex(ValueError, 'fresh evidence'):
                golden.compare(ROOT, evidence, profile)

    def test_populated_regression_blocks_pass(self):
        evidence = self.root / 'populated'
        evidence.mkdir()
        for screen in golden.ALL_SCREENS:
            shutil.copy2(golden.reference_path(ROOT, 'eink', screen), evidence / (screen + '.png'))
        path = evidence / 'library-populated-light.png'
        with self.Image.open(path) as image:
            image = image.convert('RGB')
            pixel = image.getpixel((100, 100))
            image.putpixel((100, 100), tuple(255 - value for value in pixel))
            image.save(path)
        result = golden.compare(ROOT, evidence, 'eink')
        self.assertEqual(result['status'], 'FAIL')
        self.assertEqual(result['screens']['library-populated-light']['changed_pixels'], 1)

    def test_shell_only_scope(self):
        evidence = self.root / 'shell'
        evidence.mkdir()
        for screen in golden.SCREENS:
            shutil.copy2(golden.reference_path(ROOT, 'eink', screen), evidence / (screen + '.png'))
        result = golden.compare(ROOT, evidence, 'eink', include_library=False)
        self.assertEqual(result['status'], 'PASS')
        self.assertEqual(result['scope'], 'shell only')
        self.assertEqual(len(result['screens']), 18)

    def test_missing_screen_report(self):
        evidence = self.root / 'missing'
        evidence.mkdir()
        with self.assertRaises(ValueError):
            golden.compare(ROOT, evidence, 'phone')
        self.assertEqual(json.loads((evidence / 'visual-comparison.json').read_text())['status'], 'FAIL')


class ReaderBaselineTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)

    def evidence(self, profile):
        evidence = self.root / profile
        folder = evidence / 'reader-candidate'
        folder.mkdir(parents=True)
        for screen in golden.READER_SCREENS:
            shutil.copy2(golden.reader_reference_path(ROOT, profile, screen), folder / f'reader-{screen}.png')
        return evidence

    def test_integrated_reader_overlay_routing(self):
        data = golden.verify(ROOT)
        self.assertEqual(set(data['integrated_reader']['profiles']), {'eink'})
        for profile in golden.PROFILES:
            for screen in golden.READER_SCREENS:
                folder = 'native-s025-reader' if (profile, screen) == ('eink', 'jump') else 'native-s02-reader'
                if (profile, screen) == ('phone', 'jump'):
                    folder = 'native-s032-notes'
                if (profile, screen) == ('eink', 'details'):
                    folder = 'native-s026-library'
                self.assertEqual(golden.historical_reader_reference_path(ROOT, profile, screen),
                                 ROOT / 'docs/design' / folder / profile / f'reader-{screen}.png')

    def test_integrated_reader_overlay_tamper_fails(self):
        folder = self.root / 'docs/design/native-s025-reader'
        shutil.copytree(ROOT / 'docs/design/native-s025-reader', folder)
        image = folder / 'eink/reader-jump.png'
        original = image.read_bytes()
        image.write_bytes(original + b'changed')
        with self.assertRaisesRegex(ValueError, 'Integrated reader overlay image changed'):
            golden.verify_integrated_reader(self.root)
        image.write_bytes(original)
        (folder / 'manifest.json').write_text('{}')
        with self.assertRaisesRegex(ValueError, 'Integrated reader overlay manifest fingerprint'):
            golden.verify_integrated_reader(self.root)

    def test_reader_inventory_and_exact_reference_replay(self):
        data = golden.verify(ROOT)
        self.assertEqual(sum(len(p['images']) for p in data['reader']['profiles'].values()), 14)
        for profile in golden.PROFILES:
            evidence = self.evidence(profile)
            result = golden.compare_reader(ROOT, evidence, profile, data)
            self.assertEqual(result['status'], 'PASS')
            self.assertEqual(len(result['screens']), 7)
            with self.assertRaisesRegex(ValueError, 'fresh evidence'):
                golden.compare_reader(ROOT, evidence, profile)

    def test_one_reader_pixel_fails(self):
        evidence = self.evidence('phone')
        path = evidence / 'reader-candidate/reader-jump.png'
        Image, _ = golden.require_pillow()
        with Image.open(path) as source:
            image = source.convert('RGB')
        pixel = image.getpixel((100, 100))
        image.putpixel((100, 100), tuple(255 - v for v in pixel))
        image.save(path)
        image.close()
        result = golden.compare_reader(ROOT, evidence, 'phone')
        self.assertEqual(result['status'], 'FAIL')
        self.assertEqual(result['screens']['jump']['changed_pixels'], 1)
        self.assertTrue((evidence / 'reader-visual-diffs/reader-jump.png').is_file())

    def test_missing_or_extra_reader_evidence_fails(self):
        evidence = self.evidence('eink')
        path = evidence / 'reader-candidate/reader-jump.png'
        path.unlink()
        with self.assertRaisesRegex(ValueError, 'inventory mismatch'):
            golden.compare_reader(ROOT, evidence, 'eink')
        self.assertEqual(json.loads((evidence / 'reader-visual-comparison.json').read_text())['status'], 'FAIL')

    def test_reader_reference_tamper_fails(self):
        folder = self.root / 'docs/design/native-s02-reader'
        shutil.copytree(ROOT / 'docs/design/native-s02-reader', folder)
        file = folder / 'phone/reader-jump.png'
        file.write_bytes(file.read_bytes() + b'changed')
        with self.assertRaisesRegex(ValueError, 'Reader baseline image changed'):
            golden.verify_reader(self.root)

    def test_reader_manifest_tamper_fails(self):
        folder = self.root / 'docs/design/native-s02-reader'
        shutil.copytree(ROOT / 'docs/design/native-s02-reader', folder)
        (folder / 'manifest.json').write_text('{}')
        with self.assertRaisesRegex(ValueError, 'manifest fingerprint'):
            golden.verify_reader(self.root)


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


class S05OverlayTests(unittest.TestCase):
    def test_s05_all_routes(self):
        data = golden.verify(ROOT)['s05']
        self.assertEqual(len(data['images']), 27)
        self.assertEqual(len(data['held']), 0)
        self.assertEqual(len(data['retained']), 1)
        seen = set()
        for profile in golden.PROFILES:
            for screens, current, previous, prefix in (
                (golden.ALL_SCREENS, golden.reference_path, golden.pre_s05_reference_path, ''),
                (golden.READER_SCREENS, golden.reader_reference_path, golden.pre_s05_reader_reference_path, 'reader-'),
                (golden.EPUB_SCREENS, golden.epub_reference_path, golden.pre_s05_epub_reference_path, ''),
            ):
                for screen in screens:
                    name = f'{profile}/{prefix}{screen}.png'
                    old = previous(ROOT, profile, screen)
                    item = data['images'].get(name)
                    expected = ROOT / golden.s05_goldens.FOLDER / name if item else old
                    self.assertEqual(current(ROOT, profile, screen), expected)
                    if item:
                        seen.add(name)
                        self.assertEqual(old, ROOT / item['previous_path'])
                    for held in data['retained']:
                        if name == held['profile'] + '/' + held['screen']:
                            self.assertEqual(old, ROOT / held['reference'])
        self.assertEqual(seen, set(data['images']))

    def test_s05_tamper_and_extra_rejected(self):
        data = golden.s05_goldens.verify(ROOT)
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp).resolve()
            for rel in (golden.s05_goldens.FOLDER, Path('docs/design/native-s04'),
                        Path('docs/design/native-ux02-r3')):
                shutil.copytree(ROOT / rel, root / rel)
            for row in data['retained']:
                rel = Path(row['reference'])
                if not (root / rel).exists():
                    (root / rel).parent.mkdir(parents=True, exist_ok=True)
                    shutil.copy2(ROOT / rel, root / rel)
            golden.s05_goldens.verify(root)
            folder = root / golden.s05_goldens.FOLDER
            target = folder / sorted(data['images'])[0]
            raw = target.read_bytes()
            target.write_bytes(raw + b'changed')
            with self.assertRaises(ValueError):
                golden.s05_goldens.verify(root)
            target.write_bytes(raw)
            (folder / 'extra.png').touch()
            with self.assertRaises(ValueError):
                golden.s05_goldens.verify(root)
            (folder / 'extra.png').unlink()
            (folder / 'manifest.json').write_text('{}')
            with self.assertRaises(ValueError):
                golden.s05_goldens.verify(root)


if __name__ == '__main__':
    unittest.main()
