#!/usr/bin/env python3
"""Fail-closed CI classification from complete Git tree changes, not PR labels."""
import json
import os
from pathlib import Path, PurePosixPath
import posixpath
import re
import subprocess
import sys
from urllib.parse import unquote, urlsplit

ROOT = Path(__file__).resolve().parents[2]
ROOT_DOCS = frozenset({'README.md', 'ROADMAP.md', 'ARCHITECTURE.md', 'SECURITY.md', 'CONTRIBUTING.md'})
DOC_DIRS = frozenset({'adr', 'product', 'security', 'testing'})
CI_FILES = frozenset({
    '.github/workflows/android.yml', '.github/workflows/lint.yml',
    '.github/workflows/sonar.yml', '.github/workflows/codeql.yml',
    '.github/workflows/security-scan.yml', '.github/workflows/documentation.yml',
    'tools/ci/ci_scope.py', 'tools/ci/test_ci_scope.py',
    'tools/ci/sonar_quality.py', 'tools/ci/test_sonar_quality.py',
    'tools/ci/test_worker_coverage.py',
    # Exact host visual QA paths; still require FULL qualification.
    'tools/qa/requirements-visual.txt', 'tools/qa/native_goldens.py',
})
# S06 release attribution: ordinary files only; still require FULL CI.
LICENSING_FILES = frozenset({
    'LICENSE',
    'NOTICE',
    'docs/legal/RELEASE_RUNTIME_ARTIFACTS.tsv',
    'docs/legal/TEST_ASSETS.md',
    'docs/legal/TEST_ASSET_INVENTORY.tsv',
    'docs/legal/THIRD_PARTY_LICENSES.md',
    'study/src/main/assets/third-party-s024/desugar-jdk-libs-2.1.5-ADDITIONAL_LICENSE_INFO.txt',
    'study/src/main/assets/third-party-s024/desugar-jdk-libs-2.1.5-ASSEMBLY_EXCEPTION.txt',
    'study/src/main/assets/third-party-s024/desugar-jdk-libs-2.1.5-LICENSE.txt',
    'study/src/main/assets/third-party-s024/notices/68834f116f8ff545f05d14753357b620748156d60ee36b26beab4cb3f317efe4',
    'study/src/main/assets/third-party-s024/recovered-upstream-index.json',
    'study/src/main/assets/third-party-s024/recovered-upstream-notices.txt',
})

MODES = {'A': (':000000', '100644'), 'M': (':100644', '100644'),
         'D': (':100644', '000000')}


def git(root, *args):
    return subprocess.check_output(['git', '-C', str(root), *args])


def sha(value):
    if not isinstance(value, str) or not re.fullmatch(r'[0-9a-f]{40}', value):
        raise ValueError('Invalid event commit SHA')
    return value


def markdown_path(name):
    p = PurePosixPath(name)
    return (name in ROOT_DOCS or
            (len(p.parts) >= 2 and p.parts[0] == 'docs' and p.suffix == '.md'
             and (len(p.parts) == 2 or p.parts[1] in DOC_DIRS)
             and '..' not in p.parts and all(not part.startswith('.') for part in p.parts)))


def allowed_nonproduction_path(name):
    return markdown_path(name) or name in CI_FILES or name in LICENSING_FILES


def changes(root, base, head):
    base, head = sha(base), sha(head)
    raw = git(root, 'diff', '--raw', '--no-abbrev', '--no-renames', '-z', base, head, '--')
    if not raw:
        return []
    if not raw.endswith(b'\0'):
        raise ValueError('Incomplete Git diff')
    fields = raw[:-1].split(b'\0')
    if len(fields) % 2:
        raise ValueError('Malformed Git diff')
    result = []
    for header, path in zip(fields[::2], fields[1::2]):
        old, new, _, _, status = header.decode('ascii').split()
        result.append((path.decode('utf-8'), status, old, new))
    if len({x[0] for x in result}) != len(result):
        raise ValueError('Duplicate Git path')
    return result


def ordinary(entry):
    _, status, old, new = entry
    return MODES.get(status) == (old, new)


def docs_only(entries):
    return bool(entries) and all(ordinary(e) and markdown_path(e[0]) for e in entries)


def merge_base(root, base, head):
    return sha(git(root, 'merge-base', sha(base), sha(head)).decode().strip())


def nonproduction_changes(root, base):
    head = sha(git(root, 'rev-parse', 'HEAD').decode().strip())
    entries = changes(root, merge_base(root, base, head), head)
    if not entries:
        raise ValueError('No explicit non-production changes to qualify')
    for e in entries:
        if e[0] in LICENSING_FILES and (not ordinary(e) or e[1] == 'D'):
            raise ValueError(f'Non-production scope not approved: {e[0]}')
        preserved_executable = (e[0] in CI_FILES and e[1:] == ('M', ':100755', '100755'))
        if not (ordinary(e) or preserved_executable) or not allowed_nonproduction_path(e[0]):
            raise ValueError(f'Non-production scope not approved: {e[0]}')
    return sorted(e[0] for e in entries)


