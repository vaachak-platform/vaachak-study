#!/usr/bin/env python3
"""Owner-approved Android reference integrity and strict pixel regression comparison."""
import argparse
import hashlib
import json
from pathlib import Path
import sys

sys.dont_write_bytecode = True
from design_contract import APPROVED_V1_SHA256, SCREENS
import s032_goldens
import ux02_goldens
import s033_goldens
import s04_goldens
import s05_goldens

ROOT = Path(__file__).resolve().parents[2]
HISTORICAL_SHA256 = 'b5963e7082cfd047151aeb8e4174065ed71e47740bbdfa8f1bbeb29361083387'
APPROVED_SHA256 = 'e309e326b3131f9f9284563f21a43716cfef0cb30050f46bb47783368830fabb'
READER_SHA256 = '048cbd7c33cea375f37fce45aceecc6918ef1e804b5caf5a93504460f1d5567a'
READER_SCREENS = ('details', 'eink', 'zoom', 'focus', 'jump', 'light', 'dark')
INTEGRATED_SHA256 = '82e9d9ba31824cd54b4e9677d3ca6946e1152340694f45e8fa4092f00e64b5dc'
EPUB_SHA256 = '8bcdd262c244e99cc9bc9473b7913c80f74385f6b62db43f6256791a640df84e'
LIBRARY_CLOSURE_SHA256 = 'f74f2ae02bbbee168359fe7f0050c08cbb2274278a2236b88743a2659a2c1824'
LIBRARY_CLOSURE_SCREENS = ('library-light', 'library-dark', 'library-eink',
                           'library-populated-light', 'library-populated-dark',
                           'library-populated-eink', 'library-details-eink', 'reader-details')
EPUB_SCREENS = ('epub-corpus-candle', 'epub-corpus-candle-second', 'epub-corpus-science', 'epub-corpus-science-second', 'epub-corpus-geometry', 'epub-corpus-geometry-second', 'epub-reader', 'epub-contents', 'epub-bookmarks', 'epub-search', 'epub-display', 'epub-focus', 'epub-resume', 'epub-containment')
EXTRA = ('library-populated-light', 'library-populated-dark', 'library-populated-eink', 'library-details-eink')
CHANGED = {f'{screen}-{theme}' for screen in ('today', 'library') for theme in ('light', 'dark', 'eink')}
ALL_SCREENS = (*SCREENS, *EXTRA)
PROFILES = {'phone': ((1080, 2400), 420, (74, 63)), 'eink': ((1404, 1872), 280, (42, 42))}


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def verify_historical(root=ROOT):
    root = Path(root).resolve(strict=True)
    folder = root / 'docs/design/native-v1'
    manifest = folder / 'manifest.json'
    if manifest.resolve() != manifest or not manifest.is_file() or digest(manifest) != HISTORICAL_SHA256:
        raise ValueError('Native baseline manifest fingerprint mismatch; owner review required')
    data = json.loads(manifest.read_text())
    if data['design_sha256'] != APPROVED_V1_SHA256 or data['approval'] != 'OWNER_APPROVED':
        raise ValueError('Native baseline approval mismatch')
    expected = {'manifest.json'}
    for profile, (size, density, bars) in PROFILES.items():
        item = data['profiles'][profile]
        if (tuple(item['size']), item['density'], tuple(item['system_bars'])) != (size, density, bars):
            raise ValueError('Native baseline geometry mismatch')
        if set(item['images']) != {name + '.png' for name in SCREENS}:
            raise ValueError('Native baseline image inventory mismatch')
        for name, fingerprint in item['images'].items():
            path = folder / profile / name
            expected.add(f'{profile}/{name}')
            if path.resolve() != path or not path.is_file() or digest(path) != fingerprint:
                raise ValueError(f'Native baseline image changed: {profile}/{name}')
    entries = list(folder.rglob('*'))
    if any(path.is_symlink() for path in entries) or {
        path.relative_to(folder).as_posix() for path in entries if path.is_file()
    } != expected:
        raise ValueError('Native baseline inventory mismatch')
    return data


