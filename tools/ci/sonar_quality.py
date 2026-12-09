#!/usr/bin/env python3
"""Preflight real JaCoCo input; fail closed on unqualified SonarCloud results.
Standard library only. No test source is included in the analysis inventory.
"""
import hashlib
import json
import math
import os
from pathlib import Path, PurePosixPath
import re
import subprocess
import sys
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import HTTPRedirectHandler, Request, build_opener
import xml.etree.ElementTree as ET
from ci_scope import allowed_nonproduction_path, nonproduction_changes

ROOT = Path(__file__).resolve().parents[2]
MODULES = ('core', 'study')
PROJECT = 'vaachak-platform_vaachak-study'
SERVER = 'https://sonarcloud.io'
EVIDENCE = Path('build/reports/sonar')
UNIT = Path('build/reports/jacoco/jacocoDebugUnitTestReport/jacocoDebugUnitTestReport.xml')
DEVICE = Path('build/reports/coverage/androidTest/debug/connected/report.xml')
METRICS = ('coverage', 'lines_to_cover', 'uncovered_lines', 'duplicated_lines_density',
           'security_hotspots', 'security_hotspots_reviewed', 'new_coverage',
           'new_lines_to_cover', 'new_uncovered_lines', 'new_duplicated_lines_density',
           'new_security_hotspots', 'new_security_hotspots_reviewed')


def git(root, *args):
    return subprocess.check_output(['git', '-C', str(root), *args], text=True).strip()


def production_inventory(root):
    result = {module: {} for module in MODULES}
    for name in git(root, 'ls-files', '--', 'core/src/main', 'study/src/main').splitlines():
        path = root / name
        if path.suffix not in ('.kt', '.java'):
            continue
        if not path.is_file() or path.is_symlink():
            raise ValueError(f'Invalid production source: {name}')
        text = path.read_text(encoding='utf-8')
        match = re.search(r'^\s*package\s+([A-Za-z_][\w.]*)\s*;?', text, re.M)
        package = match.group(1).replace('.', '/') if match else ''
        key = (package, path.name)
        module = PurePosixPath(name).parts[0]
        if key in result[module]:
            raise ValueError(f'Ambiguous JaCoCo source identity: {name}')
        result[module][key] = name
    if any(not result[module] for module in MODULES):
        raise ValueError('Missing tracked production Kotlin/Java sources')
    return result


def coverage_inputs(root):
    inventory = production_inventory(root)
    result = {'revision': git(root, 'rev-parse', 'HEAD'), 'modules': {}}
    for module, sources in inventory.items():
        covered = {name: set() for name in sources.values()}
        executable = {name: set() for name in sources.values()}
        report_summary = []
        for relative in (UNIT, DEVICE):
            path = root / module / relative
            raw = path.read_bytes()
            tree = ET.fromstring(raw)
            if tree.tag != 'report':
                raise ValueError(f'Not a JaCoCo XML report: {path}')
            matched, hit, unmatched = set(), set(), set()
            for package in tree.findall('.//package'):
                for source in package.findall('sourcefile'):
                    key = (package.attrib['name'], source.attrib['name'])
                    name = sources.get(key)
                    if name is None:
                        unmatched.add('/'.join(key))
                        continue
                    matched.add(name)
                    for line in source.findall('line'):
                        n, missed, hits = (int(line.attrib[k]) for k in ('nr', 'mi', 'ci'))
                        if n < 1 or missed < 0 or hits < 0:
                            raise ValueError(f'Invalid line record: {name}')
                        if missed + hits:
                            executable[name].add(n)
                        if hits:
                            covered[name].add(n)
                            hit.add((name, n))
            if not matched or not hit:
                raise ValueError(f'No covered production lines in {path}')
            report_summary.append({'path': f'{module}/{relative.as_posix()}',
                                   'sha256': hashlib.sha256(raw).hexdigest(),
                                   'matched_files': len(matched), 'covered_lines': len(hit),
                                   'nonproduction_entries': sorted(unmatched)})
        missing = sorted(name for name, lines in executable.items() if not lines)
        if missing:
            raise ValueError(f'Production source has no report lines: {missing}')
        result['modules'][module] = {
            'reports': report_summary,
            'sources': {name: {'executable_lines': len(executable[name]),
                               'covered_lines': len(covered[name]),
                               'source_sha256': hashlib.sha256((root / name).read_bytes()).hexdigest()}
                        for name in sorted(covered)}}
    return result


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, sort_keys=True) + '\n', encoding='utf-8')