def event_scope(root, event_name, event):
    if event_name == 'pull_request':
        pr = event['pull_request']
        head = sha(pr['head']['sha'])
        base = merge_base(root, pr['base']['sha'], head)
    elif event_name == 'push':
        head, base = sha(event['after']), sha(event['before'])
        if base == '0' * 40 or subprocess.run(
                ['git', '-C', str(root), 'merge-base', '--is-ancestor', base, head],
                stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode != 0:
            return None, None, []  # unknown push scope: run full pipeline
    else:
        return None, None, []  # scheduled/manual/other: full pipeline
    return base, head, changes(root, base, head)


# Deliberately modest Markdown checks: common inline links/images and reference
# definitions outside fenced and inline code, not a full CommonMark parser.
INLINE = re.compile(r'!?\[[^\]\n]*\]\(\s*(?:<([^>\n]+)>|([^\s()]+))')
REFERENCE = re.compile(r'^ {0,3}\[[^\]\n]+\]:\s*(?:<([^>\n]+)>|([^\s]+))')


def links(text):
    found = set()
    fence = None
    for line in text.splitlines():
        mark = re.match(r'^ {0,3}(`{3,}|~{3,})', line)
        if mark:
            token = mark.group(1)
            if fence is None:
                fence = token
            elif token[0] == fence[0] and len(token) >= len(fence) and not line[mark.end():].strip():
                fence = None
            continue
        if fence is not None or line.startswith(('    ', '\t')):
            continue
        line = re.sub(r'(`+).*?\1', '', line)
        for match in list(INLINE.finditer(line)) + list(REFERENCE.finditer(line)):
            found.add(match.group(1) or match.group(2))
    return found


def read_blob(root, revision, path):
    return git(root, 'show', f'{revision}:{path}').decode('utf-8')


def target_path(source, link):
    parsed = urlsplit(link)
    if parsed.scheme or parsed.netloc or not parsed.path:
        return None
    raw = unquote(parsed.path)
    if raw.startswith('/'):
        # Root-relative GitHub website paths are not local repository links.
        return None
    target = posixpath.normpath(posixpath.join(posixpath.dirname(source), raw))
    if target == '..' or target.startswith('../') or '\x00' in target:
        raise ValueError(f'Local link escapes repository: {source}: {link}')
    return target


def validate_docs(root, base, head, entries):
    if not head:
        return 0
    checked = 0
    for path, status, old, new in entries:
        if not markdown_path(path) or not ordinary((path, status, old, new)) or status == 'D':
            continue
        current = read_blob(root, head, path)
        if '\x00' in current or re.search(r'^(?:<<<<<<< |>>>>>>> )', current, re.M):
            raise ValueError(f'Binary content or conflict marker: {path}')
        previous = read_blob(root, base, path) if status == 'M' else ''
        for link in sorted(links(current) - links(previous)):
            target = target_path(path, link)
            if target is not None and target != '.' and subprocess.run(
                    ['git', '-C', str(root), 'cat-file', '-e', f'{head}:{target}'],
                    stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode:
                raise ValueError(f'New local link target missing: {path}: {link}')
        checked += 1
    # Detect links to deleted Markdown paths in the remaining eligible docs.
    deleted = {e[0] for e in entries if e[1] == 'D' and markdown_path(e[0])}
    if deleted:
        for raw in git(root, 'ls-tree', '-r', '--name-only', '-z', head).split(b'\0'):
            path = raw.decode('utf-8')
            if markdown_path(path):
                for link in links(read_blob(root, head, path)):
                    if target_path(path, link) in deleted:
                        raise ValueError(f'Documentation link points to deleted path: {path}: {link}')
    return checked


def main():
    event = json.loads(Path(os.environ['GITHUB_EVENT_PATH']).read_text())
    base, head, entries = event_scope(ROOT, os.environ['GITHUB_EVENT_NAME'], event)
    lightweight = docs_only(entries)
    if lightweight:
        # Validate content before allowing expensive steps to be omitted.
        validate_docs(ROOT, base, head, entries)
    if len(sys.argv) == 2 and sys.argv[1] == 'validate':
        count = validate_docs(ROOT, base, head, entries)
        print(f'PASS: {count} changed documentation files checked; new common local links verified')
    elif len(sys.argv) != 1:
        raise ValueError('Usage: ci_scope.py [validate]')
    print('CI scope: ' + ('DOCUMENTATION_ONLY' if lightweight else 'FULL'))
    print(json.dumps({'base': base, 'head': head, 'changes': entries}, ensure_ascii=True))
    output = os.environ.get('GITHUB_OUTPUT')
    if len(sys.argv) == 1 and not output:
        raise ValueError('Missing GitHub step output destination')
    if output:
        with open(output, 'a', encoding='utf-8') as out:
            out.write('full=' + ('false' if lightweight else 'true') + '\n')


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, KeyError, TypeError, subprocess.CalledProcessError) as exc:
        sys.exit(f'STOP: {exc}')
