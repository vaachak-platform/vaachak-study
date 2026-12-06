#!/usr/bin/env python3
"""R9 pure policy, accessibility and restoration regressions; no adb calls."""
import importlib.util
from pathlib import Path
import tempfile
import unittest
from unittest.mock import Mock
import sys

sys.dont_write_bytecode = True
import qualification as q

spec = importlib.util.spec_from_file_location('qualify', Path(__file__).with_name('qualify-local.py'))
qualify = importlib.util.module_from_spec(spec)
spec.loader.exec_module(qualify)


def launches(values, state):
    return [{'total_ms': v, 'launch_state': state} for v in values]


def gfx(frames, jank, stamp=123):
    return f'Stats since: {stamp}ns\nTotal frames rendered: {frames}\nJanky frames: {jank}\n'


def node(text='', bounds='[0,0][100,100]', clickable='true', package=q.APP, extra=''):
    return (f'<node package="{package}" text="{text}" bounds="{bounds}" '
            f'clickable="{clickable}" enabled="true">{extra}</node>')


class PolicyTests(unittest.TestCase):
    def setUp(self):
        self.cold = launches([1203, 1358, 1146, 1190, 1237], 'COLD')
        self.hot = launches([157, 130, 127, 355, 123], 'HOT')

    def test_observed_budget(self):
        result = q.startup_budgets(self.cold, self.hot, 80055)
        self.assertEqual(result['status'], 'PASS')
        self.assertEqual(result['checks']['cold_median_ms']['observed'], 1203)
        self.assertEqual(result['checks']['hot_max_ms']['observed'], 355)

    def test_budget_failure(self):
        self.cold[0]['total_ms'] = 2501
        self.assertEqual(q.startup_budgets(self.cold, self.hot, 80055)['status'], 'FAIL')
        self.assertEqual(q.startup_budgets(self.cold, self.hot, 130000)['checks']['pss_kib']['status'], 'FAIL')

    def test_bad_samples(self):
        for values in (self.cold[:-1], launches([1]*5, 'HOT'), launches([0]*5, 'COLD')):
            with self.assertRaises(ValueError):
                q.startup_budgets(values, self.hot, 80055)
        with self.assertRaises(ValueError):
            q.startup_budgets(self.cold, self.hot, 0)

    def test_frame_delta(self):
        result = q.frame_delta(gfx(9, 8), gfx(129, 20))
        self.assertEqual((result['frames'], result['janky_frames'], result['jank_percent']), (120, 12, 10))
        self.assertEqual(result['status'], 'REVIEW_REQUIRED')
        self.assertEqual(q.frame_delta(gfx(9, 8), gfx(18, 16))['status'], 'INSUFFICIENT_SAMPLE')

    def test_frame_fail_closed(self):
        for bad in (gfx(8, 7), gfx(9, 8), gfx(20, 2), gfx(20, 20), gfx(20, 9, 124), ''):
            with self.assertRaises(ValueError):
                q.frame_delta(gfx(9, 8), bad)

    def test_tree_action_ancestor(self):
        tree = q.nodes('<hierarchy>' + node(extra=node('Library', clickable='false')) + '</hierarchy>')
        self.assertEqual(q.action(tree, 'Library', (1404, 1872)), (50, 50))
        self.assertTrue(q.has_label(tree, 'Library', (1404, 1872)))

    def test_tree_ambiguity_and_tiny_bounds(self):
        for fragment in (node('Library')*2, node('Library', bounds='[0,0][20,20]'),
                         node('Library', bounds='[0,0][2000,2000]'), node('Notes')):
            with self.assertRaises(ValueError):
                q.action(q.nodes('<hierarchy>'+fragment+'</hierarchy>'), 'Library', (1404, 1872))

    def test_non_app_rejected(self):
        with self.assertRaises(ValueError):
            q.nodes('<hierarchy>'+node('Library', package='other')+'</hierarchy>')
        tree = q.nodes('<hierarchy>'+node('Notes')+node('Library', package='other')+'</hierarchy>')
        self.assertFalse(q.has_label(tree, 'Library', (1404, 1872)))

    def test_merged_label(self):
        tree = q.nodes('<hierarchy>'+node('Appearance, Theme and display, ›')+'</hierarchy>')
        self.assertEqual(q.action(tree, 'Appearance', (1404, 1872)), (50, 50))

    def test_navigation_geometry(self):
        parts = [node('Today', bounds='[0,100][100,200]', clickable='false').replace(
            'enabled="true"', 'enabled="true" selected="true" focusable="true"')]
        parts += [node(label, bounds=f'[0,{200+i*100}][100,{300+i*100}]')
                  for i, label in enumerate(('Library', 'Notes', 'Tutor', 'Practice'))]
        parts += [node('Settings'), node('Switch profile')]
        tree = q.nodes('<hierarchy>'+''.join(parts)+'</hierarchy>')
        q.check_navigation(tree, (1404, 1872), True)
        with self.assertRaises(ValueError):
            q.check_navigation(tree, (1404, 1872), False)

    def test_selected_tab_observed_hierarchy(self):
        # Reduced fixture from R9 ui-068.xml: separate heading and selected tab.
        heading = node('Today', bounds='[28,172][155,228]', clickable='false')
        tab = node(bounds='[0,1703][196,1816]', clickable='false', extra=node(
            'Today', bounds='[56,1760][140,1797]', clickable='false')).replace(
                'enabled="true"', 'enabled="true" selected="true" focusable="true"', 1)
        tree = q.nodes('<hierarchy>' + heading + tab + '</hierarchy>')
        self.assertEqual(q.selected_navigation(tree, 'Today', (1404, 1872)), (98, 1759))
        with self.assertRaisesRegex(ValueError, 'enabled clickable'):
            q.action(tree, 'Today', (1404, 1872))

    def test_selected_tab_invalid_states(self):
        valid = node('Today', clickable='false').replace(
            'enabled="true"', 'enabled="true" selected="true" focusable="true"')
        invalid = (valid.replace('selected="true"', 'selected="false"'),
                   valid.replace('enabled="true"', 'enabled="false"'),
                   valid.replace('focusable="true"', 'focusable="false"'),
                   valid.replace('[100,100]', '[20,20]'),
                   valid.replace('[100,100]', '[2000,2000]'), valid + valid)
        for fragment in invalid:
            with self.subTest(fragment=fragment), self.assertRaises(ValueError):
                q.selected_navigation(q.nodes('<hierarchy>' + fragment + '</hierarchy>'),
                                      'Today', (1404, 1872))

    def test_selected_tab_does_not_waive_other_actions(self):
        parts = [node('Today', bounds='[0,1703][196,1816]', clickable='false').replace(
            'enabled="true"', 'enabled="true" selected="true" focusable="true"')]
        parts += [node(label, bounds=f'[{196*i},1703][{196*(i+1)},1816]')
                  for i, label in enumerate(('Library', 'Notes', 'Tutor', 'Practice'), 1)]
        parts += [node('Settings'), node('Switch profile')]
        raw = ''.join(parts)
        q.check_navigation(q.nodes('<hierarchy>' + raw + '</hierarchy>'), (1404, 1872), False)
        invalid = raw.replace('text="Library" bounds="[196,1703][392,1816]" clickable="true"',
                              'text="Library" bounds="[196,1703][392,1816]" clickable="false"')
        self.assertNotEqual(raw, invalid)
        with self.assertRaisesRegex(ValueError, 'Library'):
            q.check_navigation(q.nodes('<hierarchy>' + invalid + '</hierarchy>'), (1404, 1872), False)

    def test_restoration_after_failure(self):
        device = qualify.Device.__new__(qualify.Device)
        settings = {'font_scale': 'null', 'accelerometer_rotation': '1', 'user_rotation': '0'}
        original = settings.copy()
        def command(*args):
            if args[1] == 'get': return settings[args[3]]
            if args[1] == 'put': settings[args[3]] = args[4]
            if args[1] == 'delete': settings[args[3]] = 'null'
            return ''
        device.command = command
        device.check_identity = Mock()
        with tempfile.TemporaryDirectory() as folder:
            device.out = Path(folder)
            with self.assertRaisesRegex(RuntimeError, 'test failure'):
                with device.adaptive_settings():
                    settings.update(font_scale='1.5', accelerometer_rotation='0', user_rotation='1')
                    raise RuntimeError('test failure')
            self.assertEqual(settings, original)
            self.assertTrue((device.out/'settings-restoration.json').is_file())

    def test_cycle_order(self):
        device = qualify.Device.__new__(qualify.Device)
        device.click = Mock()
        device.cycle()
        self.assertEqual([c.args for c in device.click.call_args_list], list(q.SCREENS.items()))


if __name__ == '__main__':
    unittest.main()
