"""Compares two output directories: bytes, except *.questions which are compared as JSON values."""
import json
import os
import sys

a, b = sys.argv[1], sys.argv[2]
names = sorted(os.listdir(a))
bad = []
for n in names:
    x = open(os.path.join(a, n), 'rb').read()
    y = open(os.path.join(b, n), 'rb').read()
    if x == y:
        continue
    if n.endswith('.questions') and json.loads(x) == json.loads(y):
        continue
    bad.append(n)
if set(names) != set(os.listdir(b)):
    bad.append('file sets differ')
print('%d outputs compared, %d different%s' % (len(names), len(bad), (': ' + ', '.join(bad)) if bad else ''))
sys.exit(1 if bad else 0)
