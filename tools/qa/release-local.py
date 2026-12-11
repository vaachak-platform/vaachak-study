#!/usr/bin/env python3
"""Mac-only black-box acceptance of an existing signed S01 APK on the dedicated E Ink AVD."""
import argparse
import importlib.util
import json
import os
from pathlib import Path
import platform
import re
import statistics
import subprocess
import sys
import time
import uuid
import zipfile

sys.dont_write_bytecode = True
import native_goldens as goldens

spec = importlib.util.spec_from_file_location('qa_runner', Path(__file__).with_name('run-local.py'))
qa = importlib.util.module_from_spec(spec)
spec.loader.exec_module(qa)
APP = 'org.vaachak.reader.study'
DEBUG = APP + '.debug'
COMPONENT = APP + '/org.vaachak.reader.study.MainActivity'
SIZE = (1404, 1872)
PROFILE = 'QA-9e291e2a'
GOAL = 'Review chapter one'
SECOND_GOAL = 'Review chapter two'
THEMES = ('Light', 'Dark', 'E Ink')
CATEGORIES = ('General', 'Appearance', 'Library & storage', 'Reading', 'Tutor & Practice',
              'AI & providers', 'Sync & backup', 'About & privacy')
# Load a private policy module for signed release checks. Never mutate the
# shared debug policy imported by qualify-local and combined QA test discovery.
policy_spec = importlib.util.spec_from_file_location('release_policy', Path(__file__).with_name('qualification.py'))
policy = importlib.util.module_from_spec(policy_spec)
policy_spec.loader.exec_module(policy)
policy.APP = APP


def normalized_sha(value):
    result = re.sub(r'[:\s]', '', value).lower()
    if not re.fullmatch(r'[a-f0-9]{64}', result):
        raise ValueError('Expected a 64-digit SHA-256 fingerprint')
    return result


def require(condition, message):
    if not condition:
        raise ValueError(message)


def parse_launch(raw):
    fields = dict(re.findall(r'^([A-Za-z]+):[ \t]*(.*?)\s*$', raw, re.M))
    require(fields.get('Status') == 'ok' and fields.get('Activity') in
            (COMPONENT, APP + '/.MainActivity'), 'Unexpected or failed release launch')
    require(fields.get('TotalTime', '').isdigit() and int(fields['TotalTime']) > 0,
            'Missing positive launch duration')
    require(fields.get('LaunchState') == 'COLD', 'Expected cold process start')
    return int(fields['TotalTime'])


def verify_badging(raw):
    packages = re.findall(r"^package: name='([^']+)'[^\n]*versionName='([^']+)'", raw, re.M)
    require(packages == [(APP, '0.1.0')], 'Unexpected release identity/version')
    require('application-debuggable' not in raw, 'Debuggable APK is not a production candidate')
    require(not re.search(r"^uses-permission[^\n]*['\"]android.permission.INTERNET['\"]", raw, re.M),
            'Unexpected internet permission')


def verify_cert(raw, expected):
    hashes = re.findall(r'^Signer #\d+ certificate SHA-256 digest: ([a-fA-F0-9]+)\s*$', raw, re.M)
    require(len(hashes) == 1 and normalized_sha(hashes[0]) == expected, 'Release signer mismatch')


def verify_archive(path):
    with zipfile.ZipFile(path) as z:
        names = z.namelist()
        require(len(names) == len(set(names)), 'Duplicate APK entries')
        require('assets/adi-registration.properties' not in names, 'Registration challenge in release APK')
        require(z.testzip() is None, 'Corrupt APK entry')


def verify_apk(path, expected, out):
    require(path.is_file() and qa.digest(path) == expected, 'Exact release APK SHA-256 mismatch')
    sidecar = Path(str(path) + '.sha256').read_text().split()
    require(bool(sidecar) and normalized_sha(sidecar[0]) == expected, 'Release checksum sidecar mismatch')
    sdk = Path(os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or
               str(Path.home() / 'Library/Android/sdk')) / 'build-tools/36.0.0'
    cert = normalized_sha(os.environ.get('STUDY_CERT_SHA256', ''))
    raw = qa.output([str(sdk/'apksigner'), 'verify', '--verbose', '--print-certs', str(path)])
    verify_cert(raw, cert)
    (out/'signature.txt').write_text(raw + '\n')
    raw = qa.output([str(sdk/'aapt'), 'dump', 'badging', str(path)])
    verify_badging(raw)
    (out/'badging.txt').write_text(raw + '\n')
    qa.run([str(sdk/'zipalign'), '-c', '-P', '16', '4', str(path)])
    verify_archive(path)
    return cert


