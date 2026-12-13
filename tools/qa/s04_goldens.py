"""S04 owner-approved, exact-pixel overlay; previous references remain immutable."""
import hashlib
import json
from pathlib import Path

FOLDER = Path('docs/design/native-s04')
MANIFEST_SHA256 = '3773d715dad2c0ed46890bcea97994b8a54c5a0119b331561021a7945892a933'
EXPECTED = {'eink/epub-bookmarks.png', 'eink/epub-contents.png', 'eink/epub-corpus-candle-second.png', 'eink/epub-corpus-candle.png', 'eink/epub-corpus-geometry-second.png', 'eink/epub-corpus-geometry.png', 'eink/epub-corpus-science-second.png', 'eink/epub-corpus-science.png', 'eink/epub-display.png', 'eink/epub-reader.png', 'eink/epub-resume.png', 'eink/epub-search.png', 'eink/library-details-eink.png', 'eink/practice-dark.png', 'eink/practice-eink.png', 'eink/practice-light.png', 'eink/reader-dark.png', 'eink/reader-details.png', 'eink/reader-eink.png', 'eink/reader-jump.png', 'eink/reader-light.png', 'eink/reader-zoom.png', 'eink/today-dark.png', 'eink/today-eink.png', 'eink/today-light.png', 'phone/epub-bookmarks.png', 'phone/epub-contents.png', 'phone/epub-corpus-candle-second.png', 'phone/epub-corpus-candle.png', 'phone/epub-corpus-geometry-second.png', 'phone/epub-corpus-geometry.png', 'phone/epub-corpus-science-second.png', 'phone/epub-corpus-science.png', 'phone/epub-display.png', 'phone/epub-reader.png', 'phone/epub-resume.png', 'phone/epub-search.png', 'phone/library-details-eink.png', 'phone/practice-dark.png', 'phone/practice-eink.png', 'phone/practice-light.png', 'phone/reader-details.png', 'phone/today-dark.png', 'phone/today-eink.png', 'phone/today-light.png'}
PREVIOUS = 'df6c9479316b6e4213e67ae376ba073182eca89b92a532551266b73459c6b3ca'
UX02 = '5fa2a02188b9719518b87acfd9107b086f500cd5d12b7a61880a7bc895a79315'
HEAD = 'aaa0b02e12f8c749fa9e85cf340e12adae15bba3'


def checked(path, expected):
    if path.resolve() != path or not path.is_file() or hashlib.sha256(path.read_bytes()).hexdigest() != expected:
        raise ValueError(f'S04 overlay fingerprint mismatch: {path}')


def verify(root):
    root = Path(root).resolve(strict=True)
    folder = root / FOLDER
    path = folder / 'manifest.json'
    checked(path, MANIFEST_SHA256)
    data = json.loads(path.read_text())
    if (data['approval'], data['qualified_head'], data['previous_s033_manifest_sha256'],
            data['previous_ux02_manifest_sha256']) != ('OWNER_APPROVED', HEAD, PREVIOUS, UX02):
        raise ValueError('S04 overlay approval mismatch')
    if set(data['images']) != EXPECTED:
        raise ValueError('S04 overlay inventory mismatch')
    checked(root / 'docs/design/native-s033-r2/manifest.json', PREVIOUS)
    checked(root / 'docs/design/native-ux02-r3/manifest.json', UX02)
    for name, item in data['images'].items():
        if item['previous_path'] not in {f'docs/design/{base}/{name}' for base in ('native-s033-r2', 'native-ux02-r3')}:
            raise ValueError('S04 overlay previous path mismatch')
        checked(folder / name, item['sha256'])
        checked(root / item['previous_path'], item['previous_sha256'])
    entries = list(folder.rglob('*'))
    if any(p.is_symlink() for p in entries) or {p.relative_to(folder).as_posix() for p in entries if p.is_file()} != EXPECTED | {'manifest.json'}:
        raise ValueError('S04 overlay inventory mismatch')
    return data


def reference(root, profile, name):
    if f'{profile}/{name}' in EXPECTED:
        return Path(root) / FOLDER / profile / name
    return None