def prepare(root):
    evidence = root / EVIDENCE
    evidence.mkdir(parents=True, exist_ok=True)
    for name in ('report-task.txt', 'official-quality.json', 'coverage-inputs.json'):
        (evidence / name).unlink(missing_ok=True)
    data = coverage_inputs(root)
    write_json(evidence / 'coverage-inputs.json', data)
    for module, item in data['modules'].items():
        print(f'{module}: {len(item["sources"])} production files; '
              f'{sum(s["covered_lines"] for s in item["sources"].values())} covered lines (JaCoCo union)')
    print('PASS: both JVM and device XML reports contain production coverage for each module')


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def api_client(token):
    if not token or '\n' in token or '\r' in token:
        raise ValueError('SONAR_TOKEN is missing or invalid')
    opener = build_opener(NoRedirect())

    def get(endpoint, **params):
        request = Request(SERVER + '/api/' + endpoint + '?' + urlencode(params),
                          headers={'Authorization': 'Bearer ' + token, 'Accept': 'application/json'})
        try:
            with opener.open(request, timeout=30) as response:
                return json.load(response)
        except HTTPError as exc:
            raise ValueError(f'Sonar API {endpoint}: HTTP {exc.code}; check token Browse access and API scope') from None
        except URLError:
            raise ValueError(f'Sonar API {endpoint}: connection failed') from None
    return get


def read_task(path):
    pairs = [line.split('=', 1) for line in path.read_text().splitlines() if '=' in line]
    fields = dict(pairs)
    if len(pairs) != len(fields) or fields.get('projectKey') != PROJECT or fields.get('serverUrl', '').rstrip('/') != SERVER:
        raise ValueError('Unexpected Sonar metadata identity')
    if not re.fullmatch(r'[A-Za-z0-9_-]+', fields.get('ceTaskId', '')):
        raise ValueError('Missing Sonar CE task identifier')
    return fields['ceTaskId']


def measure_map(component):
    return {m['metric']: m for m in component['measures']}


def metric(measures, key, required=True):
    record = measures.get(key, {})
    value = record.get('value')
    if value is None:
        value = record.get('period', {}).get('value')
    if value is None:
        periods = record.get('periods', [])
        if len(periods) == 1:
            value = periods[0].get('value')
    if value is None:
        if required:
            raise ValueError(f'Official metric missing: {key}')
        return None
    number = float(value)
    if not math.isfinite(number) or number < 0:
        raise ValueError(f'Invalid official metric: {key}')
    return number


def test_path(path):
    parts = PurePosixPath(path).parts
    return (any(part == 'src' and i + 1 < len(parts) and
                parts[i+1].startswith(('test', 'androidTest')) for i, part in enumerate(parts)) or
            (parts and parts[0] in ('tools', 'docs') and PurePosixPath(path).name.startswith('test_')))


