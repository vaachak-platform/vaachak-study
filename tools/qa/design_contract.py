#!/usr/bin/env python3
"""Validate the approved V1 artifact set and native S01 evidence (stdlib only)."""
import hashlib
import json
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[2]
APPROVED_V1_SHA256 = "02075f1d0db4426f0641fd5d11bf3a769785aae3c3488e8fff6e05c798be6aed"
CHECKS = ['UX-S01-NAV', 'UX-S01-TODAY', 'UX-S01-SETTINGS', 'UX-S01-STATES', 'UX-S01-THEME']
SCREENS = [f'{screen}-{theme}' for theme in ('light', 'dark', 'eink')
           for screen in ('today', 'library', 'notes', 'tutor', 'practice', 'settings')]


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def verify(root=ROOT):
    # Canonicalize the trusted checkout/fixture root once. macOS TMPDIR can
    # legitimately be reached through /var -> /private/var. Below that root,
    # still refuse any redirected design directories or individual files.
    root = Path(root).expanduser().resolve(strict=True)
    design = root / 'docs/design'
    contract = design / 'contract-v1.json'
    matrix = design / 'SCREEN_MATRIX.md'
    for path in (design, contract, matrix, design / 'v1'):
        if path.is_symlink() or path.resolve() != path:
            raise ValueError(f'Unsafe design path: {path.relative_to(root)}')
    data = json.loads(contract.read_text())
    if data['schema'] != 1 or data['version'] != 'V1' or data['approval']['status'] != 'OWNER_APPROVED':
        raise ValueError('Unexpected design version or approval status')
    entries = list((design / 'v1').rglob('*'))
    if any(path.is_symlink() for path in entries):
        raise ValueError('Approved design asset changed: symbolic link')
    assets = {path.relative_to(design).as_posix() for path in entries if path.is_file()}
    if not assets or assets != set(data['assets']):
        raise ValueError('Approved design asset inventory mismatch')
    for name, expected in data['assets'].items():
        path = design / name
        if path.resolve() != path or not path.is_file() or sha(path) != expected:
            raise ValueError(f'Approved design asset changed: {name}')
    ids = re.findall(r'^\| (UX-[A-Z0-9-]+) \|', matrix.read_text(), re.M)
    if ids != data['requirement_ids'] or len(ids) != len(set(ids)):
        raise ValueError('Screen matrix IDs do not match contract')
    if data['s01']['native_checks'] != CHECKS or data['s01']['screenshots'] != SCREENS:
        raise ValueError('S01 native QA scope differs from approved contract')
    if data['s01']['nav'] != ['today', 'library', 'notes', 'tutor', 'practice']:
        raise ValueError('Navigation contract mismatch')
    if data['s01']['settings'] != ['general', 'appearance', 'library', 'reading', 'learning', 'ai', 'sync', 'privacy']:
        raise ValueError('Settings contract mismatch')
    if [data['s01'][k] for k in ('wide_dp', 'wide_large_font_dp', 'large_font_scale', 'min_target_dp')] != [720, 920, 1.3, 48]:
        raise ValueError('Responsive design contract mismatch')
    fingerprint = sha(contract)
    if fingerprint != APPROVED_V1_SHA256:
        raise ValueError("Approved V1 contract fingerprint changed; owner review required")
    return fingerprint


def verify_report(path, expected):
    data = json.loads(path.read_text())
    if data != {'version': 'V1', 'contract_sha256': expected, 'checks': CHECKS}:
        raise ValueError('Native design evidence does not match the approved S01 scope')
    return data


if __name__ == '__main__':
    try:
        print('PASS: approved design V1 SHA-256 ' + verify())
    except (OSError, ValueError, KeyError, TypeError) as exc:
        sys.exit(f'STOP: {exc}')
