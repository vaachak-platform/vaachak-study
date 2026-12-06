"""Pure R9 diagnostic policy and accessibility-tree helpers (no device operations)."""
import re
import statistics
from xml.etree import ElementTree as ET

APP = 'org.vaachak.reader.study.debug'
# Engineering investigation budgets, not production SLOs. Based on a single five-sample R8.1 run.
BUDGETS = {'cold_median_ms': 1800, 'cold_max_ms': 2500,
           'hot_median_ms': 250, 'hot_max_ms': 750, 'pss_kib': 120 * 1024}
SCREENS = {'Library': 'No documents yet', 'Notes': 'No notes yet',
           'Tutor': 'No lessons yet', 'Practice': 'No reviews yet',
           'Settings': 'Manage local profiles and device appearance.',
           'Today': 'Your next study session'}


def startup_budgets(cold, hot, pss):
    def samples(items, expected):
        if len(items) != 5 or any(x['launch_state'] != expected or
                                  type(x['total_ms']) is not int or x['total_ms'] <= 0 for x in items):
            raise ValueError(f'Expected five positive {expected} launch samples')
        return [x['total_ms'] for x in items]
    a, b = samples(cold, 'COLD'), samples(hot, 'HOT')
    if type(pss) is not int or pss <= 0:
        raise ValueError('Invalid PSS')
    observed = {'cold_median_ms': statistics.median(a), 'cold_max_ms': max(a),
                'hot_median_ms': statistics.median(b), 'hot_max_ms': max(b), 'pss_kib': pss}
    checks = {k: {'observed': v, 'budget': BUDGETS[k], 'status': 'PASS' if v <= BUDGETS[k] else 'FAIL'}
              for k, v in observed.items()}
    return {'status': 'PASS' if all(x['status'] == 'PASS' for x in checks.values()) else 'FAIL',
            'scope': 'provisional debug AVD investigation budgets, not release SLOs', 'checks': checks}


def frame_counts(raw):
    def count(pattern):
        values = re.findall(pattern, raw, re.M)
        if len(values) != 1:
            raise ValueError('Expected one process graphics summary')
        return int(values[0])
    frames, jank = count(r'^Total frames rendered:\s*(\d+)'), count(r'^Janky frames:\s*(\d+)')
    if jank > frames:
        raise ValueError('Invalid frame counts')
    return frames, jank


def frame_delta(before, after):
    stamps = [re.findall(r'^Stats since:\s*(\d+)ns', raw, re.M) for raw in (before, after)]
    if len(stamps[0]) != 1 or stamps[0] != stamps[1]:
        raise ValueError('Graphics statistics epoch changed')
    a, b = frame_counts(before), frame_counts(after)
    frames, jank = b[0] - a[0], b[1] - a[1]
    if frames <= 0 or not 0 <= jank <= frames:
        raise ValueError('Invalid frame-counter delta; process or counters changed')
    return {'frames': frames, 'janky_frames': jank, 'jank_percent': 100 * jank / frames,
            'status': 'REVIEW_REQUIRED' if frames >= 100 else 'INSUFFICIENT_SAMPLE',
            'minimum_diagnostic_frames': 100, 'release_performance': 'NOT_QUALIFIED'}


def nodes(raw):
    tree = ET.fromstring(raw)
    if tree.tag != 'hierarchy' or not any(n.get('package') == APP for n in tree.iter('node')):
        raise ValueError('Study accessibility hierarchy unavailable')
    return tree


def labels(node):
    # Compose may merge a title and subtitle into a single accessibility label.
    return {p.strip() for key in ('text', 'content-desc')
            for p in re.split(r'\n|, ', node.get(key, '')) if p.strip()}


def bounds(node, size):
    match = re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', node.get('bounds', ''))
    if not match:
        raise ValueError('Invalid accessibility bounds')
    l, t, r, b = map(int, match.groups())
    if not (0 <= l < r <= size[0] and 0 <= t < b <= size[1]):
        raise ValueError('Accessibility node outside viewport')
    return l, t, r, b


def action(tree, label, size, min_px=84):
    parents = {child: parent for parent in tree.iter() for child in parent}
    candidates = set()
    for node in tree.iter('node'):
        if node.get('package') != APP or label not in labels(node):
            continue
        while node.tag == 'node' and node.get('package') == APP:
            if node.get('clickable') == 'true' and node.get('enabled') == 'true':
                candidates.add(node)
                break
            node = parents[node]
    if len(candidates) != 1:
        raise ValueError(f'Expected one enabled clickable Study control: {label}; found {len(candidates)}')
    l, t, r, b = bounds(candidates.pop(), size)
    if min(r - l, b - t) < min_px - 2:
        raise ValueError(f'Control smaller than 48dp: {label}')
    return (l + r) // 2, (t + b) // 2


def has_label(tree, label, size):
    for node in tree.iter('node'):
        if node.get('package') == APP and label in labels(node):
            try:
                bounds(node, size)
                return True
            except ValueError:
                pass
    return False


def selected_navigation(tree, label, size, min_px=84):
    """Validate the current tab without requiring an accessibility click action."""
    parents = {child: parent for parent in tree.iter() for child in parent}
    candidates = set()
    for node in tree.iter('node'):
        if node.get('package') != APP or label not in labels(node):
            continue
        while node.tag == 'node' and node.get('package') == APP:
            if node.get('selected') == 'true':
                candidates.add(node)
                break
            node = parents[node]
    if len(candidates) != 1:
        raise ValueError(f'Expected one selected Study navigation control: {label}; found {len(candidates)}')
    selected = candidates.pop()
    if selected.get('enabled') != 'true' or selected.get('focusable') != 'true':
        raise ValueError(f'Selected navigation control not enabled and focusable: {label}')
    l, t, r, b = bounds(selected, size)
    if min(r - l, b - t) < min_px - 2:
        raise ValueError(f'Control smaller than 48dp: {label}')
    return (l + r) // 2, (t + b) // 2


def check_navigation(tree, size, wide):
    # adaptive_case begins on Today. Compose exposes selected tabs as
    # focusable/selected but may omit the accessibility click action.
    centers = [selected_navigation(tree, 'Today', size)]
    centers += [action(tree, label, size) for label in ('Library', 'Notes', 'Tutor', 'Practice')]
    primary = [p[1 if wide else 0] for p in centers]
    cross = [p[0 if wide else 1] for p in centers]
    if primary != sorted(set(primary)) or max(cross) - min(cross) > 84:
        raise ValueError('Navigation controls do not form the expected rail or bottom row')
    action(tree, 'Settings', size)
    action(tree, 'Switch profile', size)