def inspect_components(components, inputs, expected, pr):
    found = {}
    for component in components:
        path = component.get('path', '')
        if component.get('qualifier') == 'UTS' or test_path(path):
            raise ValueError(f'Sonar indexed test source: {path or component.get("key")}')
        if not path:
            continue
        parts = PurePosixPath(path).parts
        allowed = (parts[:1] == ('.github',) or path in
                   ('build.gradle.kts', 'settings.gradle.kts', 'core/build.gradle.kts', 'study/build.gradle.kts') or
                   (len(parts) >= 4 and parts[0] in MODULES and parts[1:3] == ('src', 'main')))
        if not allowed or '..' in parts or 'build' in parts:
            raise ValueError(f'Unexpected path in Sonar analysis scope: {path}')
        if path in found:
            raise ValueError(f'Duplicate analysed source path: {path}')
        found[path] = component
    evidence = {}
    for module, item in inputs['modules'].items():
        qualified = {}
        for path, local in item['sources'].items():
            if path not in expected:
                continue
            if path not in found:
                raise ValueError(f'Production source missing from Sonar inventory: {path}')
            measures = measure_map(found[path])
            # PRs may expose only new-code line metrics; ordinary branch analysis
            # must expose overall line metrics. Never substitute local percentages.
            options = [('lines_to_cover', 'uncovered_lines')]
            if pr:
                options.append(('new_lines_to_cover', 'new_uncovered_lines'))
            pair = next(((a, b) for a, b in options if metric(measures, a, False) is not None
                         and metric(measures, b, False) is not None), None)
            if pair is None:
                raise ValueError(f'Sonar line coverage missing for {path}')
            lines, missed = (metric(measures, k) for k in pair)
            if lines <= 0 or missed > lines or (local['covered_lines'] and lines == missed):
                raise ValueError(f'No imported covered lines for {path}')
            qualified[path] = {'lines_to_cover': lines, 'uncovered_lines': missed, 'metrics': list(pair)}
        evidence[module] = qualified
    return evidence


def qualify(get, task_id, scope, inputs, expected, require_new, nonproduction_paths=None):
    task = get('ce/task', id=task_id)['task']
    if task.get('id') != task_id or task.get('componentKey') != PROJECT or task.get('status') != 'SUCCESS' or not task.get('analysisId'):
        raise ValueError('Sonar CE task not successful for the expected project')
    analysis = task['analysisId']
    gate = get('qualitygates/project_status', analysisId=analysis)['projectStatus']
    if gate.get('status') != 'OK':
        raise ValueError(f'Sonar quality gate: {gate.get("status")}')
    args = {'component': PROJECT, **scope, 'metricKeys': ','.join(METRICS)}
    component = get('measures/component', **args)['component']
    if component.get('key') != PROJECT:
        raise ValueError('Unexpected Sonar measure project')
    for key, value in scope.items():
        if str(component.get(key, value)) != str(value):
            raise ValueError(f'Unexpected Sonar measure scope: {key}')
    measures = measure_map(component)
    prefix = 'new_' if require_new else ''
    nonproduction = nonproduction_paths is not None
    if nonproduction and (not require_new or 'pullRequest' not in scope or expected or
                          not nonproduction_paths or
                          not all(allowed_nonproduction_path(p) for p in nonproduction_paths)):
        raise ValueError('Invalid non-production qualification scope')
    lines = metric(measures, prefix + 'lines_to_cover', not nonproduction)
    coverage = metric(measures, prefix + 'coverage', not nonproduction)
    duplication = metric(measures, prefix + 'duplicated_lines_density', not nonproduction)
    hotspots = metric(measures, prefix + 'security_hotspots', not nonproduction)
    reviewed = metric(measures, prefix + 'security_hotspots_reviewed', False)
    # The exemption is only for absent executable change metrics. It cannot
    # authorize positive new lines, duplication, or unreviewed hotspots.
    if nonproduction:
        if lines not in (None, 0):
            raise ValueError('Non-production PR has reported new lines to cover')
        if metric(measures, 'new_uncovered_lines', False) not in (None, 0):
            raise ValueError('Non-production PR has reported new uncovered lines')
        if duplication not in (None, 0):
            raise ValueError(f'Official {prefix}duplication target is 0%; got {duplication}%')
        if coverage is not None and coverage > 100:
            raise ValueError('Invalid official coverage percentage')
    else:
        # Existing production thresholds remain exactly unchanged.
        if lines <= 0 or not 80 <= coverage <= 100:
            raise ValueError(f'Official {prefix}coverage must be >=80% with nonzero lines to cover; got {coverage}% / {lines}')
        if duplication != 0:
            raise ValueError(f'Official {prefix}duplication target is 0%; got {duplication}%')
    if hotspots and reviewed != 100:
        raise ValueError(f'Unreviewed {prefix}security hotspots: {hotspots}, reviewed={reviewed}')
    files, page = [], 1
    while True:
        tree = get('measures/component_tree', **args, strategy='leaves', ps=500, p=page)
        paging = tree['paging']
        if paging['pageIndex'] != page or paging['pageSize'] <= 0:
            raise ValueError('Invalid Sonar component pagination')
        files.extend(tree['components'])
        if len(files) >= paging['total']:
            if len(files) != paging['total']:
                raise ValueError('Inconsistent Sonar component pagination')
            break
        if not tree['components'] or page >= 100:
            raise ValueError('Incomplete Sonar component inventory')
        page += 1
    per_module = inspect_components(files, inputs, expected, 'pullRequest' in scope)
    # Compare any gate condition measured for this exact analysis with the
    # corresponding PR/branch measure, preventing a silent scope mismatch.
    for condition in gate.get('conditions', []):
        key = condition.get('metricKey')
        if key in METRICS and condition.get('actualValue') is not None:
            value = metric(measures, key, False)
            if value is not None and abs(float(condition['actualValue']) - value) > 0.11:
                raise ValueError(f'Analysis gate and current scope disagree: {key}')
    return {'status': 'PASS', 'revision': inputs['revision'], 'project': PROJECT,
            'ce_task': task_id, 'analysis_id': analysis, 'scope': scope, 'gate': gate,
            'official_measures': component['measures'], 'covered_production_files': per_module,
            'analysed_file_count': len(files), 'test_sources_in_reported_inventory': 0,
            'coverage_applicability': 'NOT_APPLICABLE' if nonproduction else 'REQUIRED',
            'nonproduction_paths': nonproduction_paths,
            'enforced_metrics': {'coverage': None if nonproduction else coverage, 'duplication': duplication,
                                 'hotspots': hotspots, 'reviewed': reviewed, 'prefix': prefix}}


