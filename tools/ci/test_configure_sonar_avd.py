#!/usr/bin/env python3
import tempfile
import unittest
from pathlib import Path
import configure_sonar_avd as c

RAW = "image.sysdir.1=system-images/android-35/google_apis/x86_64/\nhw.lcd.width=320\nhw.lcd.width=1080\nhw.heapSize=64\nother=preserved\n"


class Tests(unittest.TestCase):
    def test_normalizes_duplicates_and_preserves_image(self):
        lines = c.normalize(RAW).splitlines()
        for key, value in c.SETTINGS.items():
            self.assertEqual(c.values(lines, key), [value])
        self.assertEqual(c.values(lines, 'other'), ['preserved'])
        self.assertEqual(c.values(lines, 'image.sysdir.1'), [c.IMAGE + '/'])
        self.assertFalse(c.values(lines, 'hw.heapSize'))

    def test_idempotent(self):
        self.assertEqual(c.normalize(c.normalize(RAW)), c.normalize(RAW))

    def test_wrong_or_ambiguous_image_rejected(self):
        for raw in (RAW.replace('android-35', 'android-34'), RAW.replace('x86_64', 'arm64-v8a'), RAW + RAW, ''):
            with self.assertRaises(ValueError): c.normalize(raw)

    def test_ci_guard_and_real_config(self):
        with tempfile.TemporaryDirectory() as tmp:
            config = Path(tmp) / (c.AVD + '.avd') / 'config.ini'
            config.parent.mkdir(); config.write_text(RAW)
            with self.assertRaises(ValueError): c.configure({'ANDROID_AVD_HOME': tmp})
            self.assertEqual(config.read_text(), RAW)
            c.configure({'GITHUB_ACTIONS': 'true', 'ANDROID_AVD_HOME': tmp})
            self.assertEqual(config.read_text(), c.normalize(RAW))

    def test_missing_or_symlink_config_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            env = {'GITHUB_ACTIONS': 'true', 'ANDROID_AVD_HOME': tmp}
            with self.assertRaises(ValueError): c.configure(env)
            config = Path(tmp) / (c.AVD + '.avd') / 'config.ini'
            config.parent.mkdir(); target = Path(tmp) / 'other'; target.write_text(RAW)
            config.symlink_to(target)
            with self.assertRaises(ValueError): c.configure(env)
            self.assertEqual(target.read_text(), RAW)


if __name__ == '__main__': unittest.main()