def verify(root=ROOT):
    historical = verify_historical(root)
    root = Path(root).resolve(strict=True)
    folder = root / 'docs/design/native-s02-library'
    manifest = folder / 'manifest.json'
    if manifest.resolve() != manifest or not manifest.is_file() or digest(manifest) != APPROVED_SHA256:
        raise ValueError('Active native baseline manifest fingerprint mismatch')
    active = json.loads(manifest.read_text())
    if (active['historical_manifest_sha256'] != HISTORICAL_SHA256 or
            active['approval'] != 'OWNER_APPROVED' or active['design_sha256'] != APPROVED_V1_SHA256):
        raise ValueError('Active native approval mismatch')
    expected = {'manifest.json'}
    for profile, (size, density, bars) in PROFILES.items():
        item = active['profiles'][profile]
        if (tuple(item['size']), item['density'], tuple(item['system_bars'])) != (size, density, bars):
            raise ValueError('Active native baseline geometry mismatch')
        if set(item['images']) != {name + '.png' for name in CHANGED.union(EXTRA)}:
            raise ValueError('Active native baseline image inventory mismatch')
        for name, fingerprint in item['images'].items():
            path = folder / profile / name
            expected.add(f'{profile}/{name}')
            if path.resolve() != path or not path.is_file() or digest(path) != fingerprint:
                raise ValueError(f'Active native baseline image changed: {profile}/{name}')
    entries = list(folder.rglob('*'))
    if any(path.is_symlink() for path in entries) or {
        path.relative_to(folder).as_posix() for path in entries if path.is_file()
    } != expected:
        raise ValueError('Active native baseline inventory mismatch')
    return {'historical': historical, 'active': active, 'reader': verify_reader(root),
            'epub': verify_epub(root), 'integrated_reader': verify_integrated_reader(root),
            'library_closure': verify_library_closure(root),
            's032_notes': s032_goldens.verify(root, PROFILES, APPROVED_V1_SHA256),
            'ux02_r3': ux02_goldens.verify(root, PROFILES, APPROVED_V1_SHA256, ALL_SCREENS,
                                             READER_SCREENS, EPUB_SCREENS),
            's033_r2': s033_goldens.verify(root),
            's04': s04_goldens.verify(root), 's05': s05_goldens.verify(root)}


def verify_reader(root=ROOT):
    root = Path(root).resolve(strict=True)
    folder = root / 'docs/design/native-s02-reader'
    manifest = folder / 'manifest.json'
    if manifest.resolve() != manifest or not manifest.is_file() or digest(manifest) != READER_SHA256:
        raise ValueError('Reader baseline manifest fingerprint mismatch')
    data = json.loads(manifest.read_text())
    if (data['approval'], data['library_manifest_sha256'], data['design_sha256']) != (
            'OWNER_APPROVED', APPROVED_SHA256, APPROVED_V1_SHA256):
        raise ValueError('Reader baseline approval mismatch')
    expected = {'manifest.json'}
    if set(data['profiles']) != set(PROFILES):
        raise ValueError('Reader baseline profile inventory mismatch')
    for profile, (size, density, bars) in PROFILES.items():
        item = data['profiles'][profile]
        if (tuple(item['size']), item['density'], tuple(item['system_bars'])) != (size, density, bars):
            raise ValueError('Reader baseline geometry mismatch')
        if set(item['images']) != {f'reader-{name}.png' for name in READER_SCREENS}:
            raise ValueError('Reader baseline image inventory mismatch')
        for name, fingerprint in item['images'].items():
            path = folder / profile / name
            expected.add(f'{profile}/{name}')
            if path.resolve() != path or not path.is_file() or digest(path) != fingerprint:
                raise ValueError(f'Reader baseline image changed: {profile}/{name}')
    entries = list(folder.rglob('*'))
    if any(path.is_symlink() for path in entries) or {
        path.relative_to(folder).as_posix() for path in entries if path.is_file()
    } != expected:
        raise ValueError('Reader baseline inventory mismatch')
    return data


