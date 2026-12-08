#!/usr/bin/env python3
"""Read-only check of JaCoCo worker snapshots; never generates coverage data."""
import hashlib
import io
import json
from pathlib import Path
import struct
import sys

NAMES = ('worker-valid.ec', 'worker-writable.ec', 'worker-malformed.ec', 'worker-locked.ec',
         'worker-render.ec', 'worker-page-rejected.ec', 'worker-text.ec', 'worker-search.ec')
PREFIX = b'org/vaachak/study/core/IsolatedPdfService'
PROBE_REQUIRED = (PREFIX, PREFIX + b'Kt')
RENDER_CLASS = b'org/vaachak/study/core/PdfPageWorker'
TEXT_CLASS = b'org/vaachak/study/core/PdfTextWorker'
REQUIRED = PROBE_REQUIRED + (RENDER_CLASS, TEXT_CLASS)
LIMIT = 256 * 1024
HEADER = bytes.fromhex('01 c0 c0 10 07')


def inspect(raw, *, all_classes=False):
    if not 5 < len(raw) <= LIMIT or not raw.startswith(HEADER):
        raise ValueError('Invalid or oversized JaCoCo snapshot')
    data = io.BytesIO(raw)
    data.seek(5)
    classes = {}
    sessions = 0

    def read(n):
        b = data.read(n)
        if len(b) != n:
            raise ValueError('Truncated execution data')
        return b

    def utf():
        return read(struct.unpack('>H', read(2))[0])

    def varint():
        value = 0
        for shift in range(0, 35, 7):
            byte = read(1)[0]
            value |= (byte & 127) << shift
            if byte < 128:
                return value
        raise ValueError('Invalid compact array length')

    while data.tell() < len(raw):
        block = read(1)[0]
        if block == 1:
            if read(4) != HEADER[1:]:
                raise ValueError('Incompatible header')
        elif block == 16:
            utf()
            read(16)
            sessions += 1
        elif block == 17:
            identity = read(8).hex()
            name = utf()
            count = varint()
            if not 0 < count <= LIMIT * 8:
                raise ValueError('Invalid probe count')
            bits = int.from_bytes(read((count + 7) // 8), 'little')
            if bits >> count:
                raise ValueError('Unexpected nonzero padding bits')
            if name in classes:
                prev_id, prev_count, prev_bits = classes[name]
                if (prev_id, prev_count) != (identity, count):
                    raise ValueError('Mixed class identity or probe count')
                bits |= prev_bits
            classes[name] = (identity, count, bits)
        else:
            raise ValueError(f'Unexpected block type {block:#x}')
    if not sessions:
        raise ValueError('Missing session information')
    for name in PROBE_REQUIRED:
        if name not in classes or not classes[name][2]:
            raise ValueError(f'No executed probes for {name.decode()}')
    return classes if all_classes else {name: classes[name] for name in REQUIRED if name in classes}


def verify(root):
    root = root.resolve(strict=True)
    report = {}
    union = {}
    for name in NAMES:
        found = list(root.rglob(name))
        if len(found) != 1 or found[0].is_symlink() or found[0].resolve() != found[0]:
            raise ValueError(f'Expected exactly one regular snapshot: {name}')
        raw = found[0].read_bytes()
        hits = inspect(raw)
        if name in ('worker-render.ec', 'worker-page-rejected.ec') and (
                RENDER_CLASS not in hits or not hits[RENDER_CLASS][2]):
            raise ValueError(f'No executed renderer probes in {name}')
        if name in ('worker-text.ec', 'worker-search.ec') and (
                TEXT_CLASS not in hits or not hits[TEXT_CLASS][2]):
            raise ValueError(f'No executed PDF text probes in {name}')
        report[name] = {'sha256': hashlib.sha256(raw).hexdigest(), 'bytes': len(raw), 'classes': {}}
        for cls, (identity, count, bits) in hits.items():
            prev_id, prev_count, prev_bits = union.get(cls, (identity, count, 0))
            if (identity, count) != (prev_id, prev_count):
                raise ValueError('Mixed worker class identities across snapshots')
            union[cls] = identity, count, prev_bits | bits
            report[name]['classes'][cls.decode()] = {'class_id': identity, 'probes': count, 'hit_probes': bits.bit_count()}
    report['union'] = {cls.decode(): {'class_id': i, 'probes': n, 'hit_probes': b.bit_count()}
                       for cls, (i, n, b) in union.items()}
    return report


if __name__ == '__main__':
    try:
        if len(sys.argv) != 2:
            raise ValueError('Usage: inspect-worker.py <core additional-output directory>')
        print(json.dumps(verify(Path(sys.argv[1])), indent=2))
        print('PASS: Eight snapshots contain actual worker probe records with consistent class identities', file=sys.stderr)
    except (OSError, ValueError, struct.error) as exc:
        sys.exit(f'STOP: {exc}')
