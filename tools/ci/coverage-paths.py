#!/usr/bin/env python3
"""Validate the four exact JaCoCo reports before the module-scoped scan."""
import argparse
import subprocess
import sys
import xml.etree.ElementTree as ET
# Keep coverage-proof source identity stable across standalone CI processes.
sys.dont_write_bytecode = True
from sonar_quality import ROOT, prepare, MODULES, UNIT, DEVICE
from worker_coverage import verify as verify_worker_coverage

if __name__ == '__main__':
    try:
        parser = argparse.ArgumentParser(description=__doc__)
        parser.add_argument('--local-paths', action='store_true',
                            help='Validate XML and emit only absolute paths for owner-side QA')
        args = parser.parse_args()
        verify_worker_coverage(ROOT)
        if args.local_paths:
            paths = []
            for module in MODULES:
                for relative in (UNIT, DEVICE):
                    report = ROOT / module / relative
                    tree = ET.parse(report).getroot()
                    if tree.tag != 'report' or not tree.findall('.//sourcefile'):
                        raise ValueError(f'Invalid coverage XML: {report}')
                    paths.append(str(report))
            print(','.join(paths))
        else:
            prepare(ROOT)
    except (OSError, ValueError, KeyError, TypeError, ET.ParseError, subprocess.CalledProcessError) as exc:
        sys.exit(f'STOP: {exc}')