def verify_epub(root=ROOT):
    """Preserve the S01/S02.2/PDF chain; pin the separately approved S02.4 overlay."""
    root = Path(root).resolve(strict=True)
    folder = root / 'docs/design/native-s024-epub'
    manifest = folder / 'manifest.json'
    if manifest.resolve() != manifest or not manifest.is_file() or digest(manifest) != EPUB_SHA256:
        raise ValueError('EPUB overlay manifest fingerprint mismatch')
    data = json.loads(manifest.read_text())
    if (data['approval'], data['library_manifest_sha256'], data['reader_manifest_sha256'], data['design_sha256']) != (
            'OWNER_APPROVED', APPROVED_SHA256, READER_SHA256, APPROVED_V1_SHA256):
        raise ValueError('EPUB overlay approval mismatch')
    if set(data['profiles']) != set(PROFILES):
        raise ValueError('EPUB overlay profile inventory mismatch')
    expected = {'manifest.json'}
    for profile, (size, density, bars) in PROFILES.items():
        item = data['profiles'][profile]
        if (tuple(item['size']), item['density'], tuple(item['system_bars'])) != (size, density, bars):
            raise ValueError('EPUB overlay geometry mismatch')
        if set(item['images']) != {name + '.png' for name in (*EPUB_SCREENS, 'library-details-eink')}:
            raise ValueError('EPUB overlay image inventory mismatch')
        for name, fingerprint in item['images'].items():
            path = folder / profile / name
            expected.add(f'{profile}/{name}')
            if path.resolve() != path or not path.is_file() or digest(path) != fingerprint:
                raise ValueError(f'EPUB overlay image changed: {profile}/{name}')
    entries = list(folder.rglob('*'))
    if any(path.is_symlink() for path in entries) or {
        path.relative_to(folder).as_posix() for path in entries if path.is_file()
    } != expected:
        raise ValueError('EPUB overlay inventory mismatch')
    return data


def historical_epub_reference_path(root, profile, screen):
    return Path(root) / 'docs/design/native-s024-epub' / profile / (screen + '.png')


def verify_integrated_reader(root=ROOT):
    """Pin the approved E Ink-only overlay; retain historical PDF references."""
    root = Path(root).resolve(strict=True)
    folder = root / 'docs/design/native-s025-reader'
    manifest = folder / 'manifest.json'
    if manifest.resolve() != manifest or not manifest.is_file() or digest(manifest) != INTEGRATED_SHA256:
        raise ValueError('Integrated reader overlay manifest fingerprint mismatch')
    data = json.loads(manifest.read_text())
    if (data['approval'], data['qualification'], data['reader_manifest_sha256'],
            data['epub_manifest_sha256'], data['design_sha256']) != (
            'OWNER_APPROVED', 'ARCHIVED_EINK_REPLAY_ONLY', READER_SHA256, EPUB_SHA256, APPROVED_V1_SHA256):
        raise ValueError('Integrated reader overlay approval mismatch')
    if set(data['profiles']) != {'eink'}:
        raise ValueError('Integrated reader overlay profile inventory mismatch')
    item = data['profiles']['eink']
    size, density, bars = PROFILES['eink']
    if (tuple(item['size']), item['density'], tuple(item['system_bars'])) != (size, density, bars):
        raise ValueError('Integrated reader overlay geometry mismatch')
    if set(item['images']) != {'reader-jump.png'}:
        raise ValueError('Integrated reader overlay image inventory mismatch')
    image = folder / 'eink/reader-jump.png'
    if image.resolve() != image or not image.is_file() or digest(image) != item['images']['reader-jump.png']:
        raise ValueError('Integrated reader overlay image changed')
    entries = list(folder.rglob('*'))
    if any(p.is_symlink() for p in entries) or {
        p.relative_to(folder).as_posix() for p in entries if p.is_file()
    } != {'manifest.json', 'eink/reader-jump.png'}:
        raise ValueError('Integrated reader overlay inventory mismatch')
    return data


