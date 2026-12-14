"""S05 exact owner-approved overlay; 27 exact references; V03 retains historical reference."""
import hashlib
import json
from pathlib import Path

FOLDER = Path('docs/design/native-s05-tutor')
MANIFEST_SHA256 = 'e2422f4cb220f258d4cb4573838477579f2c98cdf7d7342dd71c41e08d00013a'
PREVIOUS = '3773d715dad2c0ed46890bcea97994b8a54c5a0119b331561021a7945892a933'
EXPECTED = frozenset(['eink/epub-bookmarks.png', 'eink/epub-contents.png', 'eink/epub-corpus-candle-second.png', 'eink/epub-corpus-candle.png', 'eink/epub-corpus-geometry-second.png', 'eink/epub-corpus-geometry.png', 'eink/epub-corpus-science-second.png', 'eink/epub-corpus-science.png', 'eink/epub-display.png', 'eink/epub-reader.png', 'eink/epub-resume.png', 'eink/epub-search.png', 'eink/reader-dark.png', 'eink/reader-eink.png', 'eink/reader-jump.png', 'eink/reader-light.png', 'eink/reader-zoom.png', 'eink/today-dark.png', 'eink/today-eink.png', 'eink/today-light.png', 'eink/tutor-dark.png', 'eink/tutor-eink.png', 'eink/tutor-light.png', 'phone/reader-jump.png', 'phone/tutor-dark.png', 'phone/tutor-eink.png', 'phone/tutor-light.png'])
RETAINED = frozenset(['phone/today-eink.png'])


def checked(path, expected):
    if path.resolve() != path or not path.is_file() or hashlib.sha256(path.read_bytes()).hexdigest() != expected:
        raise ValueError(f'S05 overlay fingerprint mismatch: {path}')


def verify(root):
    root = Path(root).resolve(strict=True)
    folder = root / FOLDER
    path = folder / 'manifest.json'
    checked(path, MANIFEST_SHA256)
    data = json.loads(path.read_text())
    if data['approval'] != 'OWNER_APPROVED' or data['previous_s04_manifest_sha256'] != PREVIOUS:
        raise ValueError('S05 overlay approval mismatch')
    if set(data['images']) != EXPECTED or data['held'] or {r['profile'] + '/' + r['screen'] for r in data['retained']} != RETAINED:
        raise ValueError('S05 overlay inventory mismatch')
    checked(root / 'docs/design/native-s04/manifest.json', PREVIOUS)
    for name, item in data['images'].items():
        if item['previous_path'] not in {f'docs/design/{base}/{name}' for base in ('native-s04', 'native-ux02-r3')}:
            raise ValueError('S05 previous reference path mismatch')
        checked(folder / name, item['sha256'])
        checked(root / item['previous_path'], item['previous_sha256'])
    for item in data['retained']:
        checked(root / item['reference'], item['reference_sha256'])
    entries = list(folder.rglob('*'))
    if any(p.is_symlink() for p in entries) or {p.relative_to(folder).as_posix() for p in entries if p.is_file()} != EXPECTED | {'manifest.json'}:
        raise ValueError('S05 overlay inventory mismatch')
    return data


def reference(root, profile, name):
    if f'{profile}/{name}' in EXPECTED:
        return Path(root) / FOLDER / profile / name
    return None
