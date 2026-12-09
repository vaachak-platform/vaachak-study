#!/usr/bin/env python3
"""Regression tests for effective manifest and lossless SARIF mapping."""
import copy
from pathlib import Path
import subprocess
import tempfile
import unittest
import mobsf_input as m
from test_manifest_security import fixture, rules_fixture

CATALOG = '[versions]\nminSdk = "30"\ntargetSdk = "36"\n'
XML = b'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="org.vaachak.reader.study"><uses-sdk android:minSdkVersion="30" android:targetSdkVersion="36"/><application/></manifest>'


class Tests(unittest.TestCase):
    def test_sdk(self):
        self.assertEqual(m.validate_manifest(XML, CATALOG), (30, 36))
        for raw in (XML.replace(b'"36"', b'"26"'), XML.replace(b'"30"', b'"28"'), XML.replace(b'org.vaachak.reader.study', b'other'), XML.replace(b'android:targetSdkVersion="36"', b'')):
            with self.assertRaises(ValueError):
                m.validate_manifest(raw, CATALOG)

    def test_no_downgrade_even_if_catalog_agrees(self):
        with self.assertRaises(ValueError):
            m.validate_manifest(XML.replace(b'"30"', b'"28"'), CATALOG.replace('"30"', '"28"'))

    def test_snapshot(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp).resolve() / 'repo'; root.mkdir()
            source = root / m.MANIFEST; source.parent.mkdir(parents=True); source.write_text('<manifest/>')
            catalog = root / 'gradle/libs.versions.toml'; catalog.parent.mkdir(); catalog.write_text(CATALOG)
            rules = root / 'study/src/main/res/xml/data_extraction_rules.xml'
            rules.parent.mkdir(parents=True); rules.write_bytes(rules_fixture())
            secured = fixture()
            def git(*args):
                subprocess.run(['git','-C',str(root),*args],check=True,stdout=subprocess.DEVNULL)
            git('init','-q'); git('add','.'); git('-c','user.name=QA','-c','user.email=qa@example.invalid','commit','-qm','fixture')
            merged = root / 'study/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml'
            merged.parent.mkdir(parents=True); merged.write_bytes(secured)
            dest = root.parent / 'scan'; m.prepare(root,dest)
            self.assertEqual((dest/m.MANIFEST).read_bytes(),secured)
            self.assertEqual(source.read_text(),'<manifest/>')
            self.assertFalse((dest/'study/build').exists())
            self.assertFalse((dest/'.git').exists())
            with self.assertRaises(ValueError): m.prepare(root,dest)
            source.write_text('changed')
            with self.assertRaises(subprocess.CalledProcessError): m.prepare(root,root.parent/'other')

    def test_remap_preserves_errors_and_notes(self):
        with tempfile.TemporaryDirectory() as tmp:
            scan=Path(tmp).resolve(); f=scan/m.MANIFEST; f.parent.mkdir(parents=True); f.touch()
            data={'version':'2.1.0','runs':[{'results':[{'ruleId':'android_task_hijacking2','level':'error','locations':[{'physicalLocation':{'artifactLocation':{'uri':f.as_uri()}}}]},{'ruleId':'note','level':'note','locations':[{'physicalLocation':{'artifactLocation':{'uri':'.'}}}]}]}]}
            result=m.remap(copy.deepcopy(data),scan)
            data['runs'][0]['results'][0]['locations'][0]['physicalLocation']['artifactLocation']['uri']=m.MANIFEST.as_posix()
            self.assertEqual(result,data)
            with self.assertRaises(ValueError): m.map_uri('/etc/passwd',scan)
            with self.assertRaises(ValueError): m.remap({'version':'2.1.0','runs':[{}]},scan)

    def test_absolute_project_root_notes(self):
        with tempfile.TemporaryDirectory(prefix='scan input ') as tmp:
            scan = Path(tmp).resolve()
            rules = ('android_ssl_pinning', 'android_prevent_screenshot', 'android_tapjacking',
                     'android_safetynet', 'android_root_detection', 'android_certificate_transparency')
            for uri in (str(scan), scan.as_uri(), str(scan) + '/', '.'):
                data = {'version': '2.1.0', 'runs': [{'results': [
                    {'ruleId': rule, 'level': 'note', 'locations': [{'physicalLocation': {
                        'artifactLocation': {'uri': uri}, 'region': {'startLine': 1}}}]}
                    for rule in rules]}]}
                expected = copy.deepcopy(data)
                for result in expected['runs'][0]['results']:
                    result['locations'][0]['physicalLocation']['artifactLocation']['uri'] = '.'
                self.assertEqual(m.remap(data, scan), expected)
            (scan / 'nested').mkdir()
            for uri in ('nested', str(scan.parent), str(scan) + '-other', 'file://remote/path'):
                with self.assertRaises(ValueError): m.map_uri(uri, scan)

if __name__ == '__main__': unittest.main()