def exit_records(raw):
    # AOSP dump records may span multiple lines; reason number is authoritative.
    result = set()
    blocks = re.split(r'(?m)^\s*ApplicationExitInfo\s+#?\d+:', raw)
    for block in blocks[1:]:
        timestamp = re.search(r'\btimestamp=(.*?)\s+pid=(\d+)', block)
        process = re.search(r'\bprocess=([^\s]+)', block)
        reason = re.search(r'\breason=(\d+)', block)
        require(timestamp and process and reason, 'Unrecognized exit-info record format')
        if process[1] == APP or process[1].startswith(APP + ':'):
            result.add((timestamp[1], process[1], int(reason[1]), int(timestamp[2])))
    require(len(blocks) > 1 or 'Historical Process Exit' in raw or
            'ACTIVITY MANAGER PROCESS EXIT INFO (dumpsys activity exit-info)' in raw,
            'Unrecognized exit-info output')
    return result


def event_records(raw):
    # Only exact production package events; exclude the debug package and unrelated apps.
    return {line for line in raw.splitlines()
            if re.search(r'\bam_(anr|crash)\s*:', line)
            and re.search(r'(?<![\w.])' + re.escape(APP) + r'(?=[:,\s\]])', line)}


class Device:
    def __init__(self, serial, allow, out):
        self.serial, self.allow, self.out = serial, allow, out
        self.adb, self.props = qa.target(serial, 'eink', allow)
        self.remote = '/data/local/tmp/vaachak-release-' + uuid.uuid4().hex + '.xml'
        self.tree = None
        self.count = 0
        self.expected_pid = None

    def identity(self):
        require(qa.output(self.adb + ['emu', 'avd', 'name']).splitlines()[0] == qa.PROFILES['eink'][0],
                'Dedicated emulator identity changed')

    def shell(self, *args):
        return qa.output(self.adb + ['shell', *args])

    def installed_hash(self, package):
        paths = self.shell('pm', 'path', package).splitlines()
        require(len(paths) == 1 and paths[0].startswith('package:'), f'Expected one installed base APK: {package}')
        raw = qa.run(self.adb + ['exec-out', 'cat', paths[0][8:]], capture_output=True).stdout
        import hashlib
        return hashlib.sha256(raw).hexdigest()

    def foreground(self):
        self.identity()
        pid = self.shell('pidof', APP)
        require(self.expected_pid is not None and pid == self.expected_pid,
                'Release process changed unexpectedly')
        raw = self.shell('dumpsys', 'activity', 'activities')
        # Prefer topResumedActivity, which identifies the focused activity on API 35.
        lines = [line for line in raw.splitlines() if 'topResumedActivity=' in line]
        if not lines:
            lines = [line for line in raw.splitlines() if 'mResumedActivity' in line]
        packages = set(re.findall(r'\bu\d+\s+([\w.]+)/[\w.$]+', '\n'.join(lines)))
        if packages != {APP}:
            (self.out/'foreground-failure.txt').write_text('\n'.join(lines)+'\n')
            raise ValueError('Unexpected foreground activity: '+(', '.join(sorted(packages)) or 'unknown'))

    def dump(self):
        # Retry only the observation, never an input action or a foreground switch.
        self.count += 1
        stem = f'ui-{self.count:03d}'
        for attempt in range(1, 4):
            self.foreground()
            raw = ''
            response = ''
            try:
                self.shell('rm', '-f', self.remote)
                response = self.shell('uiautomator', 'dump', self.remote)
                require(self.remote in response and 'ERROR' not in response.upper(), 'UIAutomator dump failed')
                raw = qa.output(self.adb + ['exec-out', 'cat', self.remote])
                tree = policy.nodes(raw)
            except (OSError, ValueError, subprocess.SubprocessError, policy.ET.ParseError) as exc:
                # Keep failed diagnostics, including empty/malformed XML, on the dedicated AVD.
                (self.out/f'{stem}-attempt-{attempt}.xml').write_text(raw)
                (self.out/f'{stem}-attempt-{attempt}.txt').write_text(response+'\n'+str(exc)+'\n')
                self.foreground()
                if attempt == 3:
                    raise ValueError('Study accessibility hierarchy unavailable after 3 observations') from exc
                time.sleep(0.5)
                continue
            self.foreground()
            self.tree = tree
            for parent in list(tree.iter()):
                for child in list(parent):
                    if child.tag == 'node' and child.get('package') != APP:
                        parent.remove(child)
            (self.out/f'{stem}.xml').write_text(policy.ET.tostring(tree, encoding='unicode')+'\n')
            return tree

    def input(self, *args):
        self.foreground()
        self.shell('input', *args)

    def wait(self, label, attempts=5):
        for _ in range(attempts):
            if policy.has_label(self.dump(), label, SIZE):
                return
            time.sleep(0.5)
        raise ValueError(f'Missing visible release screen marker: {label}')

    def click(self, label, marker):
        # Use fresh hierarchy; selected controls are not required to be clickable.
        self.dump()
        x, y = policy.action(self.tree, label, SIZE)
        self.input('tap', str(x), str(y))
        time.sleep(0.5)
        self.wait(marker)

    def nav(self, label):
        marker = policy.SCREENS[label]
        self.dump()
        if label != 'Settings' and policy.has_label(self.tree, marker, SIZE):
            policy.selected_navigation(self.tree, label, SIZE)
            return
        self.click(label, marker)
        if label != 'Settings':
            policy.selected_navigation(self.tree, label, SIZE)

    def field(self, text):
        require(re.fullmatch(r'[A-Za-z0-9 -]+', text) is not None, 'Unsafe synthetic input')
        self.dump()
        nodes = [n for n in self.tree.iter('node') if n.get('package') == APP and
                 n.get('class') == 'android.widget.EditText' and n.get('enabled') == 'true']
        require(len(nodes) == 1, 'Expected one enabled release text editor')
        l,t,r,b = policy.bounds(nodes[0], SIZE)
        self.input('tap', str((l+r)//2), str((t+b)//2))
        # Fixtures always enter empty fields. Never overwrite arbitrary existing profile/goal data.
        self.input('text', text.replace(' ', '%s'))
        self.wait(text)
        # Do not send Back: the keyboard may already be hidden. The caller
        # validates the visible Create profile / Save goal control before tapping.

    def profile(self):
        self.click('Switch profile', 'Local profiles')

    def create(self):
        self.profile()
        self.field(PROFILE)
        self.click('Create profile', f'Offline · Active profile: {PROFILE}')

    def switch(self, name):
        self.profile()
        self.click('Switch to ' + name, 'Offline · Active profile: ' + name)
        self.nav('Today')

    def goal(self, value):
        self.nav('Today')
        self.wait('Saved goal: None')
        self.field(value)
        self.click('Save goal', 'Saved goal: ' + value)
        self.nav('Library')
        self.nav('Today')
        self.wait('Saved goal: ' + value)

    def theme(self, name):
        self.nav('Settings')
        # Appearance is an inactive category after Settings navigation resets to General.
        self.click('Appearance', 'E Ink uses monochrome high contrast. Adjustable sharpness is planned for a later release.')
        if not policy.has_label(self.tree, name + ' (selected)', SIZE):
            self.click(name, name + ' (selected)')
        self.nav('Today')

    def categories(self):
        self.nav('Settings')
        self.wait('Local profiles')
        self.wait('Offline mode: enforced. This build has no internet permission.')
        # General is already selected; other seven must navigate to the exact detail marker.
        for name in CATEGORIES[1:]:
            marker = ('E Ink uses monochrome high contrast. Adjustable sharpness is planned for a later release.'
                      if name == 'Appearance' else 'Vaachak Study 0.1.0 — engineering foundation'
                      if name == 'About & privacy' else name + ' controls are not available in the S01 foundation build.')
            self.click(name, marker)
        self.click('General', 'Local profiles')
        self.nav('Today')

    def screenshot(self, name):
        self.foreground()
        raw = qa.run(self.adb + ['exec-out', 'screencap', '-p'], capture_output=True).stdout
        path = self.out / (name + '.png')
        path.write_bytes(raw)
        self.foreground()
        with goldens.read_rgb(path, SIZE):
            pass
        return path

    def stable_frame(self, name):
        # Match the approved baseline only after two consecutive application-identical samples.
        # Do not wait for equality with the golden itself; a stable regression must fail.
        a, b = self.out/'sample-a.png', self.out/'sample-b.png'
        Image, ImageChops = goldens.require_pillow()
        box = (0, 42, SIZE[0], SIZE[1]-42)
        try:
            self.screenshot('sample-a')
            for _ in range(6):
                time.sleep(0.5)
                self.screenshot('sample-b')
                with goldens.read_rgb(a, SIZE) as im1, goldens.read_rgb(b, SIZE) as im2:
                    stable = ImageChops.difference(im1.crop(box), im2.crop(box)).getbbox() is None
                if stable:
                    b.replace(self.out/(name+'.png'))
                    return
                b.replace(a)
            # Preserve final nonstable evidence, and fail rather than selecting a convenient frame.
            a.replace(self.out/(name+'-unstable.png'))
            raise ValueError('Application pixels did not stabilize: ' + name)
        finally:
            a.unlink(missing_ok=True)
            b.unlink(missing_ok=True)

    def capture_theme(self, name):
        for label in ('Today', 'Library', 'Notes', 'Tutor', 'Practice', 'Settings'):
            self.nav(label)
            self.stable_frame(label.lower()+'-'+name)

    def launch(self, label):
        self.identity()
        self.expected_pid = None
        self.shell('am', 'force-stop', APP)
        time.sleep(1)
        raw = self.shell('am', 'start', '-W', '-n', COMPONENT)
        (self.out/(label+'.txt')).write_text(raw+'\n')
        duration = parse_launch(raw)
        self.expected_pid = self.shell('pidof', APP)
        require(re.fullmatch(r'\d+', self.expected_pid), 'Expected one release process')
        self.wait(policy.SCREENS['Today'])
        return duration

    def exits(self, name):
        raw = self.shell('dumpsys', 'activity', 'exit-info', APP)
        # Persist only package-specific records and header. No global log collection.
        records = exit_records(raw)
        (self.out/(name+'.json')).write_text(json.dumps(sorted(records), indent=2)+'\n')
        return records

    def events(self, name):
        raw = qa.output(self.adb + ['logcat','-b','events','-d','-v','epoch','-s','am_anr:I','am_crash:I','*:S'])
        records = event_records(raw)
        (self.out/(name+'.txt')).write_text('\n'.join(sorted(records))+'\n')
        return records


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial', required=True)
    parser.add_argument('--apk', required=True, type=Path)
    parser.add_argument('--apk-sha256', required=True)
    parser.add_argument('--allow-other-devices', action='store_true')
    parser.add_argument('--reset-release-data', required=True, action='store_true',
                        help='Explicit permission to erase ONLY production Study data on the dedicated E Ink AVD')
    args = parser.parse_args()
    require(platform.system() == 'Darwin' and not os.getenv('CI'), 'Mac owner-side execution only')
    apk = args.apk.expanduser().resolve(strict=True)
    expected = normalized_sha(args.apk_sha256)
    design = qa.verify_design(qa.ROOT)
    baseline = goldens.verify(qa.ROOT)
    goldens.require_pillow()
    out = Path.home()/'Downloads/vaachak-study-qa'/(time.strftime('%Y%m%d-%H%M%S')+'-release-eink')
    out.mkdir(parents=True, exist_ok=False)
    result = {'status': 'FAIL', 'scope': 'exact signed APK black-box synthetic-data portrait E Ink AVD',
              'apk_sha256': expected, 'design_contract_sha256': design,
              'native_baseline_sha256': goldens.APPROVED_SHA256, 'serial': args.serial,
              'library_closure_overlay_sha256': goldens.LIBRARY_CLOSURE_SHA256,
              'ux02_overlay_sha256': goldens.ux02_goldens.MANIFEST_SHA256,
              'checks': {}, 'physical_device': 'NOT_TESTED', 'release_performance': 'OBSERVATIONAL_ONLY'}
    d = None
    def passed(name):
        result['checks'][name] = 'PASS'
        print(name + ': PASS', flush=True)
    try:
        result['qa_checkout_sha256'] = qa.source_id()
        result['certificate_sha256'] = verify_apk(apk, expected, out)
        passed('artifact_signature_identity')
        d = Device(args.serial, args.allow_other_devices, out)
        result['runtime'] = d.props
        for key, value in [('accelerometer_rotation','0'), ('user_rotation','0')]:
            require(d.shell('settings','get','system',key) == value, 'Lock E Ink AVD to portrait first')
        # Require the existing debug installation to verify coexistence without installing/rebuilding it.
        debug_before = d.installed_hash(DEBUG)
        result['debug_apk_sha256'] = debug_before
        d.identity()
        qa.run(d.adb+['install','-r',str(apk)], timeout=120)
        require(d.installed_hash(APP) == expected, 'Installed release APK differs from signed candidate')
        d.identity()
        require(d.shell('pm','clear',APP) == 'Success', 'Production fixture data reset failed')
        result['cold_ms'] = []
        # Record exit history after reset, before test launches. Force stops are expected.
        before = d.exits('exit-before')
        before_events = d.events('events-before')
        for i in range(5):
            result['cold_ms'].append(d.launch(f'cold-{i+1}'))
        result['cold_median_ms'] = statistics.median(result['cold_ms'])
        result['cold_max_ms'] = max(result['cold_ms'])
        raw = d.shell('dumpsys','meminfo',APP)
        (out/'memory.txt').write_text(raw+'\n')
        pss = re.search(r'\bTOTAL PSS:\s*(\d+)',raw)
        require(pss and int(pss[1]) > 0,'Missing release memory observation')
        result['startup_pss_kib'] = int(pss[1])
        passed('install_launch_and_measurements')
        policy.check_navigation(d.tree,SIZE,True)
        d.categories()
        passed('eight_settings_categories')
        d.create()
        d.theme('System')
        passed('system_appearance')
        for theme in THEMES:
            d.theme(theme)
            if theme == 'E Ink':
                d.goal(GOAL)
            d.capture_theme(theme.lower().replace(' ','') if theme != 'E Ink' else 'eink')
            passed('screens_'+theme)
        report = goldens.compare(qa.ROOT,out,'eink',baseline,include_library=False)
        result['native_golden_comparison'] = report['status']
        result['checks']['18_exact_native_screens'] = report['status']
        print('18_exact_native_screens: '+report['status'], flush=True)
        d.switch('Default')
        d.wait('Saved goal: None')
        d.goal(SECOND_GOAL)
        d.switch(PROFILE)
        d.wait('Saved goal: '+GOAL)
        d.launch('persistence-restart')
        d.wait('Offline · Active profile: '+PROFILE)
        d.wait('Saved goal: '+GOAL)
        d.switch('Default')
        d.wait('Saved goal: '+SECOND_GOAL)
        d.switch(PROFILE)
        d.wait('Saved goal: '+GOAL)
        d.nav('Settings')
        d.click('Appearance','E Ink (selected)')
        passed('profile_goal_isolation_persistence_and_theme')
        d.nav('Today')
        after = d.exits('exit-after')
        bad = sorted(r for r in after-before if r[2] in (4,5,6))
        result['new_crash_anr_exit_records'] = bad
        require(not bad,'New release crash/native crash/ANR exit record')
        new_events = sorted(d.events('events-after') - before_events)
        result['new_crash_anr_events'] = new_events
        require(not new_events, 'New production crash or ANR event')
        passed('no_new_crash_anr_records_or_events')
        d.identity()
        qa.target(args.serial,'eink',args.allow_other_devices)
        require(d.installed_hash(DEBUG) == debug_before,'Debug APK coexistence identity changed')
        require(d.installed_hash(APP) == expected and qa.digest(apk) == expected,'Release APK changed during test')
        goldens.verify(qa.ROOT)
        require(qa.source_id() == result['qa_checkout_sha256'], 'QA checkout changed during acceptance')
        passed('exact_apk_and_debug_coexistence')
        require(report['status'] == 'PASS','Release native visual regression; inspect visual-comparison.json and visual-diffs')
        result['status'] = 'PASS'
    except Exception as exc:
        result['error'] = str(exc)
        if d is not None:
            try:
                d.identity()
                d.exits('exit-failure')
                d.events('events-failure')
                result['failure_pid'] = d.shell('pidof', APP)
            except Exception as diagnostic:
                result['diagnostic_warning'] = str(diagnostic)
        raise
    finally:
        if d is not None:
            try:
                d.identity()
                d.shell('rm','-f',d.remote)
            except Exception as exc:
                result['cleanup_warning'] = str(exc)
        (out/'release-acceptance.json').write_text(json.dumps(result,indent=2)+'\n')
        files = {p.relative_to(out).as_posix():qa.digest(p) for p in sorted(out.rglob('*')) if p.is_file()}
        (out/'evidence-sha256.json').write_text(json.dumps(files,indent=2)+'\n')
        print(f"{result['status']}: {out}")


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, KeyError, subprocess.SubprocessError, zipfile.BadZipFile) as exc:
        sys.exit(f'STOP: {exc}')
