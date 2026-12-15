"""Validate active S04 routing, strict references, and tamper rejection."""
from pathlib import Path
import shutil
import tempfile
import unittest
import native_goldens as g

ROOT = Path(__file__).resolve().parents[2]


class S04Tests(unittest.TestCase):
    def test_exact_routing(self):
        data = g.verify(ROOT)['s04']
        self.assertEqual(len(data['images']), 45)
        for profile in g.PROFILES:
            for screens, current, previous, prefix in (
                (g.ALL_SCREENS, g.pre_s05_reference_path, g.pre_s04_reference_path, ''),
                (g.READER_SCREENS, g.pre_s05_reader_reference_path, g.pre_s04_reader_reference_path, 'reader-'),
                (g.EPUB_SCREENS, g.pre_s05_epub_reference_path, g.pre_s04_epub_reference_path, ''),
            ):
                for screen in screens:
                    name = f'{profile}/{prefix}{screen}.png'
                    expected = ROOT / g.s04_goldens.FOLDER / name if name in data['images'] else previous(ROOT, profile, screen)
                    self.assertEqual(current(ROOT, profile, screen), expected)

    def test_tamper_and_extra_file(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp).resolve()
            for folder in (g.s04_goldens.FOLDER, g.s033_goldens.FOLDER, g.ux02_goldens.FOLDER):
                shutil.copytree(ROOT / folder, root / folder)
            g.s04_goldens.verify(root)
            path = root / g.s04_goldens.FOLDER / sorted(g.s04_goldens.EXPECTED)[0]
            raw = path.read_bytes()
            path.write_bytes(raw + b'changed')
            with self.assertRaises(ValueError):
                g.s04_goldens.verify(root)
            path.write_bytes(raw)
            (root / g.s04_goldens.FOLDER / 'extra.png').touch()
            with self.assertRaises(ValueError):
                g.s04_goldens.verify(root)
            (root / g.s04_goldens.FOLDER / 'extra.png').unlink()
            (root / g.s04_goldens.FOLDER / 'manifest.json').write_text('{}')
            with self.assertRaises(ValueError):
                g.s04_goldens.verify(root)
