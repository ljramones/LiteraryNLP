#!/usr/bin/env python3
"""Writes fixtures/lit002a/manifest-extensions/ (LIT-002A, F1): an invented two-chapter source whose
manifest carries optional extension members at the root and item level.

The extensions cover every JSON type the canonical model supports: nested objects, arrays with order,
null, false, empty strings, integers at the safe limits, and mixed scripts. They include two keys that
are equal only after Unicode normalisation, and a hidden spoiler canary that must never reach a reader.
The manifest is written readable and out of canonical member order on purpose; the reader accepts both.

Usage: make_extension_fixture.py [repository root]
"""
import hashlib
import json
import os
import sys


def typed_digest(domain, data):
    h = hashlib.sha256()
    h.update(b'literarynlp-digest\x00' + domain.encode('ascii') + b'\x00' + len(data).to_bytes(8, 'big') + data)
    return 'sha256:' + domain + ':' + h.hexdigest()


CANARY = 'EXT-CANARY-5Q: the lantern keeper drowns in the last chapter'


def main(argv):
    root = argv[1] if len(argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
    out = os.path.join(root, 'fixtures', 'lit002a', 'manifest-extensions')
    os.makedirs(out, exist_ok=True)
    c1 = ('Wren rowed the ferry across before the fog came down. The lantern keeper waved from the far bank.\n'
          '\n“Tomorrow,” said Wren, “we mend the rope.”\n').encode('utf-8')
    c2 = ('By morning the rope was mended and the river was quiet. Wren counted the passengers twice.\n').encode('utf-8')
    for name, data in (('c1.txt', c1), ('c2.txt', c2)):
        with open(os.path.join(out, name), 'wb') as f:
            f.write(data)
    manifest = {
        'x-shelf': {'colour': 'teal', 'tags': ['ferry', None, False, '', 'b', 'a'], 'empty': {}, 'nothing': None},
        'schema': 'literarynlp.manifest.v1',
        'items': [
            {'key': 'book/c2', 'role': 'prose', 'parentPath': ['book'], 'ordinals': {'reading': 2},
             'language': 'en', 'composition': 'WRITTEN', 'authorization': 'INCLUDED', 'processing': 'READ',
             'content': typed_digest('item-content.v1', c2), 'file': 'c2.txt',
             'x-review': {'pass': 2, 'done': True, 'flags': [False, None, 0]}},
            {'key': 'book/c1', 'role': 'prose', 'parentPath': ['book'], 'ordinals': {'reading': 1},
             'language': 'en', 'composition': 'WRITTEN', 'authorization': 'INCLUDED', 'processing': 'READ',
             'content': typed_digest('item-content.v1', c1), 'file': 'c1.txt',
             'x-private-note': CANARY,
             'x-scripts': 'Ferry · Паром · مِعْدِيَة · 渡し船 · ⛴️ · e\u0301',
             '\u00e9tat': 'precomposed key (U+00E9)',
             'e\u0301tat': 'decomposed key (e + U+0301)',
             'x-numbers': [0, -1, 9007199254740991, -9007199254740991]},
        ],
        'collection': 'ferry-series', 'universe': 'riverlands', 'work': 'ferry-book-ext', 'edition': 'draft-1',
        'branch': 'main',
    }
    with open(os.path.join(out, 'manifest.json'), 'w', encoding='utf-8', newline='\n') as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
        f.write('\n')


if __name__ == '__main__':
    main(sys.argv)
