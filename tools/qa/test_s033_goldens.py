"""Test exact three-frame routing and rejection of tampering."""
from pathlib import Path
import shutil
import tempfile
import unittest
import native_goldens as g

ROOT = Path(__file__).resolve().parents[2]


class S033Tests(unittest.TestCase):
    def test_only_three_epub_overrides(self):
        data = g.verify(ROOT)['s033_r2']
        self.assertEqual(set(data['images']), g.s033_goldens.EXPECTED)
        for profile in g.PROFILES:
            for screen in g.EPUB_SCREENS:
                name = f'{profile}/{screen}.png'
                expected = g.s033_goldens.FOLDER if name in data['images'] else g.ux02_goldens.FOLDER
                self.assertEqual(g.pre_s04_epub_reference_path(ROOT, profile, screen), ROOT / expected / name)

    def test_tamper_and_extra_file(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            for folder in (g.s033_goldens.FOLDER, g.ux02_goldens.FOLDER):
                shutil.copytree(ROOT / folder, root / folder)
            g.s033_goldens.verify(root)
            path = root / g.s033_goldens.FOLDER / sorted(g.s033_goldens.EXPECTED)[0]
            raw = path.read_bytes()
            path.write_bytes(raw + b'changed')
            with self.assertRaises(ValueError):
                g.s033_goldens.verify(root)
            path.write_bytes(raw)
            (root / g.s033_goldens.FOLDER / 'extra.png').touch()
            with self.assertRaises(ValueError):
                g.s033_goldens.verify(root)
