#!/usr/bin/env python3
"""Git-backed scope and documentation guard tests."""
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

sys.dont_write_bytecode = True
import ci_scope as q


class ScopeTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.git('init', '-q')
        self.write('README.md', '# Base\n')
        self.write('core/src/main/Test.kt', 'fun test() = 1\n')
        self.write('docs/security/old.md', '# Old\n')
        self.base = self.commit()

    def git(self, *args):
        return subprocess.check_output(['git', '-C', str(self.root), *args]).decode().strip()

    def write(self, name, value):
        p = self.root / name
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(value)
        return p

    def commit(self):
        self.git('add', '-A')
        self.git('-c', 'user.name=QA', '-c', 'user.email=qa@example.invalid', 'commit', '-qm', 'fixture')
        return self.git('rev-parse', 'HEAD')

    def entries(self):
        head = self.commit()
        return q.changes(self.root, self.base, head)

    def test_docs_only(self):
        self.write('README.md', '[Design](docs/security/new.md)\n')
        self.write('docs/security/new.md', '# New\n')
        entries = self.entries()
        self.assertTrue(q.docs_only(entries))
        self.assertEqual(q.validate_docs(self.root, self.base, self.git('rev-parse', 'HEAD'), entries), 2)

    def test_source_change_requires_full(self):
        self.write('README.md', '# Docs\n')
        self.write('core/src/main/Test.kt', 'fun test() = 2\n')
        self.assertFalse(q.docs_only(self.entries()))

    def test_deleted_source_requires_full(self):
        (self.root / 'core/src/main/Test.kt').unlink()
        self.assertFalse(q.docs_only(self.entries()))
        with self.assertRaisesRegex(ValueError, 'scope not approved'):
            q.nonproduction_changes(self.root, self.base)

    def test_rename_source_to_markdown_requires_full(self):
        self.git('mv', 'core/src/main/Test.kt', 'docs/security/source.md')
        self.assertFalse(q.docs_only(self.entries()))

    def test_symlink_requires_full(self):
        (self.root / 'docs/security/link.md').symlink_to('old.md')
        self.assertFalse(q.docs_only(self.entries()))

    def test_executable_requires_full(self):
        p = self.write('docs/security/exec.md', '# executable\n')
        p.chmod(0o755)
        self.git('add', 'docs/security/exec.md')
        self.git('update-index', '--chmod=+x', 'docs/security/exec.md')
        self.assertFalse(q.docs_only(self.entries()))

    def test_design_and_workflows_require_full(self):
        for path in ('docs/design/SCREEN_MATRIX.md', '.github/workflows/sonar.yml',
                     'docs/testing/script.py', 'gradle/libs.versions.toml', 'core/src/main/README.md'):
            self.assertFalse(q.docs_only([(path, 'A', ':000000', '100644')]))

    def test_ci_maintenance_scope(self):
        self.write('.github/workflows/sonar.yml', 'name: Sonar\n')
        self.assertFalse(q.docs_only(self.entries()))
        self.assertEqual(q.nonproduction_changes(self.root, self.base), ['.github/workflows/sonar.yml'])

    def test_worker_coverage_fixture_requires_full(self):
        path = 'tools/ci/test_worker_coverage.py'
        self.write(path, '# Synthetic test fixture\n')
        self.assertFalse(q.docs_only(self.entries()))
        self.assertEqual(q.nonproduction_changes(self.root, self.base), [path])

    def test_visual_dependency_maintenance_requires_full(self):
        paths = ['tools/qa/requirements-visual.txt', 'tools/qa/native_goldens.py']
        for path in paths:
            self.write(path, '# Synthetic visual QA fixture\n')
        self.assertFalse(q.docs_only(self.entries()))
        self.assertEqual(q.nonproduction_changes(self.root, self.base), sorted(paths))
        self.assertFalse(q.allowed_nonproduction_path('tools/qa/unreviewed.py'))
        self.assertFalse(q.allowed_nonproduction_path('core/build.gradle.kts'))

    def test_empty_requires_full(self):
        self.assertFalse(q.docs_only([]))
        with self.assertRaisesRegex(ValueError, 'No explicit'):
            q.nonproduction_changes(self.root, self.base)

    def test_manual_and_schedule_require_full(self):
        for event in ('schedule', 'workflow_dispatch'):
            self.assertEqual(q.event_scope(self.root, event, {}), (None, None, []))

    def test_push_and_pr(self):
        self.write('README.md', '# New\n')
        head = self.commit()
        for event, payload in [('push', {'before': self.base, 'after': head}),
                               ('pull_request', {'pull_request': {'base': {'sha': self.base}, 'head': {'sha': head}}})]:
            base, actual, entries = q.event_scope(self.root, event, payload)
            self.assertEqual((base, actual), (self.base, head))
            self.assertTrue(q.docs_only(entries))
        self.assertEqual(q.event_scope(self.root, 'push', {'before': '0'*40, 'after': head}), (None, None, []))

    def test_missing_new_link_stops(self):
        self.write('README.md', '[Missing](docs/missing.md)\n')
        entries = self.entries()
        with self.assertRaisesRegex(ValueError, 'target missing'):
            q.validate_docs(self.root, self.base, self.git('rev-parse', 'HEAD'), entries)

    def test_code_examples_and_external_links(self):
        self.write('README.md', '```md\n[Example](missing.md)\n```\n`[example](missing.md)`\n[external](https://example.org)\n[local](docs/security/old.md#old)\n')
        entries = self.entries()
        self.assertEqual(q.validate_docs(self.root, self.base, self.git('rev-parse', 'HEAD'), entries), 1)

    def test_deleted_target_stops(self):
        self.write('README.md', '[Old](docs/security/old.md)\n')
        self.base = self.commit()
        (self.root / 'docs/security/old.md').unlink()
        entries = self.entries()
        with self.assertRaisesRegex(ValueError, 'deleted path'):
            q.validate_docs(self.root, self.base, self.git('rev-parse', 'HEAD'), entries)

    def test_bad_event_sha_stops(self):
        with self.assertRaisesRegex(ValueError, 'Invalid event'):
            q.event_scope(self.root, 'push', {'before': '--help', 'after': self.base})

    def test_conflict_marker_stops(self):
        self.write('README.md', '<<<<<<< HEAD\n')
        entries = self.entries()
        with self.assertRaisesRegex(ValueError, 'conflict marker'):
            q.validate_docs(self.root, self.base, self.git('rev-parse', 'HEAD'), entries)


    def test_release_attribution_requires_full_but_no_new_code(self):
        paths = sorted(q.LICENSING_FILES)
        self.assertEqual(len(paths), 12)
        for path in paths:
            self.write(path, 'Synthetic attribution fixture\n')
        self.write('README.md', '# Licensing\n')
        entries = self.entries()
        self.assertFalse(q.docs_only(entries))
        self.assertEqual(q.nonproduction_changes(self.root, self.base),
                         sorted(paths + ['README.md']))

    def test_release_attribution_rejects_unknown_files(self):
        for path in ('docs/legal/unreviewed.md',
                     'study/src/main/assets/third-party-s024/unreviewed.txt',
                     'study/src/main/assets/third-party-s024/notices/unreviewed',
                     'study/src/main/AndroidManifest.xml', 'gradle/libs.versions.toml'):
            self.assertFalse(q.allowed_nonproduction_path(path))
        self.write('study/src/main/assets/third-party-s024/unreviewed.txt', 'Unknown\n')
        self.assertFalse(q.docs_only(self.entries()))
        with self.assertRaisesRegex(ValueError, 'scope not approved'):
            q.nonproduction_changes(self.root, self.base)

    def test_release_attribution_rejects_deletion(self):
        self.write('LICENSE', 'Synthetic\n')
        self.base = self.commit()
        (self.root / 'LICENSE').unlink()
        self.assertFalse(q.docs_only(self.entries()))
        with self.assertRaisesRegex(ValueError, 'scope not approved'):
            q.nonproduction_changes(self.root, self.base)

    def test_release_attribution_rejects_symlink(self):
        (self.root / 'LICENSE').symlink_to('README.md')
        self.assertFalse(q.docs_only(self.entries()))
        with self.assertRaisesRegex(ValueError, 'scope not approved'):
            q.nonproduction_changes(self.root, self.base)

    def test_release_attribution_rejects_executable(self):
        self.write('LICENSE', 'Synthetic\n')
        self.git('add', 'LICENSE')
        self.git('update-index', '--chmod=+x', 'LICENSE')
        (self.root / 'LICENSE').chmod(0o755)
        self.assertFalse(q.docs_only(self.entries()))
        with self.assertRaisesRegex(ValueError, 'scope not approved'):
            q.nonproduction_changes(self.root, self.base)

    def test_release_attribution_cannot_hide_source_deletion(self):
        self.write('LICENSE', 'Synthetic\n')
        (self.root / 'core/src/main/Test.kt').unlink()
        self.assertFalse(q.docs_only(self.entries()))
        with self.assertRaisesRegex(ValueError, 'scope not approved'):
            q.nonproduction_changes(self.root, self.base)


if __name__ == '__main__':
    unittest.main()
