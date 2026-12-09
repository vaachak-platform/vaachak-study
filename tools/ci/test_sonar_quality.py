#!/usr/bin/env python3
"""Host-side tests for production-only scope and fail-closed Sonar evidence."""
import copy
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

sys.dont_write_bytecode = True
import sonar_quality as q


def measure(key, value, period=False):
    return {'metric': key, **({'period': {'value': str(value)}} if period else {'value': str(value)})}


class InputTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.git('init', '-q')
        for module in q.MODULES:
            source = self.root / module / 'src/main/kotlin/example/Main.kt'
            source.parent.mkdir(parents=True)
            source.write_text('package example\nfun value() = 1\n')
            test = self.root / module / 'src/test/kotlin/example/UnitTest.kt'
            test.parent.mkdir(parents=True)
            test.write_text('package example\nfun test() = 1\n')
            for relative in (q.UNIT, q.DEVICE):
                report = self.root / module / relative
                report.parent.mkdir(parents=True)
                report.write_text('<report><package name="example"><sourcefile name="Main.kt">'
                                  '<line nr="2" mi="0" ci="2" mb="0" cb="0"/></sourcefile>'
                                  '<sourcefile name="Generated.java"><line nr="2" mi="0" ci="1"/>'
                                  '</sourcefile></package></report>')
        self.git('add', 'core/src', 'study/src')
        self.git('-c', 'user.name=QA', '-c', 'user.email=qa@example.invalid', 'commit', '-qm', 'fixture')

    def git(self, *args):
        subprocess.run(['git', '-C', str(self.root), *args], check=True, stdout=subprocess.DEVNULL)

    def test_reports_both_modules_and_no_tests(self):
        data = q.coverage_inputs(self.root)
        for module in q.MODULES:
            expected = f'{module}/src/main/kotlin/example/Main.kt'
            item = data['modules'][module]
            self.assertEqual(list(item['sources']), [expected])
            self.assertEqual(item['sources'][expected]['covered_lines'], 1)
            self.assertEqual(len(item['reports']), 2)
            self.assertEqual(item['reports'][0]['nonproduction_entries'], ['example/Generated.java'])
            self.assertEqual(len(item['reports'][0]['sha256']), 64)

    def test_missing_device_report_stops(self):
        (self.root / 'core' / q.DEVICE).unlink()
        with self.assertRaises(OSError):
            q.coverage_inputs(self.root)

    def test_wrong_package_stops(self):
        p = self.root / 'study' / q.DEVICE
        p.write_text(p.read_text().replace('name="example"', 'name="wrong"'))
        with self.assertRaisesRegex(ValueError, 'No covered production lines'):
            q.coverage_inputs(self.root)

    def test_zero_hits_stops(self):
        p = self.root / 'study' / q.UNIT
        p.write_text(p.read_text().replace('ci="2"', 'ci="0"'))
        with self.assertRaisesRegex(ValueError, 'No covered production lines'):
            q.coverage_inputs(self.root)

    def test_new_unreported_production_source_stops(self):
        p = self.root / 'core/src/main/kotlin/example/Other.kt'
        p.write_text('package example\nfun other() = 2\n')
        self.git('add', 'core/src/main')
        with self.assertRaisesRegex(ValueError, 'Production source has no report lines'):
            q.coverage_inputs(self.root)

    def test_ambiguous_package_file_identity_stops(self):
        p = self.root / 'core/src/main/kotlin/other/Main.kt'
        p.parent.mkdir()
        p.write_text('package example\nfun other() = 2\n')
        self.git('add', 'core/src/main')
        with self.assertRaisesRegex(ValueError, 'Ambiguous JaCoCo source identity'):
            q.coverage_inputs(self.root)

    def test_prepare_replaces_stale_evidence(self):
        evidence = self.root / q.EVIDENCE
        evidence.mkdir(parents=True)
        (evidence / 'report-task.txt').write_text('stale')
        (evidence / 'official-quality.json').write_text('stale')
        q.prepare(self.root)
        self.assertFalse((evidence / 'report-task.txt').exists())
        self.assertFalse((evidence / 'official-quality.json').exists())
        self.assertEqual(json.loads((evidence / 'coverage-inputs.json').read_text()), q.coverage_inputs(self.root))


    def test_nonproduction_docs_and_guard_maintenance(self):
        base = q.git(self.root, 'rev-parse', 'HEAD')
        for name in ('README.md', 'docs/security/design.md', 'tools/ci/sonar_quality.py',
                     'tools/ci/test_sonar_quality.py'):
            p = self.root / name
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text('fixture\n')
        # Coverage reports are untracked in this fixture, not part of the PR.
        self.git('add', 'README.md', 'docs', 'tools')
        self.git('-c', 'user.name=QA', '-c', 'user.email=qa@example.invalid', 'commit', '-qm', 'docs')
        self.assertEqual(q.nonproduction_changes(self.root, base), [
            'README.md', 'docs/security/design.md', 'tools/ci/sonar_quality.py', 'tools/ci/test_sonar_quality.py'])

    def test_nonproduction_rejects_runtime_changes_and_deleted_sources(self):
        base = q.git(self.root, 'rev-parse', 'HEAD')
        path = self.root / 'core/src/main/kotlin/example/Main.kt'
        path.unlink()
        (self.root / 'README.md').write_text('docs')
        self.git('add', '-u', 'core/src')
        self.git('add', 'README.md')
        self.git('-c', 'user.name=QA', '-c', 'user.email=qa@example.invalid', 'commit', '-qm', 'delete')
        with self.assertRaisesRegex(ValueError, 'scope not approved'):
            q.nonproduction_changes(self.root, base)

    def test_nonproduction_rejects_other_tools_and_workflows(self):
        base = q.git(self.root, 'rev-parse', 'HEAD')
        for name in ('tools/ci/other.py', '.github/workflows/other.yml',
                     'study/src/main/AndroidManifest.xml', 'study/src/test/kotlin/example/New.kt',
                     'gradle/libs.versions.toml'):
            with self.subTest(name=name):
                p = self.root / name
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text('fixture')
                self.git('add', name)
                self.git('-c', 'user.name=QA', '-c', 'user.email=qa@example.invalid', 'commit', '-qm', name)
                with self.assertRaisesRegex(ValueError, 'scope not approved'):
                    q.nonproduction_changes(self.root, base)
                self.git('reset', '--hard', base)

    def test_nonproduction_rejects_executable_and_symlink(self):
        base = q.git(self.root, 'rev-parse', 'HEAD')
        path = self.root / 'README.md'
        for symlink in (False, True):
            with self.subTest(symlink=symlink):
                if symlink:
                    path.symlink_to('core/src/main/kotlin/example/Main.kt')
                else:
                    path.write_text('fixture')
                    path.chmod(0o755)
                self.git('add', 'README.md')
                if not symlink:
                    self.git('update-index', '--chmod=+x', 'README.md')
                self.git('-c', 'user.name=QA', '-c', 'user.email=qa@example.invalid', 'commit', '-qm', 'mode')
                with self.assertRaisesRegex(ValueError, 'scope not approved'):
                    q.nonproduction_changes(self.root, base)
                self.git('reset', '--hard', base)

    def test_nonproduction_rejects_empty_changes(self):
        with self.assertRaisesRegex(ValueError, 'No explicit'):
            q.nonproduction_changes(self.root, q.git(self.root, 'rev-parse', 'HEAD'))


