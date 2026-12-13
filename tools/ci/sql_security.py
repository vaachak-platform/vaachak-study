#!/usr/bin/env python3
"""Conservative lexical SQL boundary guard for owned, versioned sources.
Not a data-flow analyzer. Review inventory changes as security changes.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[2]
INVENTORY = 'config/security/sql-exceptions.json'
SOURCE_SUFFIXES = {'.kt', '.kts', '.java', '.sql', '.sq'}
# Match identifiers even in comments/strings: deliberately conservative. Room @Query
# is upper-case and not matched; non-SQL query() calls require explicit review.
TOKENS = re.compile(r'\b(?:execSQL|executeSQL|rawQuery|RawQuery|SimpleSQLiteQuery|SupportSQLiteQuery|'
                    r'RoomRawQuery|SQLiteDatabase|SupportSQLiteDatabase|SQLiteOpenHelper|'
                    r'SupportSQLiteOpenHelper|compileStatement|openHelper|writableDatabase|'
                    r'readableDatabase|SQLiteStatement|SQLiteConnection|SQLiteDriver|'
                    r'SupportSQLiteStatement|SupportSQLiteProgram|SQLiteQuery|SQLiteCursor|'
                    r'RoomSQLiteQuery|SQLiteQueryBuilder|BundledSQLiteDriver|FrameworkSQLiteOpenHelperFactory|'
                    r'openOrCreateDatabase|openDatabase|useReaderConnection|useWriterConnection|beginTransaction|endTransaction|setTransactionSuccessful)\b')
QUERY = re.compile(r'\bquery\s*\(')
# Java translates Unicode escapes before lexical analysis. Decode ordinary escapes
# conservatively for Java only; unusual multi-pass or obfuscated constructs need review.
JAVA_ESCAPE = re.compile(r'\\u+([0-9a-fA-F]{4})')


def sha(data):
    return hashlib.sha256(data).hexdigest()


def source_paths(root):
    raw = subprocess.check_output(['git', 'ls-files', '-z', '--cached', '--others', '--exclude-standard'], cwd=root)
    deleted = subprocess.check_output(['git', 'ls-files', '-z', '--deleted'], cwd=root).split(b'\0')
    for name in sorted(set(raw.split(b'\0')) - set(deleted) - {b''}):
        path = Path(name.decode('utf-8', errors='strict'))
        if path.suffix.lower() in SOURCE_SUFFIXES:
            yield path


def hits(path, data):
    text = data.decode('utf-8', errors='strict')
    if path.suffix.lower() == '.java':
        text = JAVA_ESCAPE.sub(lambda m: chr(int(m.group(1), 16)), text)
    result = []
    if path.suffix.lower() in {'.sql', '.sq'}:
        result.append((1, 'standalone SQL source'))
    for i, line in enumerate(text.splitlines(), 1):
        for match in TOKENS.finditer(line):
            result.append((i, match.group()))
    for match in QUERY.finditer(text):
        entry = (text.count('\n', 0, match.start()) + 1, 'query(')
        if entry not in result:
            result.append(entry)
    return result


def inspect(root, entries):
    errors = []
    seen = set()
    for path in source_paths(root):
        key = path.as_posix()
        full = root / path
        if full.is_symlink() or not full.is_file():
            errors.append(f'{key}: missing or symlink source')
            continue
        data = full.read_bytes()
        findings = hits(path, data)
        if not findings:
            continue
        seen.add(key)
        record = entries.get(key)
        if record is None or record.get('sha256') != sha(data):
            errors.extend(f'{key}:{line}: unapproved SQL boundary token {token}' for line, token in findings)
        elif not record.get('reason') or record.get('kind') not in {'test-only', 'non-sql'}:
            errors.append(f'{key}: malformed exception')
        elif record['kind'] == 'test-only' and '/src/androidTest/' not in key:
            errors.append(f'{key}: test exception outside androidTest')
        elif record.get('hits') != [[line, token] for line, token in findings]:
            errors.append(f'{key}: exception token inventory differs')
    errors.extend(f'{path}: stale exception; remove and review' for path in sorted(set(entries) - seen))
    return errors


SCHEMA_DIR = 'core/schemas/org.vaachak.study.core.StudyDatabase'
# Expected v7 plaintext fields are explicitly enumerated. Every other column must be BLOB.
V7 = {
    'profiles': ('id:T active:I', 'name goal'),
    'documents': ('id:T profileId:T editionToken:T pendingRemoval:I', 'sha256 format filename title author sizeBytes addedAt readingPosition'),
    'epub_bookmarks': ('id:T documentId:T profileId:T editionToken:T', 'locator addedAt'),
    'pdf_bookmarks': ('documentId:T profileId:T editionToken:T pageToken:T', 'page'),
    'workspaces': ('id:T profileId:T', 'name'),
    'workspace_members': ('workspaceId:T documentId:T', ''),
    'vault_keys': ('profileId:T epoch:I', 'proof'),
    'vault_notebooks': ('profileId:T id:T epoch:I revision:I', 'envelope'),
    'vault_notes': ('profileId:T id:T notebookId:T sourceId:T kind:I epoch:I revision:I', 'envelope'),
}

def validate_schema(root, allow_unbuilt=False):
    folder = root / SCHEMA_DIR
    for v in range(1, 7):
        if (folder / f'{v}.json').exists():
            raise ValueError('Retired development schema still active: ' + str(v))
    schema = folder / '7.json'
    if not schema.exists() and allow_unbuilt:
        return
    if not schema.is_file() or schema.is_symlink():
        raise ValueError('Room-generated v7 schema required')
    db = json.loads(schema.read_text())['database']
    if db['version'] != 7 or not db.get('identityHash'):
        raise ValueError('Unexpected Room schema version or identity')
    actual = {entity['tableName']: {field['columnName']: field['affinity'] for field in entity['fields']}
              for entity in db['entities']}
    expected = {}
    for table, (routing, ciphertext) in V7.items():
        columns = {name: {'T':'TEXT','I':'INTEGER'}[kind] for name,kind in (pair.split(':') for pair in routing.split())}
        columns.update({name:'BLOB' for name in ciphertext.split()})
        expected[table] = columns
    if actual != expected:
        raise ValueError('Unexpected v7 columns or plaintext affinity: ' + str(actual))
    print('PASS: v7 schema column classification (nine tables)')
    current = folder / '8.json'
    if not current.is_file() or current.is_symlink():
        raise ValueError('Room-generated v8 schema required')
    db8 = json.loads(current.read_text())['database']
    if db8['version'] != 8 or not db8.get('identityHash') or db8['identityHash'] == db['identityHash']:
        raise ValueError('Unexpected v8 identity')
    old_entities = {entity['tableName']: entity for entity in db['entities']}
    entities = {entity['tableName']: entity for entity in db8['entities']}
    new = entities.pop('vault_learning', None)
    if entities != old_entities or new is None:
        raise ValueError('v8 must preserve all v7 entities and add only vault_learning')
    fields = {f['columnName']: (f['affinity'], f['notNull']) for f in new['fields']}
    if fields != {'profileId': ('TEXT', True), 'id': ('TEXT', True), 'epoch': ('INTEGER', True),
                  'revision': ('INTEGER', True), 'envelope': ('BLOB', True)}:
        raise ValueError('Unexpected learning columns or plaintext affinity')
    if new['primaryKey'] != {'autoGenerate': False, 'columnNames': ['profileId', 'id']}:
        raise ValueError('Unexpected learning primary key')
    if new.get('foreignKeys') != [{'table': 'profiles', 'onDelete': 'RESTRICT', 'onUpdate': 'NO ACTION',
                                  'columns': ['profileId'], 'referencedColumns': ['id']}]:
        raise ValueError('Unexpected learning foreign key')
    if new.get('indices'):
        raise ValueError('Unexpected learning indices')
    print('PASS: v8 additive ciphertext-only learning schema (ten tables)')


def check(root, allow_unbuilt=False):
    doc = json.loads((root / INVENTORY).read_text())
    if doc.get('version') != 2 or not isinstance(doc.get('exceptions'), dict):
        raise ValueError('invalid exception manifest')
    errors = inspect(root, doc['exceptions'])
    for error in errors:
        print(error, file=sys.stderr)
    if errors:
        raise SystemExit(1)
    validate_schema(root, allow_unbuilt)
    print(f'PASS: SQL boundary guard ({len(doc["exceptions"])} reviewed file fingerprints)')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=ROOT)
    args = parser.parse_args()
    check(args.root.resolve())
