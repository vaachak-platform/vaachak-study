"""Fail-fast readiness checks for routine secure, unlocked QA AVDs only."""
import re


def verify_state(current_user, users, policy, power):
    if current_user.strip() != '0':
        raise ValueError('Expected current Android user 0')
    if not re.search(r'Started users state:\s*\[0=RUNNING_UNLOCKED\]', users):
        raise ValueError('User 0 credential-encrypted storage is not proven unlocked; unlock manually')
    if not re.search(r'^\s*showing=false\s*$', policy, re.M) or not re.search(r'^\s*secure=true\s*$', policy, re.M):
        raise ValueError('Secure unlocked keyguard is not proven; verify emulator screen lock')
    if not re.search(r'\bmWakefulness=Awake\b', power):
        raise ValueError('Emulator is not proven awake')


def verify(adb, output):
    verify_state(output(adb + ['shell', 'am', 'get-current-user']),
                 output(adb + ['shell', 'dumpsys', 'user']),
                 output(adb + ['shell', 'dumpsys', 'window', 'policy']),
                 output(adb + ['shell', 'dumpsys', 'power']))
    # A framework package lookup is an additional readiness check, not proof
    # that all installed app/test APK paths are valid.
    if not output(adb + ['shell', 'pm', 'path', 'android']).startswith('package:'):
        raise ValueError('Android package manager not ready')
