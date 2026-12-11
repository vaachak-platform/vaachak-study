"""Owner-approved UX02 R3 reference overlay; historical chain remains mandatory."""
import hashlib
import json
from pathlib import Path

FOLDER = Path('docs/design/native-ux02-r3')
MANIFEST_SHA256 = '5fa2a02188b9719518b87acfd9107b086f500cd5d12b7a61880a7bc895a79315'


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def checked(path, expected):
    if path.resolve() != path or not path.is_file() or digest(path) != expected:
        raise ValueError(f'UX02 overlay fingerprint mismatch: {path}')


def reference(root, profile, name):
    if profile not in ('eink', 'phone') or Path(name).name != name or not name.endswith('.png'):
        raise ValueError('Invalid UX02 reference')
    return Path(root) / FOLDER / profile / name


def verify(root, profiles, design, shell, reader, epub):
    folder = Path(root).resolve(strict=True) / FOLDER
    manifest = folder / 'manifest.json'
    checked(manifest, MANIFEST_SHA256)
    data = json.loads(manifest.read_text())
    if (data['approval'], data['qualification'], data['design_sha256']) != (
            'OWNER_APPROVED', 'ARCHIVED_R3_REPLAY_ONLY', design):
        raise ValueError('UX02 overlay approval mismatch')
    if set(data['profiles']) != set(profiles):
        raise ValueError('UX02 overlay profile inventory mismatch')
    names = {n + '.png' for n in (*shell, *epub)} | {f'reader-{n}.png' for n in reader}
    expected = {f'{p}/{n}' for p in profiles for n in names}
    if len(expected) != 86 or set(data['images']) != expected:
        raise ValueError('UX02 overlay image inventory mismatch')
    for p, (size, density, bars) in profiles.items():
        if data['profiles'][p] != dict(size=list(size), density=density, system_bars=list(bars)):
            raise ValueError('UX02 overlay geometry mismatch')
    for name, item in data['images'].items():
        checked(folder / name, item['sha256'])
    entries = list(folder.rglob('*'))
    if any(p.is_symlink() for p in entries) or {p.relative_to(folder).as_posix()
            for p in entries if p.is_file()} != expected | {'manifest.json'}:
        raise ValueError('UX02 overlay inventory mismatch')
    return data
