#!/usr/bin/env python3
"""Ensure the real app owns the emulator window before UI assertions.
Only the explicitly identified AOSP launcher ANR may be recovered once.
App ANRs, crashes, missing process, and unrelated windows are not suppressed.
"""
import subprocess
import time

PACKAGE = 'com.archimede.drivedab'
LAUNCHER = 'com.android.launcher3'
COMPONENT = PACKAGE + '/.MainActivity'

def adb(*args):
    return subprocess.check_output(['adb', *args], text=True, timeout=40).strip()

def focus():
    state = adb('shell', 'dumpsys', 'window')
    current = next((s.strip() for s in state.splitlines() if 'mCurrentFocus=' in s), '')
    focused = next((s.strip() for s in state.splitlines() if 'mFocusedApp=' in s), '')
    return current, focused

def ensure_app_focus():
    deadline = time.monotonic() + 45
    recovered = False
    while time.monotonic() < deadline:
        current, focused = focus()
        if 'Application Not Responding:' in current:
            if ('Application Not Responding: ' + LAUNCHER + '}') not in current:
                raise AssertionError('Unexpected ANR window: ' + current)
            if recovered:
                raise AssertionError('Launcher ANR recurred: ' + current)
            assert PACKAGE in focused, 'Launcher ANR without app foreground: ' + focused
            assert adb('shell', 'pidof', PACKAGE), 'DriveDAB process missing'
            print('Recovering confirmed emulator-only Launcher3 ANR: ' + current, flush=True)
            adb('shell', 'am', 'force-stop', LAUNCHER)
            # Do not stop or clear DriveDAB, reset data, or disable ANR reporting.
            launch = adb('shell', 'am', 'start', '-W', '-n', COMPONENT)
            assert 'Status: ok' in launch, 'Unable to restore DriveDAB activity: ' + launch
            recovered = True
        elif PACKAGE in focused and (PACKAGE in current or 'ImmersiveModeConfirmation' in current):
            assert adb('shell', 'pidof', PACKAGE), 'DriveDAB process missing'
            assert PACKAGE not in adb('logcat', '-d', '-b', 'crash'), 'DriveDAB crash'
            print('PASS emulator foreground: ' + current, flush=True)
            return
        time.sleep(2)
    raise AssertionError('DriveDAB foreground not ready: ' + repr(focus()))

if __name__ == '__main__':
    ensure_app_focus()