def verify_library_closure(root=ROOT):
    """Verify the owner-approved S02.6 E Ink overlay and supplemental evidence."""
    root = Path(root).resolve(strict=True)
    folder = root / 'docs/design/native-s026-library'
    manifest = folder / 'manifest.json'
    if manifest.resolve() != manifest or not manifest.is_file() or digest(manifest) != LIBRARY_CLOSURE_SHA256:
        raise ValueError('Library closure overlay manifest fingerprint mismatch')
    data = json.loads(manifest.read_text())
    if (data['approval'], data['qualification'], data['design_sha256'], data['library_manifest_sha256'],
            data['reader_manifest_sha256'], data['epub_manifest_sha256'], data['integrated_manifest_sha256']) != (
            'OWNER_APPROVED', 'ARCHIVED_EINK_REPLAY_ONLY', APPROVED_V1_SHA256, APPROVED_SHA256,
            READER_SHA256, EPUB_SHA256, INTEGRATED_SHA256):
        raise ValueError('Library closure overlay approval mismatch')
    if set(data['profiles']) != {'eink'}:
        raise ValueError('Library closure overlay profile inventory mismatch')
    item = data['profiles']['eink']
    size, density, bars = PROFILES['eink']
    if (tuple(item['size']), item['density'], tuple(item['system_bars'])) != (size, density, bars):
        raise ValueError('Library closure overlay geometry mismatch')
    expected = {'manifest.json'}
    if set(item['images']) != {name + '.png' for name in LIBRARY_CLOSURE_SCREENS}:
        raise ValueError('Library closure overlay image inventory mismatch')
    if set(item['supplemental']) != {'s026-workspace.png', 's026-metadata.png'}:
        raise ValueError('Library closure supplemental inventory mismatch')
    for group, hashes in (('eink', item['images']), ('supplemental', item['supplemental'])):
        for name, fingerprint in hashes.items():
            path = folder / group / name
            expected.add(f'{group}/{name}')
            if path.resolve() != path or not path.is_file() or digest(path) != fingerprint:
                raise ValueError(f'Library closure overlay image changed: {group}/{name}')
    entries = list(folder.rglob('*'))
    if any(p.is_symlink() for p in entries) or {
        p.relative_to(folder).as_posix() for p in entries if p.is_file()
    } != expected:
        raise ValueError('Library closure overlay inventory mismatch')
    return data


def historical_reader_reference_path(root, profile, screen):
    override = s032_goldens.reference(root, profile, f"reader-{screen}.png")
    if override is not None:
        return override
    if (profile, screen) == ('eink', 'details'):
        return Path(root) / 'docs/design/native-s026-library/eink/reader-details.png'
    if (profile, screen) == ('eink', 'jump'):
        return Path(root) / 'docs/design/native-s025-reader/eink/reader-jump.png'
    return Path(root) / 'docs/design/native-s02-reader' / profile / f'reader-{screen}.png'


def historical_reference_path(root, profile, screen):
    override = s032_goldens.reference(root, profile, screen + ".png")
    if override is not None:
        return override
    if profile == 'eink' and screen in LIBRARY_CLOSURE_SCREENS and screen != 'reader-details':
        return Path(root) / 'docs/design/native-s026-library/eink' / (screen + '.png')
    if screen == 'library-details-eink':
        return historical_epub_reference_path(root, profile, screen)
    folder = 'native-s02-library' if screen in CHANGED or screen in EXTRA else 'native-v1'
    return Path(root) / 'docs/design' / folder / profile / (screen + '.png')


def pre_s04_reference_path(root, profile, screen):
    return ux02_goldens.reference(root, profile, screen + '.png')


def pre_s04_reader_reference_path(root, profile, screen):
    return ux02_goldens.reference(root, profile, f'reader-{screen}.png')


def pre_s04_epub_reference_path(root, profile, screen):
    return s033_goldens.reference(root, profile, screen + '.png') or ux02_goldens.reference(root, profile, screen + '.png')


