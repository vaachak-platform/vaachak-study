"""UX02 routing and tamper regression tests; old routing tests remain separate."""
from pathlib import Path
import shutil
import tempfile
import unittest
import native_goldens as g

ROOT = Path(__file__).resolve().parents[2]


class UX02Tests(unittest.TestCase):
    def test_active_routing(self):
        data = g.verify(ROOT)['ux02_r3']
        self.assertEqual(len(data['images']), 86)
        for p in g.PROFILES:
            for screens, resolve, prefix in ((g.ALL_SCREENS, g.pre_s04_reference_path, ''),
                                               (g.READER_SCREENS, g.pre_s04_reader_reference_path, 'reader-'),
                                               (g.EPUB_SCREENS, g.pre_s04_epub_reference_path, '')):
                for s in screens:
                    name = prefix + s + '.png'
                    override = g.s033_goldens.reference(ROOT, p, name)
                    self.assertEqual(resolve(ROOT, p, s), override or ROOT / g.ux02_goldens.FOLDER / p / name)
                    self.assertIn(f'{p}/{name}', data['images'])

    def test_tamper_and_extra_file(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            folder = root / g.ux02_goldens.FOLDER
            shutil.copytree(ROOT / g.ux02_goldens.FOLDER, folder)
            def verify():
                return g.ux02_goldens.verify(root, g.PROFILES, g.APPROVED_V1_SHA256,
                                             g.ALL_SCREENS, g.READER_SCREENS, g.EPUB_SCREENS)
            verify()
            image = folder / 'eink/today-light.png'
            raw = image.read_bytes()
            image.write_bytes(raw + b'changed')
            with self.assertRaisesRegex(ValueError, 'fingerprint mismatch'):
                verify()
            image.write_bytes(raw)
            (folder / 'extra.png').touch()
            with self.assertRaisesRegex(ValueError, 'inventory mismatch'):
                verify()
            (folder / 'extra.png').unlink()
            (folder / 'manifest.json').write_text('{}')
            with self.assertRaisesRegex(ValueError, 'fingerprint mismatch'):
                verify()
