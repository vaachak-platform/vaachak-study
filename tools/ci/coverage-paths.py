#!/usr/bin/env python3
"""Validate the four exact JaCoCo reports before the module-scoped scan."""
import subprocess
import sys
import xml.etree.ElementTree as ET
from sonar_quality import ROOT, prepare

if __name__ == '__main__':
    try:
        prepare(ROOT)
    except (OSError, ValueError, KeyError, TypeError, ET.ParseError, subprocess.CalledProcessError) as exc:
        sys.exit(f'STOP: {exc}')
