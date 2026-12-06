import json
import tempfile
import unittest
from pathlib import Path
from PIL import Image
import library_candidate as candidate
import native_goldens


class CandidateTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.evidence = self.root / 'evidence'
        self.evidence.mkdir()
        self.out = self.root / 'study/build/outputs/connected_android_test_additional_output'
        self.out.mkdir(parents=True)
        self.run_id = 'a' * 32
        self.visual = {'screens': {name: {'status': 'FAIL' if name in candidate.CHANGED else 'PASS'}
                                   for name in native_goldens.SCREENS}}
        size = native_goldens.PROFILES['eink'][0]
        for name in candidate.EXTRA:
            Image.new('RGB', size, 'white').save(self.out / f'{self.run_id}-{name}.png')

    def test_candidate_never_passes_golden_gate(self):
        result = candidate.review_candidate(self.root, self.evidence, 'eink', self.run_id, self.visual)
        self.assertEqual(result['status'], 'REVIEW_REQUIRED')
        self.assertEqual(len(result['unchanged_exact']), 12)
        self.assertEqual(len(result['changed_scope']), 6)
        self.assertFalse(result['native_reference_modified'])
        self.assertEqual(json.loads((self.evidence / 'library-candidate-review.json').read_text()), result)
        self.assertTrue(all((self.evidence / f'{name}.png').exists() for name in candidate.EXTRA))

    def test_unapproved_regression_is_blocking(self):
        self.visual['screens']['notes-eink']['status'] = 'FAIL'
        with self.assertRaisesRegex(ValueError, 'Unapproved visual regression'):
            candidate.review_candidate(self.root, self.evidence, 'eink', self.run_id, self.visual)

    def test_missing_extra_capture_is_blocking(self):
        (self.out / f'{self.run_id}-{candidate.EXTRA[0]}.png').unlink()
        with self.assertRaisesRegex(ValueError, 'Missing or ambiguous'):
            candidate.review_candidate(self.root, self.evidence, 'eink', self.run_id, self.visual)

    def test_wrong_geometry_is_blocking(self):
        Image.new('RGB', (10, 10), 'white').save(self.out / f'{self.run_id}-{candidate.EXTRA[0]}.png')
        with self.assertRaisesRegex(ValueError, 'Unexpected PNG geometry'):
            candidate.review_candidate(self.root, self.evidence, 'eink', self.run_id, self.visual)


if __name__ == '__main__':
    unittest.main()