def require_pillow():
    try:
        from PIL import Image, ImageChops, __version__
    except ImportError as exc:
        raise ValueError('Install tools/qa/requirements-visual.txt in the QA virtual environment') from exc
    if __version__ != "13.0.0":
        raise ValueError("Use the pinned Pillow version 13.0.0 for visual QA")
    return Image, ImageChops


def read_rgb(path, size):
    Image, _ = require_pillow()
    if path.is_symlink() or not path.is_file():
        raise ValueError(f'Missing or unsafe image: {path.name}')
    with Image.open(path) as im:
        if im.format != 'PNG' or im.size != size or getattr(im, 'n_frames', 1) != 1:
            raise ValueError(f'Unexpected PNG geometry or format: {path.name}')
        im.load()
        if 'A' in im.getbands() and im.getchannel('A').getextrema() != (255, 255):
            raise ValueError(f'Nonopaque screenshot: {path.name}')
        return im.convert('RGB')


def compare_image(reference, candidate, size, bars, diff_path):
    Image, ImageChops = require_pillow()
    width, height = size
    top, bottom = bars
    box = (0, top, width, height - bottom)
    with read_rgb(reference, size) as before, read_rgb(candidate, size) as after:
        with before.crop(box) as a, after.crop(box) as b, ImageChops.difference(a, b) as diff:
            red, green, blue = diff.split()
            with ImageChops.lighter(red, green) as rg, ImageChops.lighter(rg, blue) as max_delta:
                histogram = max_delta.histogram()
                changed = sum(histogram[1:])
                if changed:
                    # Red highlights, black unchanged; full geometry and no source modification.
                    with max_delta.point(lambda value: 255 if value else 0) as mask:
                        with Image.new('RGB', size, 'black') as diagnostic:
                            diagnostic.paste((255, 0, 0), box, mask)
                            diagnostic.save(diff_path)
                return {'changed_pixels': changed, 'compared_pixels': width * (height - top - bottom),
                        'max_channel_delta': max_delta.getextrema()[1], 'status': 'FAIL' if changed else 'PASS'}


def compare(root, evidence, profile, baseline=None, *, include_library=True):
    if profile not in PROFILES:
        raise ValueError('Unknown native profile')
    # Re-verify instead of trusting a caller's mutable object or previously checked filesystem.
    data = verify(root)
    if baseline is not None and data != baseline:
        raise ValueError('Native baseline changed during QA')
    root, evidence = Path(root).resolve(), Path(evidence).resolve(strict=True)
    size, _, bars = PROFILES[profile]
    report = {'status': 'FAIL', 'profile': profile, 'baseline_sha256': APPROVED_SHA256,
              's04_overlay_sha256': s04_goldens.MANIFEST_SHA256,
              's05_overlay_sha256': s05_goldens.MANIFEST_SHA256,
              'ux02_overlay_sha256': ux02_goldens.MANIFEST_SHA256, 'ignored_system_bar_rows': list(bars),
              'scope': 'S02 library and shell' if include_library else 'shell only',
              'epub_overlay_sha256': EPUB_SHA256,
              'library_closure_overlay_sha256': LIBRARY_CLOSURE_SHA256,
              's032_overlay_sha256': s032_goldens.MANIFEST_SHA256, 'screens': {}}
    diff_dir = evidence / 'visual-diffs'
    report_path = evidence / 'visual-comparison.json'
    if diff_dir.exists() or diff_dir.is_symlink() or report_path.exists() or report_path.is_symlink():
        raise ValueError('Use a fresh evidence directory; refusing to overwrite visual evidence')
    diff_dir.mkdir()
    try:
        for screen in (ALL_SCREENS if include_library else SCREENS):
            name = screen + '.png'
            report['screens'][screen] = compare_image(reference_path(root, profile, screen),
                                                        evidence / name, size, bars, diff_dir / name)
        if all(item['status'] == 'PASS' for item in report['screens'].values()):
            report['status'] = 'PASS'
    except (OSError, ValueError) as exc:
        report['error'] = str(exc)
        raise
    finally:
        report_path.write_text(json.dumps(report, indent=2) + '\n')
    return report


