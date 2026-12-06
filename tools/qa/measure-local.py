#!/usr/bin/env python3
"""Owner-side debug startup/resume, gfxinfo and PSS observations on a dedicated AVD."""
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

sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location('qa_runner', Path(__file__).with_name('run-local.py'))
qa = importlib.util.module_from_spec(spec)
spec.loader.exec_module(qa)
COMPONENT = qa.APP + '/org.vaachak.reader.study.MainActivity'


def parse_start(raw):
    fields = dict(re.findall(r'^([A-Za-z]+):\s*(.*?)\s*$', raw, re.M))
    if fields.get('Status') != 'ok' or not fields.get('TotalTime', '').isdigit():
        raise ValueError('Missing successful am start -W timing')
    if fields.get('Activity') not in (COMPONENT, qa.APP + '/.MainActivity'):
        raise ValueError('Unexpected launched activity')
    return {'total_ms': int(fields['TotalTime']), 'launch_state': fields.get('LaunchState', 'NOT_REPORTED'),
            'wait_ms': int(fields['WaitTime']) if fields.get('WaitTime', '').isdigit() else None}


def parse_memory(raw):
    match = re.search(r'\bTOTAL PSS:\s*(\d+)', raw)
    if not match:
        raise ValueError('Missing TOTAL PSS in meminfo')
    return int(match[1])


def parse_frames(raw):
    total = re.search(r'^Total frames rendered:\s*(\d+)', raw, re.M)
    jank = re.search(r'^Janky frames:\s*(\d+)', raw, re.M)
    if not total or not jank or int(total[1]) == 0 or int(jank[1]) > int(total[1]):
        raise ValueError('Missing usable gfxinfo summary')
    return {'frames': int(total[1]), 'janky_frames': int(jank[1])}


def summarize(items):
    values = [item['total_ms'] for item in items]
    return {'samples_ms': values, 'median_ms': statistics.median(values), 'max_ms': max(values)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--profile', choices=qa.PROFILES, required=True)
    parser.add_argument('--serial', required=True)
    parser.add_argument('--receipt', type=Path, required=True)
    parser.add_argument('--allow-other-devices', action='store_true')
    parser.add_argument('--reset-debug-data', action='store_true', required=True)
    args = parser.parse_args()
    if platform.system() != 'Darwin' or os.getenv('CI'):
        raise ValueError('Mac owner-side execution only')
    receipt = json.loads(args.receipt.read_text())
    if (receipt.get('status'), receipt.get('profile'), receipt.get('native_golden_comparison')) != (
            'PASS', args.profile, 'PASS'):
        raise ValueError('A passing R8 QA receipt for this profile is required')
    apk = qa.ROOT / 'study/build/outputs/apk/debug/study-debug.apk'
    fingerprint = qa.digest(apk)
    if fingerprint != receipt.get('tested_apk_sha256') or qa.source_id() != receipt.get('source_sha256'):
        raise ValueError('Candidate differs from passing QA receipt')
    adb, props = qa.target(args.serial, args.profile, args.allow_other_devices)
    out = Path.home() / 'Downloads/vaachak-study-qa' / (time.strftime('%Y%m%d-%H%M%S') + '-perf-' + args.profile)
    out.mkdir(parents=True, exist_ok=False)
    result = {'status': 'FAIL', 'scope': 'debug AVD observations; no performance thresholds established',
              'profile': args.profile, 'serial': args.serial, 'runtime': props, 'apk_sha256': fingerprint,
              'source_sha256': receipt['source_sha256'], 'cold': [], 'resume': []}

    def command(*items):
        return qa.output(adb + list(items))

    def launch(label):
        raw = command('shell', 'am', 'start', '-W', '-n', COMPONENT)
        (out / (label + '.txt')).write_text(raw + '\n')
        return parse_start(raw)

    try:
        qa.run(adb + ['install', '-r', str(apk)], timeout=120)
        qa.verify_installed(adb, fingerprint)
        if command('shell', 'pm', 'clear', qa.APP) != 'Success':
            raise ValueError('Debug data reset failed')
        launch('initial-unmeasured')
        for i in range(5):
            qa.target(args.serial, args.profile, args.allow_other_devices)
            command('shell', 'am', 'force-stop', qa.APP)
            time.sleep(1)
            result['cold'].append(launch(f'cold-{i+1}'))
            time.sleep(1)
            command('shell', 'input', 'keyevent', 'KEYCODE_HOME')
            time.sleep(1)
            result['resume'].append(launch(f'resume-{i+1}'))
            time.sleep(1)
        for name, command_name in [('memory', 'meminfo'), ('frames', 'gfxinfo')]:
            raw = command('shell', 'dumpsys', command_name, qa.APP)
            (out / (name + '.txt')).write_text(raw + '\n')
            result[name] = parse_memory(raw) if name == 'memory' else parse_frames(raw)
        result['memory_pss_kib'] = result.pop('memory')
        result['cold_summary'] = summarize(result['cold'])
        result['resume_summary'] = summarize(result['resume'])
        qa.target(args.serial, args.profile, args.allow_other_devices)
        qa.verify_installed(adb, fingerprint)
        if qa.digest(apk) != fingerprint or qa.source_id() != receipt['source_sha256']:
            raise ValueError('Candidate changed during measurement')
        result['status'] = 'MEASURED'
    except Exception as exc:
        result['error'] = str(exc)
        raise
    finally:
        (out / 'performance.json').write_text(json.dumps(result, indent=2) + '\n')
        print(f"{result['status']}: {out}")


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, KeyError, subprocess.SubprocessError) as exc:
        sys.exit(f'STOP: {exc}')
