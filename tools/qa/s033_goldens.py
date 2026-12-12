"""Exact owner-approved R2 overlay; prior UX02 images and strict comparator remain unchanged."""
import hashlib
import json
from pathlib import Path

FOLDER = Path('docs/design/native-s033-r2')
MANIFEST_SHA256 = 'df6c9479316b6e4213e67ae376ba073182eca89b92a532551266b73459c6b3ca'
EXPECTED = {'phone/epub-corpus-candle-second.png', 'eink/epub-corpus-candle-second.png', 'eink/epub-corpus-candle.png'}
PREVIOUS = '5fa2a02188b9719518b87acfd9107b086f500cd5d12b7a61880a7bc895a79315'


def checked(path, expected):
    if path.resolve() != path or not path.is_file() or hashlib.sha256(path.read_bytes()).hexdigest() != expected:
        raise ValueError(f'S03.3 overlay fingerprint mismatch: {path}')


def verify(root):
    root = Path(root).resolve(strict=True)
    folder = root / FOLDER
    path = folder / 'manifest.json'
    checked(path, MANIFEST_SHA256)
    data = json.loads(path.read_text())
    if data['approval'] != 'OWNER_APPROVED' or data['previous_manifest_sha256'] != PREVIOUS:
        raise ValueError('S03.3 overlay approval mismatch')
    if set(data['images']) != EXPECTED:
        raise ValueError('S03.3 overlay inventory mismatch')
    for name, item in data['images'].items():
        checked(folder / name, item['sha256'])
        checked(root / 'docs/design/native-ux02-r3' / name, item['previous_sha256'])
    entries = list(folder.rglob('*'))
    if any(p.is_symlink() for p in entries) or {p.relative_to(folder).as_posix() for p in entries if p.is_file()} != EXPECTED | {'manifest.json'}:
        raise ValueError('S03.3 overlay inventory mismatch')
    return data


def reference(root, profile, name):
    if f'{profile}/{name}' in EXPECTED:
        return Path(root) / FOLDER / profile / name
    return None
