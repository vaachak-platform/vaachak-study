import contextlib
import io
import subprocess
import unittest
from unittest.mock import Mock
import sonar_preflight as p


class PreflightTest(unittest.TestCase):
    def setUp(self):
        self.calls = []
        self.answers = {
            ('emu','avd','name'): p.AVD+'\nOK',
            ('shell','getprop','ro.kernel.qemu'): '1',
            ('shell','getprop','ro.build.version.sdk'): '35',
            ('shell','getprop','ro.product.cpu.abi'): 'x86_64',
            ('shell','getprop','sys.boot_completed'): '1',
            ('shell','wm','size'): 'Physical size: 1404x1872',
            ('shell','wm','density'): 'Physical density: 280',
        }
        self.rows = 'List of devices attached\nemulator-5554 device'
        self.pause = Mock()
        self.report = {}

    def call(self, *args):
        self.calls.append(args)
        if args == ('devices',):
            return self.rows
        self.assertEqual(args[:2], ('-s','emulator-5554'))
        a = args[2:]
        if a[:4] == ('shell','settings','put','system'):
            self.answers[('shell','settings','get','system',a[4])] = a[5]
            return ''
        result = self.answers[a]
        if isinstance(result,list):
            result = result.pop(0)
        if isinstance(result,Exception):
            raise result
        return result

    def qualify(self):
        with contextlib.redirect_stderr(io.StringIO()):
            return p.qualify(self.call,self.pause,self.report)

    def assert_no_writes(self):
        self.assertFalse(any('put' in a for a in self.calls))

    def test_success(self):
        self.assertEqual(self.qualify(),'emulator-5554')
        self.pause.assert_not_called()
        self.assertEqual(len([a for a in self.calls if 'put' in a]),3)

    def test_unrelated_offline_and_physical_rejected(self):
        for rows in ('physical device','emulator-5554 offline', 'emulator-5554 device\nother offline',
                     'emulator-5554 device\nemulator-5556 device',''):
            self.rows = 'List of devices attached\n'+rows
            with self.subTest(rows=rows),self.assertRaisesRegex(ValueError,'one online emulator'):
                self.qualify()
        self.assert_no_writes()

    def test_wrong_identity_never_written(self):
        self.answers[('emu','avd','name')] = 'Wrong\nOK'
        with self.assertRaisesRegex(ValueError,'AVD: expected'):
            self.qualify()
        self.assert_no_writes()

    def test_wrong_api_never_written(self):
        self.answers[('shell','getprop','ro.build.version.sdk')] = '34'
        with self.assertRaisesRegex(ValueError,'API: expected'):
            self.qualify()
        self.assert_no_writes()

    def test_transient_size_and_timeout(self):
        self.answers[('shell','wm','size')] = [subprocess.TimeoutExpired('adb',10), '', 'Physical size: 1404x1872']
        self.assertEqual(self.qualify(),'emulator-5554')
        self.assertEqual(self.report['size']['attempts'],3)
        self.assertEqual(self.pause.call_count,2)

    def test_persistent_override_stops(self):
        self.answers[('shell','wm','density')] = 'Physical density: 280\nOverride density: 300'
        with self.assertRaisesRegex(ValueError,'density: expected.*Override density'):
            self.qualify()
        self.assertEqual(self.report['density']['attempts'],10)
        self.assertEqual(self.pause.call_count,9)
        self.assert_no_writes()


if __name__ == '__main__':
    unittest.main()
