#!/usr/bin/env python3
import tempfile
import unittest
from pathlib import Path
import subprocess
import sql_security as guard


class SqlGuardTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        subprocess.run(['git', 'init', '-q', str(self.root)], check=True)

    def tearDown(self):
        self.tmp.cleanup()

    def write(self, name, data):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        return path

    def test_bound_room_query_allowed(self):
        self.write('core/src/main/A.kt', b'@Query("SELECT * FROM profiles WHERE id = :id")\nfun find(id: String): Profile?')
        self.assertEqual([], guard.inspect(self.root, {}))

    def test_direct_calls_and_aliases_blocked(self):
        for source in [b'db.execSQL(sql)', b'import androidx.room.RawQuery as R', b'val h = db.openHelper', b'db.query\n (sql)', b'val x = SQLiteConnection']:
            self.write('core/src/main/A.kt', source)
            self.assertTrue(guard.inspect(self.root, {}), source)

    def test_standalone_sql_blocked(self):
        self.write('core/new.sql', b'SELECT 1;')
        self.assertTrue(guard.inspect(self.root, {}))

    def test_java_unicode_escape(self):
        self.write('core/src/main/A.java', b'db.exec\\u0053QL(sql);')
        self.assertTrue(guard.inspect(self.root, {}))

    def test_exception_cannot_grow_or_move(self):
        name = 'core/src/androidTest/A.kt'
        raw = b'db.execSQL("SELECT 1")'
        path = self.write(name, raw)
        entry = {'sha256': guard.sha(raw), 'kind': 'test-only', 'reason': 'synthetic fixture',
                 'hits': [list(x) for x in guard.hits(Path(name), raw)]}
        self.assertEqual([], guard.inspect(self.root, {name: entry}))
        path.write_bytes(raw + b'\ndb.execSQL(other)')
        self.assertTrue(guard.inspect(self.root, {name: entry}))
        path.unlink()
        self.write('core/src/main/A.kt', raw)
        self.assertTrue(guard.inspect(self.root, {'core/src/main/A.kt': entry}))

    def test_non_sql_debug_provider_is_fingerprinted_not_excluded(self):
        name = 'study/src/debug/kotlin/org/vaachak/reader/study/EpubSentinelProvider.kt'
        raw = b'override fun query(uri: Uri, projection: Array<String>?): Cursor? = null'
        path = self.write(name, raw)
        self.assertTrue(guard.inspect(self.root, {}))
        entry = {'sha256': guard.sha(raw), 'kind': 'non-sql', 'reason': 'null provider query',
                 'hits': [list(x) for x in guard.hits(Path(name), raw)]}
        self.assertEqual([], guard.inspect(self.root, {name: entry}))
        path.write_bytes(raw + b'\ndb.execSQL(sql)')
        self.assertTrue(guard.inspect(self.root, {name: entry}))
        self.write('study/src/debug/NewProvider.kt', raw)
        self.assertTrue(guard.inspect(self.root, {name: entry}))

    def test_stale_exception_fails(self):
        self.assertTrue(guard.inspect(self.root, {'gone.kt': {'kind': 'test-only'}}))

    def test_untracked_source_is_scanned(self):
        self.write('new.kt', b'db.rawQuery(sql, args)')
        self.assertTrue(guard.inspect(self.root, {}))


if __name__ == '__main__':
    unittest.main()
