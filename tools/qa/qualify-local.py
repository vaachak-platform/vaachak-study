#!/usr/bin/env python3
"""Mac-only R9 diagnostic: exact candidate, launch budgets, warmed navigation, adaptive smoke."""
import argparse
import importlib.util
import json
import os
from pathlib import Path
import platform
import re
import struct
import subprocess
import sys
import time
import uuid
from contextlib import contextmanager

sys.dont_write_bytecode = True
import qualification as policy

spec = importlib.util.spec_from_file_location('perf', Path(__file__).with_name('measure-local.py'))
perf = importlib.util.module_from_spec(spec)
spec.loader.exec_module(perf)
qa = perf.qa
PORTRAIT = (1404, 1872)
LANDSCAPE = (1872, 1404)


class Device:
    def __init__(self, serial, allow, out):
        self.serial, self.allow, self.out = serial, allow, out
        self.adb, self.props = qa.target(serial, 'eink', allow)
        self.remote = '/data/local/tmp/vaachak-qa-' + uuid.uuid4().hex + '.xml'
        self.size = PORTRAIT
        self.tree = None
        self.count = 0

    def check_identity(self):
        if qa.output(self.adb + ['emu', 'avd', 'name']).splitlines()[0] != qa.PROFILES['eink'][0]:
            raise ValueError('Dedicated E Ink AVD identity changed')

    def command(self, *args):
        return qa.output(self.adb + ['shell', *args])

    def launch(self, label):
        raw = self.command('am', 'start', '-W', '-n', perf.COMPONENT)
        (self.out / f'{label}.txt').write_text(raw + '\n')
        return perf.parse_start(raw)

    def dump(self):
        self.command('rm', '-f', self.remote)
        response = self.command('uiautomator', 'dump', self.remote)
        if self.remote not in response or 'ERROR' in response.upper():
            raise ValueError('Accessibility dump failed')
        raw = qa.output(self.adb + ['exec-out', 'cat', self.remote])
        self.tree = policy.nodes(raw)
        self.count += 1
        # Save only the dedicated Study window hierarchy, not unrelated app nodes.
        for parent in list(self.tree.iter()):
            for child in list(parent):
                if child.tag == 'node' and child.get('package') != qa.APP:
                    parent.remove(child)
        (self.out / f'ui-{self.count:03d}.xml').write_text(
            policy.ET.tostring(self.tree, encoding='unicode') + '\n')
        return self.tree

    def wait_label(self, label, attempts=4):
        for _ in range(attempts):
            if policy.has_label(self.dump(), label, self.size):
                return
            time.sleep(0.5)
        raise ValueError(f'Expected visible screen marker: {label}')

    def click(self, label, marker):
        x, y = policy.action(self.tree, label, self.size)
        self.command('input', 'tap', str(x), str(y))
        time.sleep(0.5)
        self.wait_label(marker)

    def cycle(self):
        for label, marker in policy.SCREENS.items():
            self.click(label, marker)

    def pid(self):
        raw = self.command('pidof', qa.APP)
        if not re.fullmatch(r'\d+', raw):
            raise ValueError('Expected exactly one Study process')
        return raw

    def gfx(self, label):
        raw = self.command('dumpsys', 'gfxinfo', qa.APP)
        (self.out / f'{label}.txt').write_text(raw + '\n')
        return raw

    def memory(self, label):
        raw = self.command('dumpsys', 'meminfo', qa.APP)
        (self.out / f'{label}.txt').write_text(raw + '\n')
        return perf.parse_memory(raw)

    def screenshot(self, label=None):
        raw = qa.run(self.adb + ['exec-out', 'screencap', '-p'], capture_output=True).stdout
        if len(raw) < 33 or raw[:8] != b'\x89PNG\r\n\x1a\n' or raw[12:16] != b'IHDR':
            raise ValueError('Invalid screenshot')
        if label:
            (self.out / f'{label}.png').write_bytes(raw)
        return struct.unpack('>II', raw[16:24])

    def wait_size(self, size):
        for _ in range(15):
            if self.screenshot() == size:
                self.size = size
                return
            time.sleep(1)
        raise ValueError(f'Orientation did not reach {size}')

    @contextmanager
    def adaptive_settings(self):
        keys = ('font_scale', 'accelerometer_rotation', 'user_rotation')
        saved = {k: self.command('settings', 'get', 'system', k) for k in keys}
        for k, v in saved.items():
            if v != 'null' and not re.fullmatch(r'\d+(\.\d+)?', v):
                raise ValueError(f'Unexpected saved setting: {k}')
        (self.out / 'original-settings.json').write_text(json.dumps(saved, indent=2) + '\n')
        try:
            yield
        finally:
            self.check_identity()
            errors = []
            for k in ('font_scale', 'user_rotation', 'accelerometer_rotation'):
                try:
                    if saved[k] == 'null':
                        self.command('settings', 'delete', 'system', k)
                    else:
                        self.command('settings', 'put', 'system', k, saved[k])
                    if self.command('settings', 'get', 'system', k) != saved[k]:
                        raise ValueError(f'Setting restore mismatch: {k}')
                except Exception as exc:
                    errors.append(str(exc))
            (self.out / 'settings-restoration.json').write_text(json.dumps(
                {'status': 'FAIL' if errors else 'PASS', 'errors': errors}, indent=2) + '\n')
            if errors:
                raise ValueError('AVD settings restoration incomplete; inspect original-settings.json')

    def adaptive_case(self, label, scale, rotation, size, wide):
        self.check_identity()
        self.command('settings', 'put', 'system', 'accelerometer_rotation', '0')
        self.command('settings', 'put', 'system', 'user_rotation', str(rotation))
        self.command('settings', 'put', 'system', 'font_scale', str(scale))
        self.wait_size(size)
        if float(self.command('settings', 'get', 'system', 'font_scale')) != scale:
            raise ValueError('Font scale not applied')
        # Restart only the debug app so the configuration is loaded on launch.
        self.command('am', 'force-stop', qa.APP)
        self.launch(f'{label}-launch')
        self.wait_label('Your next study session')
        policy.check_navigation(self.tree, size, wide)
        self.cycle()
        if self.screenshot(f'{label}-today') != size:
            raise ValueError('Unexpected Today screenshot geometry')
        self.click('Settings', policy.SCREENS['Settings'])
        self.click('Appearance', 'System (selected)')
        if policy.has_label(self.tree, 'All settings', size) == wide:
            raise ValueError('Unexpected Settings drill-down versus split-pane state')
        if self.screenshot(f'{label}-appearance') != size:
            raise ValueError('Unexpected Settings screenshot geometry')
        self.click('Today', policy.SCREENS['Today'])
        return {'case': label, 'font_scale': scale, 'rotation': rotation, 'size': list(size),
                'settings_layout': 'split' if wide else 'drill-down', 'status': 'PASS',
                'scope': 'reachable labeled controls and screen markers; manual clipping review pending'}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--profile', choices=['eink'], default='eink')
    parser.add_argument('--serial', required=True)
    parser.add_argument('--receipt', type=Path, required=True)
    parser.add_argument('--allow-other-devices', action='store_true')
    parser.add_argument('--reset-debug-data', action='store_true', required=True)
    args = parser.parse_args()
    if platform.system() != 'Darwin' or os.getenv('CI'):
        raise ValueError('Mac owner-side execution only')
    receipt = json.loads(args.receipt.read_text())
    design = qa.verify_design(qa.ROOT)
    qa.native_goldens.verify(qa.ROOT)
    if (receipt.get('status'), receipt.get('profile'), receipt.get('native_golden_comparison'),
        receipt.get('design_contract_sha256'), receipt.get('native_baseline_sha256')) != (
            'PASS', 'eink', 'PASS', design, qa.native_goldens.APPROVED_SHA256):
        raise ValueError('Fresh passing E Ink golden receipt required')
    if receipt.get('ux02_overlay_sha256') != qa.native_goldens.ux02_goldens.MANIFEST_SHA256:
        raise ValueError('Fresh passing UX02 overlay receipt required')
    if receipt.get('integrated_reader_overlay_sha256') != qa.native_goldens.INTEGRATED_SHA256:
        raise ValueError('Current integrated reader overlay receipt required')
    if receipt.get('library_closure_overlay_sha256') != qa.native_goldens.LIBRARY_CLOSURE_SHA256:
        raise ValueError('Current S02.6 library closure overlay receipt required')
    if receipt.get('epub_overlay_sha256') != qa.native_goldens.EPUB_SHA256:
        raise ValueError('Fresh passing S02.4 overlay receipt required')
    if (receipt.get('reader_baseline_sha256'), receipt.get('reader_golden_comparison')) != (
            qa.native_goldens.READER_SHA256, 'PASS'):
        raise ValueError('Fresh passing E Ink reader golden receipt required')
    apk = qa.ROOT / 'study/build/outputs/apk/debug/study-debug.apk'
    fingerprint = qa.digest(apk)
    source = qa.source_id()
    if fingerprint != receipt.get('tested_apk_sha256') or source != receipt.get('source_sha256'):
        raise ValueError('Candidate differs from passing QA receipt; run routine QA first')
    out = Path.home() / 'Downloads/vaachak-study-qa' / (time.strftime('%Y%m%d-%H%M%S') + '-qual-eink')
    out.mkdir(parents=True, exist_ok=False)
    result = {'status': 'FAIL', 'scope': 'debug AVD diagnostic; not release qualification',
              'apk_sha256': fingerprint, 'source_sha256': source, 'qa_run_id': receipt['qa_run_id'],
              'cold': [], 'hot': [], 'adaptive': []}
    device = None
    try:
        device = Device(args.serial, args.allow_other_devices, out)
        result['runtime'] = device.props
        result['host'] = {'machine': platform.machine(), 'macos': platform.mac_ver()[0]}
        if device.screenshot() != PORTRAIT:
            raise ValueError('Begin on the unlocked portrait E Ink emulator')
        qa.run(device.adb + ['install', '-r', str(apk)], timeout=120)
        qa.verify_installed(device.adb, fingerprint)
        if device.command('pm', 'clear', qa.APP) != 'Success':
            raise ValueError('Debug data reset failed')
        device.launch('initial-unmeasured')
        for i in range(5):
            device.check_identity()
            device.command('am', 'force-stop', qa.APP)
            time.sleep(1)
            result['cold'].append(device.launch(f'cold-{i+1}'))
            time.sleep(1)
            device.command('input', 'keyevent', 'KEYCODE_HOME')
            time.sleep(1)
            result['hot'].append(device.launch(f'hot-{i+1}'))
            time.sleep(1)
        result['startup_pss_kib'] = device.memory('startup-memory')
        result['startup_budgets'] = policy.startup_budgets(result['cold'], result['hot'], result['startup_pss_kib'])
        print('Startup budgets:', result['startup_budgets']['status'], flush=True)
        device.wait_label(policy.SCREENS['Today'])
        # Warm every destination, then take a counter snapshot in the same process.
        device.cycle()
        pid = device.pid()
        before = device.gfx('navigation-before')
        for i in range(10):
            device.check_identity()
            device.cycle()
            print(f'Warmed navigation cycle {i+1}/10', flush=True)
        after = device.gfx('navigation-after')
        if device.pid() != pid:
            raise ValueError('Study process changed during navigation workload')
        result['navigation'] = dict(policy.frame_delta(before, after), transitions=60, pid=pid)
        result['navigation_pss_kib'] = device.memory('navigation-memory')
        # Scope CPU evidence to this package. Never save full device CPU lists.
        cpu = device.command('dumpsys', 'cpuinfo')
        (out / 'cpu-study-only.txt').write_text('\n'.join(
            line for line in cpu.splitlines() if re.search(r'/' + re.escape(qa.APP) + r'(?=[:\s]|$)', line)) + '\n')
        with device.adaptive_settings():
            for case in [('portrait-large', 1.5, 0, PORTRAIT, False),
                         ('landscape-normal', 1.0, 1, LANDSCAPE, True),
                         ('landscape-large', 1.5, 1, LANDSCAPE, True)]:
                result['adaptive'].append(device.adaptive_case(*case))
                print('Adaptive smoke:', case[0], 'PASS', flush=True)
        device.wait_size(PORTRAIT)
        qa.target(args.serial, 'eink', args.allow_other_devices)
        qa.verify_installed(device.adb, fingerprint)
        if qa.source_id() != source or qa.digest(apk) != fingerprint:
            raise ValueError('Candidate changed during qualification')
        if result['startup_budgets']['status'] != 'PASS':
            raise ValueError('Provisional startup/memory investigation budget exceeded')
        result['status'] = 'MEASURED'
    except Exception as exc:
        result['error'] = str(exc)
        raise
    finally:
        if device is not None:
            try:
                device.check_identity()
                device.command('rm', '-f', device.remote)
            except Exception as exc:
                result['cleanup_warning'] = str(exc)
        (out / 'qualification.json').write_text(json.dumps(result, indent=2) + '\n')
        print(f"{result['status']}: {out}")


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, KeyError, subprocess.SubprocessError) as exc:
        sys.exit(f'STOP: {exc}')
