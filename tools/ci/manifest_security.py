#!/usr/bin/env python3
"""Fail-closed offline Study manifest checks (merged variants, source extraction rules)."""
from pathlib import Path
import sys
import tomllib
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
ANDROID = '{http://schemas.android.com/apk/res/android}'
RULES = Path('study/src/main/res/xml/data_extraction_rules.xml')
APP = 'org.vaachak.reader.study'
SENTINEL = 'org.vaachak.reader.study.EpubSentinelProvider'
HIDE = 'android.permission.HIDE_OVERLAY_WINDOWS'
FORBIDDEN = {'android.permission.INTERNET', 'android.permission.ACCESS_NETWORK_STATE',
             'android.permission.SYSTEM_ALERT_WINDOW'}
DOMAINS = {'root', 'file', 'database', 'sharedpref', 'external', 'device_root', 'device_file',
           'device_database', 'device_sharedpref'}
ATTRS = {'allowBackup': 'false', 'fullBackupContent': 'false',
         'dataExtractionRules': '@xml/data_extraction_rules', 'usesCleartextTraffic': 'false'}


def check(condition, message):
    if not condition:
        raise ValueError(message)


def validate_manifest(raw, catalog, variant):
    check(variant in ('debug', 'release'), 'Unknown manifest variant')
    root = ET.fromstring(raw)
    package = APP + ('.debug' if variant == 'debug' else '')
    check(root.tag == 'manifest' and root.get('package') == package, 'Unexpected manifest identity')
    sdk = root.findall('uses-sdk')
    versions = tomllib.loads(catalog)['versions']
    check(len(sdk) == 1, 'Expected one effective uses-sdk')
    minimum = int(sdk[0].get(ANDROID + 'minSdkVersion', '0'))
    target = int(sdk[0].get(ANDROID + 'targetSdkVersion', '0'))
    check(minimum == int(versions['minSdk']) and target == int(versions['targetSdk']), 'SDK mismatch')
    check(minimum >= 30 and target >= 29, 'Platform security boundary lowered')
    apps = root.findall('application')
    check(len(apps) == 1, 'Expected one effective application')
    app = apps[0]
    for key, value in ATTRS.items():
        check(app.get(ANDROID + key) == value, f'{variant}: invalid {key}')
    permissions = [p for p in root if p.tag.startswith('uses-permission')]
    names = {p.get(ANDROID + 'name') for p in permissions}
    check(not names.intersection(FORBIDDEN), f'{variant}: forbidden network or overlay permission')
    hide = [p for p in permissions if p.get(ANDROID + 'name') == HIDE]
    check(len(hide) == 1 and hide[0].tag == 'uses-permission' and
          hide[0].get(ANDROID + 'maxSdkVersion') is None, f'{variant}: overlay protection permission missing')
    providers = [p for p in app.findall('provider')
                 if p.get(ANDROID + 'name', '').split('.')[-1] == 'EpubSentinelProvider']
    if variant == 'release':
        check(not providers, 'Debug sentinel provider present in release')
    else:
        check(len(providers) == 1, 'Expected one debug sentinel provider')
        provider = providers[0]
        check(provider.get(ANDROID + 'name') == SENTINEL and
              provider.get(ANDROID + 'authorities') == package + '.epub-sentinel' and
              provider.get(ANDROID + 'exported') == 'false' and
              provider.get(ANDROID + 'grantUriPermissions') == 'false' and
              not provider.findall('grant-uri-permission'), 'Unsafe debug sentinel provider')
    return minimum, target


def validate_rules(raw):
    root = ET.fromstring(raw)
    check(root.tag == 'data-extraction-rules' and len(root) == 2, 'Unexpected extraction rules')
    for tag in ('cloud-backup', 'device-transfer'):
        matches = root.findall(tag)
        check(len(matches) == 1, 'Missing or duplicate ' + tag)
        section = matches[0]
        if tag == 'cloud-backup':
            check(section.get('disableIfNoEncryptionCapabilities') == 'true', 'Cloud encryption fallback enabled')
        excluded = {item.get('domain') for item in section}
        check(len(section) == len(DOMAINS) and excluded == DOMAINS, 'Incomplete or duplicate ' + tag + ' exclusions')
        for item in section:
            check(item.tag == 'exclude' and item.attrib == {'domain': item.get('domain'), 'path': '.'},
                  'Unexpected extraction rule in ' + tag)


def verify_variant(root, variant, raw=None):
    root = root.resolve()
    check(variant in ('debug', 'release'), 'Unknown manifest variant')
    paths = list((root / 'study/build/intermediates/merged_manifest' / variant).rglob('AndroidManifest.xml'))
    check(len(paths) == 1 and paths[0].is_file() and not paths[0].is_symlink(),
          f'Expected exactly one merged {variant} manifest')
    actual = paths[0].read_bytes()
    check(raw is None or raw == actual, 'Merged manifest changed during verification')
    sdk = validate_manifest(actual, (root / 'gradle/libs.versions.toml').read_text(), variant)
    rules = root / RULES
    variants = list((root / 'study/src').rglob('data_extraction_rules.xml'))
    check(variants == [rules] and rules.is_file() and rules.resolve() == rules,
          'Missing, redirected or alternate data extraction rules; review explicitly')
    validate_rules(rules.read_bytes())
    print(f'PASS: {variant} effective manifest, offline permissions and extraction rules (SDK {sdk})')
    return sdk


if __name__ == '__main__':
    try:
        for variant in ('debug', 'release'):
            verify_variant(ROOT, variant)
    except (OSError, ValueError, ET.ParseError, KeyError, TypeError) as exc:
        sys.exit(f'STOP: {exc}')
