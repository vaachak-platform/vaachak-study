#!/usr/bin/env python3
import tempfile
import unittest
from pathlib import Path

import manifest_security as m

CATALOG = '[versions]\nminSdk = "30"\ntargetSdk = "36"\n'
DOMAINS = ('root', 'file', 'database', 'sharedpref', 'external', 'device_root',
           'device_file', 'device_database', 'device_sharedpref')


def fixture(variant='release'):
    package = 'org.vaachak.reader.study' + ('.debug' if variant == 'debug' else '')
    provider = (f'<provider android:name="org.vaachak.reader.study.EpubSentinelProvider" '
                f'android:authorities="{package}.epub-sentinel" android:exported="false" '
                'android:grantUriPermissions="false"/>') if variant == 'debug' else ''
    return (f'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{package}">'
            '<uses-sdk android:minSdkVersion="30" android:targetSdkVersion="36"/>'
            '<uses-permission android:name="android.permission.HIDE_OVERLAY_WINDOWS"/>'
            '<application android:allowBackup="false" android:fullBackupContent="false" '
            'android:dataExtractionRules="@xml/data_extraction_rules" android:usesCleartextTraffic="false">'
            f'{provider}</application></manifest>').encode()


def rules_fixture():
    excludes = ''.join(f'<exclude domain="{domain}" path="."/>' for domain in DOMAINS)
    return (f'<data-extraction-rules><cloud-backup disableIfNoEncryptionCapabilities="true">{excludes}'
            f'</cloud-backup><device-transfer>{excludes}</device-transfer></data-extraction-rules>').encode()


class ManifestSecurityTest(unittest.TestCase):
    def test_both_variants(self):
        for variant in ('debug', 'release'):
            self.assertEqual(m.validate_manifest(fixture(variant), CATALOG, variant), (30, 36))

    def test_missing_or_weakened_attributes(self):
        for key, value in m.ATTRS.items():
            raw = fixture().replace(f' android:{key}="{value}"'.encode(), b'')
            with self.subTest(key=key), self.assertRaises(ValueError):
                m.validate_manifest(raw, CATALOG, 'release')
            raw = fixture().replace(f'android:{key}="{value}"'.encode(), f'android:{key}="true"'.encode())
            with self.subTest(key=key), self.assertRaises(ValueError):
                m.validate_manifest(raw, CATALOG, 'release')

    def test_network_and_overlay_creation_permissions(self):
        for tag in ('uses-permission', 'uses-permission-sdk-23'):
            for permission in ('INTERNET', 'ACCESS_NETWORK_STATE', 'SYSTEM_ALERT_WINDOW'):
                raw = fixture().replace(b'<application ',
                    f'<{tag} android:name="android.permission.{permission}"/><application '.encode())
                with self.subTest(tag=tag, permission=permission), self.assertRaises(ValueError):
                    m.validate_manifest(raw, CATALOG, 'release')

    def test_hide_permission_required_and_unbounded(self):
        for raw in (fixture().replace(b'android.permission.HIDE_OVERLAY_WINDOWS', b'other'),
                    fixture().replace(b'HIDE_OVERLAY_WINDOWS"/>', b'HIDE_OVERLAY_WINDOWS" android:maxSdkVersion="30"/>')):
            with self.assertRaises(ValueError):
                m.validate_manifest(raw, CATALOG, 'release')

    def test_provider_isolation(self):
        debug = fixture('debug')
        for raw in (debug.replace(b'android:exported="false"', b'android:exported="true"'),
                    debug.replace(b'android:grantUriPermissions="false"', b'android:grantUriPermissions="true"'),
                    debug.replace(b'.debug.epub-sentinel', b'.epub-sentinel'),
                    debug.replace(b'EpubSentinelProvider', b'OtherProvider')):
            with self.assertRaises(ValueError):
                m.validate_manifest(raw, CATALOG, 'debug')
        release = debug.replace(b'.study.debug', b'.study')
        with self.assertRaisesRegex(ValueError, 'sentinel provider present'):
            m.validate_manifest(release, CATALOG, 'release')

    def test_sdk_and_identity(self):
        for raw in (fixture().replace(b'targetSdkVersion="36"', b'targetSdkVersion="35"'),
                    fixture().replace(b'minSdkVersion="30"', b'minSdkVersion="29"'),
                    fixture().replace(b'package="org.vaachak.reader.study"', b'package="other"')):
            with self.assertRaises(ValueError):
                m.validate_manifest(raw, CATALOG, 'release')
        with self.assertRaises(ValueError):
            m.validate_manifest(fixture(), CATALOG, 'debug')

    def test_extraction_rules_fail_closed(self):
        raw = rules_fixture()
        m.validate_rules(raw)
        for bad in (raw.replace(b'<exclude domain="root" path="."/>', b'', 1),
                    raw.replace(b'domain="database"', b'domain="root"', 1),
                    raw.replace(b'<exclude', b'<include', 1),
                    raw.replace(b'path="."', b'path="one-file"', 1),
                    raw.replace(b'Capabilities="true"', b'Capabilities="false"'),
                    raw.replace(b'<device-transfer>', b'<other>').replace(b'</device-transfer>', b'</other>')):
            with self.assertRaises(ValueError):
                m.validate_rules(bad)

    def test_reads_effective_variant_and_rejects_resource_override(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory).resolve()
            catalog = root / 'gradle/libs.versions.toml'
            catalog.parent.mkdir()
            catalog.write_text(CATALOG)
            rules = root / m.RULES
            rules.parent.mkdir(parents=True)
            rules.write_bytes(rules_fixture())
            manifest = root / 'study/build/intermediates/merged_manifest/release/AndroidManifest.xml'
            manifest.parent.mkdir(parents=True)
            manifest.write_bytes(fixture())
            self.assertEqual(m.verify_variant(root, 'release'), (30, 36))
            with self.assertRaises(ValueError):
                m.verify_variant(root, 'debug')
            with self.assertRaises(ValueError):
                m.verify_variant(root, 'release', b'other')
            override = root / 'study/src/debug/res/xml/data_extraction_rules.xml'
            override.parent.mkdir(parents=True)
            override.write_bytes(rules_fixture())
            with self.assertRaisesRegex(ValueError, 'alternate data extraction'):
                m.verify_variant(root, 'release')


if __name__ == '__main__':
    unittest.main()
