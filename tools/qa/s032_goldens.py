"""Pinned owner-approved S03.2 neutral Notes and phone reference overlay."""
import hashlib
import json
from pathlib import Path

MANIFEST_SHA256 = 'ea6e167aa5e10088fd1de06e8815c0ca8301c1f9232985c36352035ab1026af4'
FOLDER = Path('docs/design/native-s032-notes')
NOTES = frozenset(f'notes-{theme}.png' for theme in ('light', 'dark', 'eink'))
IMAGES = {'eink': NOTES, 'phone': NOTES | frozenset(
    f'{screen}-{theme}.png' for screen in ('library', 'library-populated')
    for theme in ('light', 'dark', 'eink')) | {'today-eink.png', 'reader-jump.png'}}


def reference(root, profile, name):
    if name in IMAGES[profile]:
        return Path(root) / FOLDER / profile / name
    return None


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def checked(path, fingerprint):
    if path.resolve() != path or not path.is_file() or digest(path) != fingerprint:
        raise ValueError(f'S03.2 overlay fingerprint mismatch: {path.name}')


def verify(root, profiles, design_sha256):
    folder = Path(root).resolve(strict=True) / FOLDER
    manifest = folder / 'manifest.json'
    checked(manifest, MANIFEST_SHA256)
    data = json.loads(manifest.read_text())
    if (data['approval'], data['qualification'], data['design_sha256']) != (
            'OWNER_APPROVED', 'ARCHIVED_R2_REPLAY_ONLY', design_sha256):
        raise ValueError('S03.2 overlay approval mismatch')
    if set(data['profiles']) != set(IMAGES) or set(profiles) != set(IMAGES):
        raise ValueError('S03.2 overlay profile inventory mismatch')
    expected = {'manifest.json'}
    for profile, (size, density, bars) in profiles.items():
        item = data['profiles'][profile]
        if (tuple(item['size']), item['density'], tuple(item['system_bars'])) != (size, density, bars):
            raise ValueError('S03.2 overlay geometry mismatch')
        if set(item['images']) != IMAGES[profile]:
            raise ValueError('S03.2 overlay image inventory mismatch')
        for name, fingerprint in item['images'].items():
            checked(folder / profile / name, fingerprint)
            expected.add(f'{profile}/{name}')
    entries = list(folder.rglob('*'))
    if any(p.is_symlink() for p in entries) or {
        p.relative_to(folder).as_posix() for p in entries if p.is_file()
    } != expected:
        raise ValueError('S03.2 overlay inventory mismatch')
    return data
