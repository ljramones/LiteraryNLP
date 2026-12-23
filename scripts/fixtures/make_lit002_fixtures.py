#!/usr/bin/env python3
"""Writes the LIT-002 invented acceptance fixture (02 §3) and its recorded reading.

Run from the repository root with `python3 -I scripts/fixtures/make_lit002_fixtures.py`.
Outputs fixtures/lit002/orr-kel/ (manifest.json and item texts) and
fixtures/lit002/recorded-reading-orr-kel.json. All prose is invented; the reading is a recording that
proves the workflow only and is never a measurement of reading quality.
"""
import hashlib, os

SHORT = {'"': '\\"', '\\': '\\\\', '\b': '\\b', '\f': '\\f', '\n': '\\n', '\r': '\\r', '\t': '\\t'}

def enc_str(s):
    out = ['"']
    for ch in s:
        if ch in SHORT:
            out.append(SHORT[ch])
        elif ord(ch) < 0x20:
            out.append('\\u%04x' % ord(ch))
        else:
            out.append(ch)
    out.append('"')
    return ''.join(out)

def enc(v):
    if v is None: return 'null'
    if v is True: return 'true'
    if v is False: return 'false'
    if isinstance(v, int): return str(v)
    if isinstance(v, str): return enc_str(v)
    if isinstance(v, list): return '[' + ','.join(enc(x) for x in v) + ']'
    if isinstance(v, dict):
        keys = sorted(v.keys(), key=lambda k: k.encode('utf-16-be'))
        return '{' + ','.join(enc_str(k) + ':' + enc(v[k]) for k in keys) + '}'
    raise TypeError(type(v))

def typed_digest(domain, data):
    h = hashlib.sha256()
    h.update(b'literarynlp-digest\x00' + domain.encode('ascii') + b'\x00' + len(data).to_bytes(8, 'big') + data)
    return 'sha256:%s:%s' % (domain, h.hexdigest())

L, R = '\u201c', '\u201d'
ITEMS = [
    ('v1/c1', 'v1-c1.txt', 10,
     L + 'I saw the ferryman cut the rope,' + R + ' said Orr. Behind the shutter, Kel heard every word.\n'
     'The ferryman wore a copper ring. Kel promised to return it on the third morning.\n'),
    ('v1/c2', 'v1-c2.txt', 20,
     'At dawn Kel remembered the storm. The mare beside the gate had a white mane.\n'
     + L + 'I saw it,' + R + ' said Kel.\n'),
    ('v2/c1', 'v2-c1.txt', 30,
     'The guild ledger listed two ferrymen. Both had signed as Ash.\n'
     'Orr admitted inventing the story about the rope.\n'),
]

def topic(kind, subjects, aspect):
    return {'world': 'riverlands', 'kind': kind, 'subjects': sorted(subjects), 'aspect': aspect}

def main():
    write(os.path.join('fixtures', 'lit002'))
    # The packaged demonstration reads the same bytes from the jar.
    write(os.path.join('literarynlp-core', 'src', 'main', 'resources', 'org', 'dynamisengine', 'literarynlp', 'cli',
                       'lit002'))