class OfficialTests(unittest.TestCase):
    def setUp(self):
        self.sources = {m: f'{m}/src/main/kotlin/example/Main.kt' for m in q.MODULES}
        self.inputs = {'revision': 'a'*40, 'modules': {m: {'sources': {p: {'covered_lines': 10}}}
                                                       for m, p in self.sources.items()}}
        self.task = {'id': 'task', 'componentKey': q.PROJECT, 'status': 'SUCCESS', 'analysisId': 'analysis'}
        self.gate = {'status': 'OK', 'conditions': [{'metricKey': 'new_coverage', 'actualValue': '87.5'}]}
        self.component = {'key': q.PROJECT, 'pullRequest': '2', 'measures': [
            measure('new_lines_to_cover', 20, True), measure('new_coverage', 87.5, True),
            measure('new_duplicated_lines_density', 0, True), measure('new_security_hotspots', 0, True)]}
        self.files = [{'path': p, 'qualifier': 'FIL', 'measures': [measure('new_lines_to_cover', 10, True),
                      measure('new_uncovered_lines', 1, True)]} for p in self.sources.values()]
        self.calls = []

    def api(self, endpoint, **args):
        self.calls.append((endpoint, args))
        if endpoint == 'ce/task':
            self.assertEqual(args, {'id': 'task'})
            return {'task': copy.deepcopy(self.task)}
        if endpoint == 'qualitygates/project_status':
            self.assertEqual(args, {'analysisId': 'analysis'})
            return {'projectStatus': copy.deepcopy(self.gate)}
        self.assertEqual(args['pullRequest'], '2')
        self.assertEqual(args['component'], q.PROJECT)
        if endpoint == 'measures/component':
            return {'component': copy.deepcopy(self.component)}
        if endpoint == 'measures/component_tree':
            page = args['p']
            return {'paging': {'pageIndex': page, 'pageSize': 1, 'total': len(self.files)},
                    'components': copy.deepcopy(self.files[page-1:page])}
        self.fail(endpoint)

    def run_guard(self):
        return q.qualify(self.api, 'task', {'pullRequest': '2'}, self.inputs, set(self.sources.values()), True)

    def set_metric(self, key, value):
        self.component['measures'] = [m for m in self.component['measures'] if m['metric'] != key]
        if value is not None:
            self.component['measures'].append(measure(key, value, True))

    def test_success_exact_analysis_pagination_and_pr_scope(self):
        result = self.run_guard()
        self.assertEqual(result['status'], 'PASS')
        self.assertEqual(result['analysis_id'], 'analysis')
        self.assertEqual(result['test_sources_in_reported_inventory'], 0)
        self.assertEqual(result['enforced_metrics']['coverage'], 87.5)
        self.assertEqual(len(result['covered_production_files']), 2)
        self.assertEqual(sum(endpoint == 'measures/component_tree' for endpoint, _ in self.calls), 2)

    def test_no_official_coverage_stops_even_with_green_gate(self):
        self.set_metric('new_coverage', None)
        with self.assertRaisesRegex(ValueError, 'Official metric missing'):
            self.run_guard()

    def test_low_coverage_stops_even_with_green_gate(self):
        self.set_metric('new_coverage', 79.9)
        with self.assertRaisesRegex(ValueError, '>=80%'):
            self.run_guard()

    def test_zero_lines_stops(self):
        self.set_metric('new_lines_to_cover', 0)
        with self.assertRaisesRegex(ValueError, 'nonzero lines'):
            self.run_guard()

    def test_nonzero_duplication_stops(self):
        self.set_metric('new_duplicated_lines_density', 0.1)
        with self.assertRaisesRegex(ValueError, 'duplication target'):
            self.run_guard()

    def test_hotspots_must_be_reviewed(self):
        self.set_metric('new_security_hotspots', 1)
        with self.assertRaisesRegex(ValueError, 'Unreviewed'):
            self.run_guard()
        self.set_metric('new_security_hotspots_reviewed', 100)
        self.assertEqual(self.run_guard()['status'], 'PASS')

    def test_bad_server_gate_stops(self):
        self.gate['status'] = 'ERROR'
        with self.assertRaisesRegex(ValueError, 'quality gate'):
            self.run_guard()

    def test_wrong_ce_task_stops(self):
        self.task['componentKey'] = 'wrong-project'
        with self.assertRaisesRegex(ValueError, 'expected project'):
            self.run_guard()

    def test_wrong_pr_stops(self):
        self.component['pullRequest'] = '3'
        with self.assertRaisesRegex(ValueError, 'measure scope'):
            self.run_guard()

    def test_test_file_in_inventory_stops(self):
        self.files.append({'path': 'study/src/androidTest/kotlin/StudyTest.kt', 'qualifier': 'UTS', 'measures': []})
        with self.assertRaisesRegex(ValueError, 'indexed test source'):
            self.run_guard()

    def test_unexpected_root_file_stops(self):
        self.files.append({'path': 'tools/qa/run-local.py', 'qualifier': 'FIL', 'measures': []})
        with self.assertRaisesRegex(ValueError, 'Unexpected path'):
            self.run_guard()

    def test_missing_module_stops(self):
        self.files.pop()
        with self.assertRaisesRegex(ValueError, 'missing from Sonar inventory'):
            self.run_guard()

    def test_missing_import_stops_even_with_good_project_metric(self):
        self.files[0]['measures'][1] = measure('new_uncovered_lines', 10, True)
        with self.assertRaisesRegex(ValueError, 'No imported covered lines'):
            self.run_guard()

    def test_gate_value_mismatch_stops(self):
        self.gate['conditions'][0]['actualValue'] = '90'
        with self.assertRaisesRegex(ValueError, 'scope disagree'):
            self.run_guard()

    def test_main_branch_uses_overall_metrics(self):
        self.component.pop('pullRequest')
        self.component['branch'] = 'main'
        self.component['measures'] = [measure('lines_to_cover', 20), measure('coverage', 88),
                                      measure('duplicated_lines_density', 0), measure('security_hotspots', 0)]
        self.gate['conditions'] = []
        for f in self.files:
            f['measures'] = [measure('lines_to_cover', 10), measure('uncovered_lines', 1)]
        def api(endpoint, **args):
            if endpoint == 'measures/component':
                self.assertEqual(args['branch'], 'main')
                return {'component': self.component}
            if endpoint == 'measures/component_tree':
                self.assertEqual(args['branch'], 'main')
                return {'paging': {'pageIndex': 1, 'pageSize': 500, 'total': len(self.files)}, 'components': self.files}
            return self.api(endpoint, **args)
        result = q.qualify(api, 'task', {'branch': 'main'}, self.inputs, set(self.sources.values()), False)
        self.assertEqual(result['enforced_metrics']['prefix'], '')

    def run_nonproduction(self):
        return q.qualify(self.api, 'task', {'pullRequest': '2'}, self.inputs, set(), True,
                         nonproduction_paths=['README.md', 'tools/ci/sonar_quality.py'])

    def empty_new_metrics(self):
        self.component['measures'] = []
        self.gate['conditions'] = []
        self.files = []

    def test_nonproduction_missing_metrics_not_fabricated(self):
        self.empty_new_metrics()
        result = self.run_nonproduction()
        self.assertEqual(result['status'], 'PASS')
        self.assertEqual(result['coverage_applicability'], 'NOT_APPLICABLE')
        self.assertIsNone(result['enforced_metrics']['coverage'])
        self.assertEqual(result['nonproduction_paths'], ['README.md', 'tools/ci/sonar_quality.py'])
        self.assertEqual(result['test_sources_in_reported_inventory'], 0)
        self.assertIn('measures/component_tree', [e for e, _ in self.calls])

    def test_nonproduction_zero_lines_and_reported_zero_metrics(self):
        self.empty_new_metrics()
        for key in ('new_lines_to_cover', 'new_uncovered_lines', 'new_coverage',
                    'new_duplicated_lines_density', 'new_security_hotspots'):
            self.set_metric(key, 0)
        self.assertEqual(self.run_nonproduction()['coverage_applicability'], 'NOT_APPLICABLE')
        self.assertIsNone(self.run_nonproduction()['enforced_metrics']['coverage'])

    def test_nonproduction_cannot_hide_executable_changes(self):
        for key, value in (('new_lines_to_cover', 1), ('new_uncovered_lines', 1),
                           ('new_duplicated_lines_density', 0.1), ('new_security_hotspots', 1)):
            with self.subTest(key=key):
                self.empty_new_metrics()
                self.set_metric(key, value)
                with self.assertRaises(ValueError):
                    self.run_nonproduction()

    def test_nonproduction_bad_gate_or_bad_inventory_still_stops(self):
        self.empty_new_metrics()
        self.gate['status'] = 'ERROR'
        with self.assertRaisesRegex(ValueError, 'quality gate'):
            self.run_nonproduction()
        self.gate['status'] = 'OK'
        self.files = [{'path': 'study/src/androidTest/kotlin/StudyTest.kt', 'qualifier': 'UTS', 'measures': []}]
        with self.assertRaisesRegex(ValueError, 'indexed test source'):
            self.run_nonproduction()

    def test_nonproduction_cannot_be_requested_for_production(self):
        self.empty_new_metrics()
        with self.assertRaisesRegex(ValueError, 'Invalid non-production'):
            q.qualify(self.api, 'task', {'pullRequest': '2'}, self.inputs, set(self.sources.values()), True,
                      nonproduction_paths=['README.md'])
        with self.assertRaisesRegex(ValueError, 'Invalid non-production'):
            q.qualify(self.api, 'task', {'pullRequest': '2'}, self.inputs, set(), True,
                      nonproduction_paths=['study/src/main/AndroidManifest.xml'])

    def test_metadata_identity(self):
        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp) / 'report-task.txt'
            p.write_text(f'projectKey={q.PROJECT}\nserverUrl={q.SERVER}\nceTaskId=task-123\n')
            self.assertEqual(q.read_task(p), 'task-123')
            p.write_text(p.read_text().replace(q.SERVER, 'https://untrusted.example'))
            with self.assertRaisesRegex(ValueError, 'metadata identity'):
                q.read_task(p)

    def test_invalid_metric_is_rejected(self):
        self.set_metric('new_coverage', 'NaN')
        with self.assertRaisesRegex(ValueError, 'Invalid official metric'):
            self.run_guard()


if __name__ == '__main__':
    unittest.main()