def run(root):
    evidence = root / EVIDENCE
    inputs = json.loads((evidence / 'coverage-inputs.json').read_text())
    if inputs != coverage_inputs(root):
        raise ValueError('Coverage input inventory changed after preflight')
    if os.environ.get('GITHUB_ACTIONS') != 'true':
        raise ValueError('Official qualification is restricted to GitHub Actions')
    event = json.loads(Path(os.environ['GITHUB_EVENT_PATH']).read_text())
    pr = event.get('pull_request')
    nonproduction_paths = None
    all_sources = {name for item in inputs['modules'].values() for name in item['sources']}
    if pr:
        if inputs['revision'] != pr['head']['sha']:
            raise ValueError('Analysis checkout is not the PR head')
        scope = {'pullRequest': str(pr['number'])}
        changed = set(git(root, 'diff', '--name-only', pr['base']['sha'] + '...HEAD').splitlines())
        expected = all_sources & changed
        if not expected:
            nonproduction_paths = nonproduction_changes(root, pr['base']['sha'])
    else:
        scope = {'branch': os.environ['GITHUB_REF_NAME']}
        expected = all_sources
    get = api_client(os.environ.get('SONAR_TOKEN', ''))
    receipt = qualify(get, read_task(evidence / 'report-task.txt'), scope, inputs, expected, bool(pr),
                      nonproduction_paths=nonproduction_paths)
    write_json(evidence / 'official-quality.json', receipt)
    m = receipt['enforced_metrics']
    if nonproduction_paths is not None:
        print('PASS: verified non-production PR; new-code coverage NOT_APPLICABLE; '
              'official gate OK; test sources in reported inventory 0')
        print('Verified changed paths: ' + ', '.join(nonproduction_paths))
    else:
        print(f'PASS: official {m["prefix"]}coverage {m["coverage"]}%; duplication {m["duplication"]}%; test sources in reported inventory 0')


if __name__ == '__main__':
    try:
        run(ROOT)
    except (OSError, ValueError, KeyError, TypeError, ET.ParseError, subprocess.CalledProcessError) as exc:
        # Preserve a concise, token-free failure receipt as well as the CI log.
        try:
            write_json(ROOT / EVIDENCE / 'official-quality.json', {'status': 'FAIL', 'error': str(exc)})
        except OSError:
            pass
        sys.exit(f'STOP: {exc}')
