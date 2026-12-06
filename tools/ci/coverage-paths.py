from pathlib import Path
from xml.etree import ElementTree as ET

paths = []
for module in ('core', 'study'):
    base = Path(module).resolve() / 'build/reports'
    unit = base / 'jacoco/jacocoDebugUnitTestReport/jacocoDebugUnitTestReport.xml'
    device = sorted((base / 'coverage/androidTest/debug/connected').rglob('*.xml'))
    if not device:
        raise SystemExit(f'Missing {module} instrumented XML')
    for report in [unit, *device]:
        root = ET.parse(report).getroot()
        if root.tag != 'report' or not root.findall('.//sourcefile'):
            raise SystemExit(f'Invalid coverage report: {report}')
        paths.append(str(report))
print(','.join(paths))