def compare_reader(root, evidence, profile, baseline=None):
    """Exact comparison of the seven owner-approved reader frames; no candidate bypass."""
    if profile not in PROFILES:
        raise ValueError('Unknown native profile')
    data = verify(root)
    if baseline is not None and data != baseline:
        raise ValueError('Native baseline changed during QA')
    root, evidence = Path(root).resolve(), Path(evidence).resolve(strict=True)
    size, _, bars = PROFILES[profile]
    report = {'status': 'FAIL', 'profile': profile, 'baseline_sha256': READER_SHA256,
              'library_baseline_sha256': APPROVED_SHA256, 's04_overlay_sha256': s04_goldens.MANIFEST_SHA256,
              's05_overlay_sha256': s05_goldens.MANIFEST_SHA256,
              'ux02_overlay_sha256': ux02_goldens.MANIFEST_SHA256, 'ignored_system_bar_rows': list(bars),
              'scope': 'S02.3 reader with S02.5 E Ink overlay',
              'integrated_reader_overlay_sha256': INTEGRATED_SHA256,
              'library_closure_overlay_sha256': LIBRARY_CLOSURE_SHA256,
              's032_overlay_sha256': s032_goldens.MANIFEST_SHA256,
              'integrated_reader_reference_status': 'OWNER_APPROVED_EINK' if profile == 'eink'
              else 'OWNER_APPROVED_S032_ARCHIVED_PHONE', 'screens': {}}
    diff_dir = evidence / 'reader-visual-diffs'
    report_path = evidence / 'reader-visual-comparison.json'
    if diff_dir.exists() or diff_dir.is_symlink() or report_path.exists() or report_path.is_symlink():
        raise ValueError('Use a fresh evidence directory; refusing to overwrite reader visual evidence')
    diff_dir.mkdir()
    try:
        candidate = evidence / 'reader-candidate'
        if candidate.is_symlink() or not candidate.is_dir():
            raise ValueError('Missing or unsafe reader evidence directory')
        expected = {f'reader-{name}.png' for name in READER_SCREENS}
        if {p.name for p in candidate.iterdir()} != expected:
            raise ValueError('Reader evidence image inventory mismatch')
        for screen in READER_SCREENS:
            name = f'reader-{screen}.png'
            report['screens'][screen] = compare_image(reader_reference_path(root, profile, screen),
                                                        candidate / name, size, bars, diff_dir / name)
        if all(item['status'] == 'PASS' for item in report['screens'].values()):
            report['status'] = 'PASS'
    except (OSError, ValueError) as exc:
        report['error'] = str(exc)
        raise
    finally:
        report_path.write_text(json.dumps(report, indent=2) + '\n')
    return report