def write(root):
    src = os.path.join(root, 'orr-kel')
    os.makedirs(src, exist_ok=True)
    items = []
    for key, name, ordinal, text in ITEMS:
        data = text.encode('utf-8')
        with open(os.path.join(src, name), 'wb') as f:
            f.write(data)
        items.append({'key': key, 'parentPath': [key.split('/')[0]], 'ordinals': {'reading': ordinal}, 'role': 'prose',
                      'language': 'en', 'composition': 'WRITTEN', 'authorization': 'INCLUDED', 'processing': 'READ',
                      'content': typed_digest('item-content.v1', data), 'file': name})
    # A visible unwritten gap between the volumes: its title and synopsis are private and never projected.
    items.insert(2, {'key': 'v1/c3', 'parentPath': ['v1'], 'ordinals': {'reading': 25}, 'role': 'prose',
                     'language': 'en', 'composition': 'UNWRITTEN', 'authorization': 'INCLUDED',
                     'processing': 'PENDING', 'gapVisible': True, 'title': 'GAP-TITLE-CANARY-4R',
                     'synopsis': 'Kel returns the ring GAP-SYNOPSIS-CANARY-8M'})
    # An author note: a different role, so the default scope excludes it.
    note = 'Author note: NOTE-CANARY-2X the ring belonged to Ash all along.\n'.encode('utf-8')
    with open(os.path.join(src, 'note-1.txt'), 'wb') as f:
        f.write(note)
    items.append({'key': 'notes/n1', 'parentPath': ['notes'], 'ordinals': {'reading': 15}, 'role': 'note',
                  'language': 'en', 'composition': 'WRITTEN', 'authorization': 'INCLUDED', 'processing': 'READ',
                  'content': typed_digest('item-content.v1', note), 'file': 'note-1.txt'})
    manifest = {'schema': 'literarynlp.manifest.v1', 'collection': 'ferry-series', 'universe': 'riverlands',
                'work': 'ferry-book-1', 'edition': 'draft-3', 'branch': 'main', 'items': items}
    with open(os.path.join(src, 'manifest.json'), 'wb') as f:
        f.write(enc(manifest).encode('utf-8'))
    saw_it = L + 'I saw it,' + R + ' said Kel.'
    q1 = topic('reader-inference', ['o:kel-i-saw-it'], 'event identifiable')
    q2 = topic('identity', ['o:copper-ring', 'o:promised-ring'], 'same object')
    entries = [
        {'id': 'r1', 'kind': 'observation', 'text': 'Orr claims a sighting; Kel only hears the report.',
         'quotes': [L + 'I saw the ferryman cut the rope,' + R + ' said Orr.', 'Kel heard every word.']},
        {'id': 'r2', 'kind': 'observation', 'text': "Kel's later words leave the referent of 'it' open.",
         'quotes': [saw_it]},
        {'id': 'r3', 'kind': 'expectation', 'text': 'The promise to return the ring is an undertaking, not a return.',
         'quotes': ['Kel promised to return it on the third morning.']},
        {'id': 'r4', 'kind': 'interpretation',
         'text': "The admission challenges Orr's report without settling whether the rope was cut.",
         'quotes': ['Orr admitted inventing the story about the rope.']},
        {'id': 'q1', 'kind': 'question',
         'text': 'When Kel says ' + '\u2018I saw it\u2019' + ', should a reader be able to identify the event here?',
         'quotes': [saw_it], 'topic': q1, 'priority': 90, 'why': 'the only first-person sighting claim by Kel',
         'alternatives': [
             # F4 (LIT-002A): these answer only which event 'it' names. Whether Kel saw it needs separate
             # support, and a suspected lie is an interpretation; neither follows from the choice.
             {'id': 'cutting', 'label': 'Yes, Kel means the cutting of the rope',
              'consequence': '\u2018it\u2019 names the cutting; that Kel saw it stays Kel\u2019s own claim'},
             {'id': 'other', 'label': 'Yes, Kel means another event',
              'consequence': 'the line names another event; say which'},
             {'id': 'open', 'label': 'No, it should stay open',
              'consequence': 'which event Kel means stays deliberately open'}]},
        {'id': 'q2', 'kind': 'question', 'text': 'Is the copper ring the ferryman wore the ring Kel promised to return?',
         'quotes': ['The ferryman wore a copper ring.'], 'topic': q2, 'priority': 70,
         'why': 'the promise has a possible object link', 'alternatives': [
             {'id': 'same', 'label': 'Yes, the same ring', 'consequence': 'the promise concerns the ferryman'},
             {'id': 'different', 'label': 'No, another ring', 'consequence': 'the promise stays unlinked'}]},
        {'id': 'q3', 'kind': 'question', 'text': 'Can a reader tell what Kel saw?', 'quotes': [saw_it], 'topic': q1,
         'priority': 60, 'why': 'paraphrase of q1', 'alternatives': []},
        {'id': 'q4', 'kind': 'question', 'text': 'Should a later scene confirm what Kel saw?', 'quotes': [saw_it],
         'topic': topic('reader-inference', ['o:kel-i-saw-it'], 'later confirmation'), 'dependsOn': [q1],
         'priority': 50, 'why': 'follows from the answer to q1', 'alternatives': []},
        {'id': 'q5', 'kind': 'question', 'text': "Should the mare's white mane matter later?",
         'quotes': ['The mare beside the gate had a white mane.'],
         'topic': topic('detail', ['o:mare'], 'significance'), 'priority': 40, 'why': 'an unrelated detail',
         'alternatives': []},
        {'id': 'q6', 'kind': 'question', 'text': 'Is the copper ring the one Ash signed for?',
         'quotes': ['The ferryman wore a copper ring.'],
         'topic': topic('identity', ['o:copper-ring', 'o:ash-ring'], 'same object'), 'priority': 30,
         'why': 'overlaps the ring question', 'alternatives': []},
        {'id': 'q7', 'kind': 'question', 'text': "Is Orr's ring the ring Kel promised to return?",
         'quotes': ['The ferryman wore a copper ring.'],
         'topic': topic('identity', ['o:orrs-ring', 'o:promised-ring'], 'same object'), 'priority': 20,
         'why': 'the same question under an alias', 'alternatives': []},
    ]
    reading = {'schema': 'literarynlp.recorded-reading.v1',
               'reader': {'id': 'literarynlp.recorded-fixture-reader', 'version': 'fixture-2026-12-1', 'kind': 'RECORDED'},
               'settings': {'persona': 'first-time adult reader', 'note': 'invented recording; replay proves workflow only'},
               'complete': True,
               # K2 over the canonical manifest as SourceManifest.toCanonical defines it: items sorted
               # by key, without the loader-only `file` member.
               'source': {'manifest': typed_digest('manifest.v1', enc(dict(manifest, items=[
                   {k: v for k, v in i.items() if k != 'file'} for i in sorted(items, key=lambda i: i['key'])]))
                   .encode('utf-8')),
                          'view': 'RETROSPECTIVE'},
               'entries': entries}
    with open(os.path.join(root, 'recorded-reading-orr-kel.json'), 'wb') as f:
        f.write(enc(reading).encode('utf-8'))

if __name__ == '__main__':
    main()
