"""Review only intentional S02.2 UI changes; never replace S01 goldens."""
import json
from pathlib import Path
import shutil
import native_goldens

CHANGED = {f'{screen}-{theme}' for screen in ('library', 'today') for theme in ('light', 'dark', 'eink')}
EXTRA = ('library-populated-light', 'library-populated-dark', 'library-populated-eink', 'library-details-eink')


def review_candidate(root, evidence, profile, run_id, visual):
    root, evidence = Path(root), Path(evidence)
    screens = visual['screens']
    expected = set(native_goldens.SCREENS)
    if set(screens) != expected:
        raise ValueError('Incomplete native comparison')
    unexpected = sorted(name for name in expected - CHANGED if screens[name]['status'] != 'PASS')
    if unexpected:
        raise ValueError(f'Unapproved visual regression: {unexpected}')
    size, _, _ = native_goldens.PROFILES[profile]
    directory = root / 'study/build/outputs/connected_android_test_additional_output'
    for name in EXTRA:
        matches = list(directory.rglob(f'{run_id}-{name}.png'))
        if len(matches) != 1:
            raise ValueError(f'Missing or ambiguous candidate frame: {name}')
        with native_goldens.read_rgb(matches[0], size):
            pass
        shutil.copy2(matches[0], evidence / f'{name}.png')
    result = {'status': 'REVIEW_REQUIRED', 'profile': profile,
              'unchanged_exact': sorted(expected - CHANGED),
              'changed_scope': sorted(CHANGED), 'additional_candidate_frames': list(EXTRA),
              'native_reference_modified': False}
    (evidence / 'library-candidate-review.json').write_text(json.dumps(result, indent=2) + '\n')
    return result