def compare_epub(root, evidence, profile):
    """Optional exact reference comparison; not a new mandatory live WebView gate."""
    if profile not in PROFILES:
        raise ValueError('Unknown native profile')
    verify(root)
    root, evidence = Path(root).resolve(), Path(evidence).resolve(strict=True)
    size, _, bars = PROFILES[profile]
    report = {'status': 'FAIL', 'profile': profile, 'baseline_sha256': EPUB_SHA256,
              's04_overlay_sha256': s04_goldens.MANIFEST_SHA256,
              's05_overlay_sha256': s05_goldens.MANIFEST_SHA256,
              'ux02_overlay_sha256': ux02_goldens.MANIFEST_SHA256, 'ignored_system_bar_rows': list(bars), 'scope': 'S02.4 EPUB references with S03.3 R2 overlay', 's033_overlay_sha256': s033_goldens.MANIFEST_SHA256, 'screens': {}}
    diff_dir = evidence / 'epub-visual-diffs'
    report_path = evidence / 'epub-visual-comparison.json'
    if diff_dir.exists() or diff_dir.is_symlink() or report_path.exists() or report_path.is_symlink():
        raise ValueError('Use a fresh evidence directory; refusing to overwrite EPUB visual evidence')
    diff_dir.mkdir()
    try:
        candidate = evidence / 'epub-candidate'
        if candidate.is_symlink() or not candidate.is_dir():
            raise ValueError('Missing or unsafe EPUB evidence directory')
        if {p.name for p in candidate.iterdir()} != {name + '.png' for name in EPUB_SCREENS}:
            raise ValueError('EPUB evidence image inventory mismatch')
        for screen in EPUB_SCREENS:
            name = screen + '.png'
            report['screens'][screen] = compare_image(epub_reference_path(root, profile, screen),
                                                        candidate / name, size, bars, diff_dir / name)
        if all(item['status'] == 'PASS' for item in report['screens'].values()):
            report['status'] = 'PASS'
    except (OSError, ValueError) as exc:
        report['error'] = str(exc)
        raise
    finally:
        report_path.write_text(json.dumps(report, indent=2) + '\n')
    return report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('command', choices=['verify', 'compare', 'compare-epub'])
    parser.add_argument('--profile', choices=PROFILES)
    parser.add_argument('--evidence', type=Path)
    args = parser.parse_args()
    if args.command == 'verify':
        verify()
        print(f'PASS: 86 UX02 R3 archived references; SHA-256 {ux02_goldens.MANIFEST_SHA256}')
        print(f'PASS: 58 pinned native views; 36 historical images preserved; library SHA-256 {APPROVED_SHA256}')
        print(f"PASS: 14 S03.2 overlay images; archived replay approval; SHA-256 {s032_goldens.MANIFEST_SHA256}")
        print(f'PASS: reader manifest SHA-256 {READER_SHA256}; live repeatability is separate')
        print(f'PASS: one S02.5 E Ink override; phone historical reference retained; SHA-256 {INTEGRATED_SHA256}')
        print(f'PASS: eight S02.6 E Ink overrides and two supplemental frames; SHA-256 {LIBRARY_CLOSURE_SHA256}')
        print(f'PASS: 30 pinned S02.4 overlay images (2 active detail overrides, 28 EPUB references); SHA-256 {EPUB_SHA256}')
    else:
        if not args.profile or not args.evidence:
            parser.error('compare requires --profile and --evidence')
        if args.command == 'compare-epub':
            result = compare_epub(ROOT, args.evidence, args.profile)
            print(f"{result['status']}: {args.evidence / 'epub-visual-comparison.json'}")
            if result['status'] != 'PASS':
                sys.exit(1)
            return
        result = compare(ROOT, args.evidence, args.profile)
        print(f"{result['status']}: {args.evidence / 'visual-comparison.json'}")
        reader = compare_reader(ROOT, args.evidence, args.profile)
        print(f"{reader['status']}: {args.evidence / 'reader-visual-comparison.json'}")
        if result['status'] != 'PASS' or reader['status'] != 'PASS':
            sys.exit(1)



def pre_s05_reference_path(root, profile, screen):
    return s04_goldens.reference(root, profile, screen + '.png') or pre_s04_reference_path(root, profile, screen)


def reference_path(root, profile, screen):
    return s05_goldens.reference(root, profile, screen + '.png') or pre_s05_reference_path(root, profile, screen)


def pre_s05_reader_reference_path(root, profile, screen):
    return s04_goldens.reference(root, profile, f'reader-{screen}.png') or pre_s04_reader_reference_path(root, profile, screen)


def reader_reference_path(root, profile, screen):
    return s05_goldens.reference(root, profile, f'reader-{screen}.png') or pre_s05_reader_reference_path(root, profile, screen)


def pre_s05_epub_reference_path(root, profile, screen):
    return s04_goldens.reference(root, profile, screen + '.png') or pre_s04_epub_reference_path(root, profile, screen)


def epub_reference_path(root, profile, screen):
    return s05_goldens.reference(root, profile, screen + '.png') or pre_s05_epub_reference_path(root, profile, screen)


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, KeyError, TypeError) as exc:
        sys.exit(f'STOP: {exc}')
