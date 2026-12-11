"""Fail-closed, named checks for the disposable hosted Sonar emulator."""
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import time

AVD = 'vaachak-study-ci-api35'
REPORT = Path('study/build/reports/ci-emulator/preflight.json')


def adb(*args):
    return subprocess.run(['adb', *args], check=True, capture_output=True, text=True,
                          timeout=10).stdout.replace('\r', '').strip()


def serial_for(rows):
    entries = [line.split() for line in rows.splitlines()[1:] if line.strip()]
    if len(entries) != 1 or len(entries[0]) != 2 or entries[0][1] != 'device' or not re.fullmatch(
            r'emulator-[0-9]+', entries[0][0]):
        raise ValueError(f'Expected one online emulator; actual {entries!r}')
    return entries[0][0]


def qualify(call=adb, pause=time.sleep, report=None):
    if report is None:
        report = {}
    serial = serial_for(call('devices'))
    report['serial'] = serial

    def target(*args):
        return call('-s', serial, *args)

    def expect(label, expected, args, attempts=1):
        for attempt in range(attempts):
            try:
                actual = target(*args)
            except (subprocess.SubprocessError, OSError) as exc:
                actual = f'command failed: {type(exc).__name__}'
            report[label] = {'expected': expected, 'actual': actual, 'attempts': attempt + 1}
            if actual == expected:
                print(f'PASS: {label}: {actual!r}', file=sys.stderr)
                return
            if attempt + 1 < attempts:
                pause(2)
        raise ValueError(f'{label}: expected {expected!r}, actual {actual!r}')

    expect('AVD', AVD+'\nOK', ('emu', 'avd', 'name'))
    expect('QEMU', '1', ('shell', 'getprop', 'ro.kernel.qemu'))
    expect('API', '35', ('shell', 'getprop', 'ro.build.version.sdk'))
    expect('ABI', 'x86_64', ('shell', 'getprop', 'ro.product.cpu.abi'))
    expect('boot', '1', ('shell', 'getprop', 'sys.boot_completed'), 10)
    expect('size', 'Physical size: 1404x1872', ('shell', 'wm', 'size'), 10)
    expect('density', 'Physical density: 280', ('shell', 'wm', 'density'), 10)
    if serial_for(call('devices')) != serial:
        raise ValueError('Emulator identity changed before settings')
    expect('AVD before settings', AVD+'\nOK', ('emu', 'avd', 'name'))
    for key, value in [('font_scale', '1.0'), ('accelerometer_rotation', '0'), ('user_rotation', '0')]:
        target('shell', 'settings', 'put', 'system', key, value)
        expect(key, value, ('shell', 'settings', 'get', 'system', key), 3)
    return serial


def main():
    if os.getenv('GITHUB_ACTIONS') != 'true':
        sys.exit('CI emulator preflight is hosted-only')
    report = {'status': 'FAIL'}
    try:
        serial = qualify(report=report)
        report['status'] = 'PASS'
        print(serial)
    except (ValueError, OSError, subprocess.SubprocessError) as exc:
        report['error'] = str(exc)
        sys.exit('STOP: CI emulator preflight: '+str(exc))
    finally:
        REPORT.parent.mkdir(parents=True, exist_ok=True)
        REPORT.write_text(json.dumps(report, indent=2)+'\n')


if __name__ == '__main__':
    main()
