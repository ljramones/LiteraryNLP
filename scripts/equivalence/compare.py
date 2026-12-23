"""Compares two output directories.

    compare.py <dir-a> <dir-b> [--strict]

Default: bytes, except *.questions, which may differ only in JSON member order (the 0.1.0 and LIT-002
builds varied that order by JVM launch, see CHARACTERIZATION.md). With --strict (LIT-002A, both builds
after the F2 fix) every output must be byte-identical; a JSON-only match is reported and fails.
"""
import json
import os
import sys

a, b = sys.argv[1], sys.argv[2]
strict = '--strict' in sys.argv[3:]
names = sorted(os.listdir(a))
bad = []
json_only = []
for n in names:
    x = open(os.path.join(a, n), 'rb').read()
    y = open(os.path.join(b, n), 'rb').read() if os.path.exists(os.path.join(b, n)) else None
    if x == y:
        continue
    if y is not None and n.endswith('.questions') and json.loads(x) == json.loads(y):
        json_only.append(n)
        if not strict:
            continue
    bad.append(n)
if set(names) != set(os.listdir(b)):
    bad.append('file sets differ')
print('%d outputs compared (%s), %d different%s%s' % (
    len(names), 'byte for byte' if strict else 'bytes; questions as JSON', len(bad),
    (': ' + ', '.join(bad)) if bad else '',
    ('; JSON-equal only: ' + ', '.join(json_only)) if json_only else ''))
sys.exit(1 if bad else 0)
