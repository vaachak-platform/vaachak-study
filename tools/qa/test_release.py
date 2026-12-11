#!/usr/bin/env python3
"""Device-free release acceptance parser and safety tests."""
import importlib.util
from pathlib import Path
import sys
import tempfile
import unittest
import zipfile
from unittest.mock import patch

sys.dont_write_bytecode = True
import qualification as debug_policy
spec = importlib.util.spec_from_file_location('release', Path(__file__).with_name('release-local.py'))
r = importlib.util.module_from_spec(spec)
spec.loader.exec_module(r)

class ReleaseTests(unittest.TestCase):
    def test_sha(self):
        self.assertEqual(r.normalized_sha('AA:'*31+'AA'), 'a'*64)
        for invalid in ('', 'a'*63, 'g'*64):
            with self.assertRaises(ValueError): r.normalized_sha(invalid)

    def test_cold_launch(self):
        raw = 'Status: ok\nLaunchState: COLD\nActivity: '+r.APP+'/.MainActivity\nTotalTime: 811\nWaitTime: 834\nComplete'
        self.assertEqual(r.parse_launch(raw), 811)
        for changed in (raw.replace('COLD','HOT'),raw.replace(r.APP,r.DEBUG),raw.replace('811','0')):
            with self.assertRaises(ValueError): r.parse_launch(changed)

    def test_badging(self):
        raw = "package: name='"+r.APP+"' versionCode='1' versionName='0.1.0'\n"
        r.verify_badging(raw)
        for changed in (raw+'application-debuggable\n', raw.replace(r.APP,r.DEBUG),raw.replace('0.1.0','0.2.0'),
                        raw+"uses-permission: name='android.permission.INTERNET'\n"):
            with self.assertRaises(ValueError): r.verify_badging(changed)

    def test_cert(self):
        raw = 'Signer #1 certificate SHA-256 digest: '+'a'*64+'\n'
        r.verify_cert(raw,'a'*64)
        for altered in (raw+'Signer #2 certificate SHA-256 digest: '+'a'*64, raw.replace('a'*64,'b'*64)):
            with self.assertRaises(ValueError): r.verify_cert(altered,'a'*64)

    def test_archive(self):
        with tempfile.TemporaryDirectory() as directory:
            p=Path(directory)/'app.apk'
            with zipfile.ZipFile(p,'w') as z: z.writestr('classes.dex',b'test')
            r.verify_archive(p)
            with zipfile.ZipFile(p,'a') as z: z.writestr('assets/adi-registration.properties',b'test')
            with self.assertRaises(ValueError): r.verify_archive(p)

    def test_exit_records(self):
        raw = ('Historical Process Exit for '+r.APP+':\n ApplicationExitInfo #0:\n'
               ' timestamp=2026-12-05 20:00:00.000 pid=121 realUid=1\n'
               ' process='+r.APP+' reason=4 (APP CRASH(EXCEPTION)) subreason=0\n')
        self.assertEqual(r.exit_records(raw),{('2026-12-05 20:00:00.000',r.APP,4,121)})
        self.assertEqual(r.exit_records(raw.replace(r.APP,r.DEBUG)),set())
        self.assertEqual(r.exit_records('Historical Process Exit for '+r.APP+':'),set())
        self.assertEqual(r.exit_records('ACTIVITY MANAGER PROCESS EXIT INFO (dumpsys activity exit-info)'),set())
        with self.assertRaises(ValueError): r.exit_records(raw.replace('reason=4','unknown=4'))

    def test_events(self):
        a='1796500000.123  123  123 I am_anr: [0,121,'+r.APP+',0,reason]'
        b=a.replace(r.APP,r.DEBUG)
        c=a.replace('am_anr','am_crash')
        self.assertEqual(r.event_records('\n'.join([a,b,c])),{a,c})

    def test_wrong_package_hierarchy(self):
        with self.assertRaises(ValueError): r.policy.nodes('<hierarchy><node package="'+r.DEBUG+'"/></hierarchy>')

    def test_policy_import_does_not_change_debug_identity(self):
        self.assertIsNot(r.policy, debug_policy)
        self.assertEqual(debug_policy.APP, r.DEBUG)
        self.assertEqual(r.policy.APP, r.APP)
        for policy, accepted, rejected in ((debug_policy, r.DEBUG, r.APP),
                                          (r.policy, r.APP, r.DEBUG)):
            def tree(package):
                return '<hierarchy><node package="' + package + '"/></hierarchy>'
            self.assertEqual(policy.nodes(tree(accepted)).tag, 'hierarchy')
            with self.assertRaisesRegex(ValueError, 'Study accessibility hierarchy unavailable'):
                policy.nodes(tree(rejected))

    def test_policy_mixed_tree_actions_stay_package_scoped(self):
        def node(package, label):
            return (f'<node package="{package}" text="{label}" bounds="[0,0][100,100]" '
                    'clickable="true" enabled="true"/>')
        raw = '<hierarchy>' + node(r.APP, 'Release') + node(r.DEBUG, 'Debug') + '</hierarchy>'
        for policy, accepted, rejected in ((debug_policy, 'Debug', 'Release'),
                                          (r.policy, 'Release', 'Debug')):
            tree = policy.nodes(raw)
            self.assertEqual(policy.action(tree, accepted, r.SIZE), (50, 50))
            self.assertFalse(policy.has_label(tree, rejected, r.SIZE))
            with self.assertRaisesRegex(ValueError, 'enabled clickable'):
                policy.action(tree, rejected, r.SIZE)

    def test_identity_guard(self):
        d=r.Device.__new__(r.Device);d.adb=['adb','-s','emulator-5554']
        with patch.object(r.qa,'output',return_value='Wrong_AVD\nOK'):
            with self.assertRaises(ValueError): d.identity()

    def test_capture_inventory(self):
        d=r.Device.__new__(r.Device)
        with patch.object(d,'nav') as nav, patch.object(d,'stable_frame') as frame:
            for theme in ('light','dark','eink'): d.capture_theme(theme)
            self.assertEqual(nav.call_count,18)
            self.assertEqual({c.args[0] for c in frame.call_args_list},set(r.goldens.SCREENS))

    def device(self, directory):
        d=r.Device.__new__(r.Device)
        d.out=Path(directory); d.expected_pid='19107'; d.count=0
        d.remote='/data/local/tmp/test.xml'; d.adb=['adb','-s','emulator-5554']
        return d

    def test_foreground_exact_package(self):
        with tempfile.TemporaryDirectory() as directory:
            d=self.device(directory)
            raw='topResumedActivity=ActivityRecord{abc u0 '+r.COMPONENT+' t51}'
            with patch.object(d,'identity'), patch.object(d,'shell',side_effect=['19107',raw]):
                d.foreground()
            for wrong in (raw.replace(r.APP+'/',r.DEBUG+'/'), 'no resumed activity'):
                with patch.object(d,'identity'), patch.object(d,'shell',side_effect=['19107',wrong]):
                    with self.assertRaisesRegex(ValueError,'Unexpected foreground'):
                        d.foreground()
            with patch.object(d,'identity'), patch.object(d,'shell',return_value='123'):
                with self.assertRaisesRegex(ValueError,'process changed'):
                    d.foreground()

    def test_no_input_to_wrong_foreground(self):
        with tempfile.TemporaryDirectory() as directory:
            d=self.device(directory)
            with patch.object(d,'foreground',side_effect=ValueError('wrong foreground')), patch.object(d,'shell') as shell:
                with self.assertRaises(ValueError): d.input('tap','10','20')
                shell.assert_not_called()

    def test_dump_retries_observation_only(self):
        with tempfile.TemporaryDirectory() as directory:
            d=self.device(directory)
            valid='<hierarchy><node package="'+r.APP+'"/></hierarchy>'
            invalid='<hierarchy><node package="'+r.DEBUG+'"/></hierarchy>'
            with patch.object(d,'foreground'), patch.object(d,'shell',return_value=d.remote), \
                 patch.object(r.qa,'output',side_effect=[invalid,valid]), patch.object(r.time,'sleep'):
                d.dump()
            self.assertEqual((d.out/'ui-001-attempt-1.xml').read_text(),invalid)
            self.assertTrue((d.out/'ui-001.xml').is_file())

    def test_dump_bounded_failure(self):
        with tempfile.TemporaryDirectory() as directory:
            d=self.device(directory)
            with patch.object(d,'foreground'), patch.object(d,'shell',return_value=d.remote), \
                 patch.object(r.qa,'output',return_value='invalid'), patch.object(r.time,'sleep'):
                with self.assertRaisesRegex(ValueError,'after 3 observations'): d.dump()
            self.assertEqual(len(list(d.out.glob('*.xml'))),3)
            self.assertFalse((d.out/'ui-001.xml').exists())

    def test_field_does_not_send_back(self):
        with tempfile.TemporaryDirectory() as directory:
            d=self.device(directory)
            tree=r.policy.nodes('<hierarchy><node package="'+r.APP+'" class="android.widget.EditText" enabled="true" bounds="[839,352][1348,466]"/></hierarchy>')
            d.tree=tree
            with patch.object(d,'dump',return_value=tree), patch.object(d,'input') as send, patch.object(d,'wait') as wait:
                d.field(r.GOAL)
            self.assertEqual([call.args for call in send.call_args_list],[('tap','1093','409'),('text','Review%schapter%sone')])
            wait.assert_called_once_with(r.GOAL)

if __name__=='__main__': unittest.main()
