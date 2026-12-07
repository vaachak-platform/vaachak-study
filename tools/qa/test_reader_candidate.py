import importlib.util
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from PIL import Image

spec = importlib.util.spec_from_file_location('qa', Path(__file__).with_name('run-local.py'))
qa = importlib.util.module_from_spec(spec)
spec.loader.exec_module(qa)


class ReaderCandidateTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.output = self.root / 'study/build/outputs/connected_android_test_additional_output/phone'
        self.output.mkdir(parents=True)
        self.evidence = self.root / 'evidence'
        self.evidence.mkdir()
        self.run = 'a' * 32
        p = patch.object(qa, 'ROOT', self.root)
        p.start()
        self.addCleanup(p.stop)
        for name in qa.READER_SCREENS:
            Image.new('RGB', (1080, 2400), 'white').save(self.path(name))

    def path(self, name):
        return self.output / f'{self.run}-reader-{name}.png'

    def collect(self):
        return qa.collect_reader(self.evidence, self.run, 'phone')

    def test_complete(self):
        self.assertEqual(self.collect(), 7)
        self.assertEqual(len(list((self.evidence / 'reader-candidate').glob('*.png'))), 7)

    def test_missing(self):
        self.path('focus').unlink()
        with self.assertRaisesRegex(ValueError, 'Missing or ambiguous'):
            self.collect()

    def test_wrong_geometry(self):
        Image.new('RGB', (100, 100)).save(self.path('dark'))
        with self.assertRaisesRegex(ValueError, 'geometry'):
            self.collect()

    def test_stale(self):
        self.path('jump').rename(self.output / ('b' * 32 + '-reader-jump.png'))
        with self.assertRaisesRegex(ValueError, 'Missing or ambiguous'):
            self.collect()

    def test_duplicate(self):
        other = self.output.parent / 'other'
        other.mkdir()
        (other / self.path('light').name).write_bytes(self.path('light').read_bytes())
        with self.assertRaisesRegex(ValueError, 'Missing or ambiguous'):
            self.collect()


if __name__ == '__main__':
    unittest.main()
