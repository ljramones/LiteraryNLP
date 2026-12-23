#!/usr/bin/env python3
"""Independent oracle for LiteraryNLP K1 canonical JSON and K2 typed digests.

Writes fixtures/contracts/canonical-json.v1.json. Run with `python3 -I scripts/contracts/canonical_json_vectors.py`.
This implementation shares no code with the Java one: keys sort by UTF-16 code units, strings escape
only '"', '\\' and C0 controls, integers only, UTF-8 without BOM.
"""
import hashlib, json, os, sys

MAX_SAFE = 2**53 - 1
SHORT = {'"': '\\"', '\\': '\\\\', '\b': '\\b', '\f': '\\f', '\n': '\\n', '\r': '\\r', '\t': '\\t'}

def enc_str(s):
    out = ['"']
    for ch in s:
        if ch in SHORT:
            out.append(SHORT[ch])
        elif ord(ch) < 0x20:
            out.append('\\u%04x' % ord(ch))
        elif 0xD800 <= ord(ch) <= 0xDFFF:
            raise ValueError('lone surrogate')
        else:
            out.append(ch)
    out.append('"')
    return ''.join(out)

def enc(v):
    if v is None: return 'null'
    if v is True: return 'true'
    if v is False: return 'false'
    if isinstance(v, int):
        if abs(v) > MAX_SAFE: raise ValueError('unsafe integer')
        return str(v)
    if isinstance(v, float): raise ValueError('fraction')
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

ACCEPT = [
    ('empty object', '{ }'),
    ('scalars', '[true, false, null, 0, -1, 9007199254740991, -9007199254740991]'),
    ('key order by UTF-16 code units', '{"\ue000": 1, "\U0001F600": 2, "b": 3, "a": 4, "B": 5, "": 6}'),
    ('nested and sorted', '{"z": {"y": [1, {"b": 2, "a": 1}], "x": "w"}, "a": []}'),
    ('escapes', '{"s": "quote \\" backslash \\\\ slash \\/ tab \\t nl \\n cr \\r ff \\f bs \\b nul \\u0000 us \\u001F"}'),
    ('raw non-ASCII kept', '{"t": "Rene\\u0301e saw \\ud842\\udfb7\\u5ddd \\u2028 \\u2029 \\u007f caf\\u00e9"}'),
    ('prose is not normalised', '["e\\u0301", "\\u00e9"]'),
    ('null differs from absent', '{"present": null}'),
    ('emoji and flag', '{"e": "\\ud83d\\udc69\\u200d\\ud83d\\udc67 \\ud83c\\uddef\\ud83c\\uddf5"}'),
]

REJECT = [
    ('duplicate key', b'{"a":1,"a":2}'),
    ('escaped lone high surrogate', b'["\\ud800"]'),
    ('escaped lone low surrogate', b'["\\udc00"]'),
    ('fraction', b'[1.5]'),
    ('exponent', b'[1e3]'),
    ('negative zero', b'[-0]'),
    ('leading zero', b'[01]'),
    ('integer above 2^53-1', b'[9007199254740992]'),
    ('byte-order mark', b'\xef\xbb\xbf{}'),
    ('malformed UTF-8', b'["\xc3\x28"]'),
    ('overlong UTF-8', b'["\xc0\xaf"]'),
    ('encoded surrogate in UTF-8', b'["\xed\xa0\x80"]'),
    ('unescaped control character', b'["a\x01b"]'),
    ('trailing comma', b'[1,]'),
    ('trailing content', b'{} {}'),
    ('single quotes', b"['a']"),
    ('invalid escape', b'["\\x41"]'),
]

NOT_CANONICAL = [
    ('whitespace', b'{ "a": 1 }'),
    ('unsorted keys', b'{"b":1,"a":2}'),
    ('needless escape', b'["\\u0041"]'),
    ('escaped slash', b'["\\/"]'),
    ('uppercase hex escape', b'["\\u001F"]'),
]

def main():
    root = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
    accept = []
    for name, text in ACCEPT:
        value = json.loads(text)
        canon = enc(value).encode('utf-8')
        accept.append({'name': name, 'input': text, 'canonicalHex': canon.hex(),
                       'digest': typed_digest('export.v1', canon)})
    doc = {
        'schema': 'literarynlp.canonical-json-vectors.v1',
        'rules': 'literarynlp.canonical-json.v1',
        'generator': 'scripts/contracts/canonical_json_vectors.py (independent Python oracle)',
        'digestRule': 'sha256(b"literarynlp-digest" 0x00 domain 0x00 uint64be(len) bytes), wire sha256:<domain>:<hex>',
        'accept': accept,
        'reject': [{'name': n, 'inputHex': b.hex()} for n, b in REJECT],
        'notCanonical': [{'name': n, 'inputHex': b.hex()} for n, b in NOT_CANONICAL],
        'domainVectors': [
            {'domain': d, 'bytesHex': b.hex(), 'digest': typed_digest(d, b)}
            for d, b in [('item-content.v1', b''), ('item-content.v1', b'abc'), ('scope.v1', b'abc'),
                         ('journal-request.v1', '{"a":"é"}'.encode('utf-8'))]
        ],
    }
    out = os.path.join(root, 'fixtures', 'contracts', 'canonical-json.v1.json')
    with open(out, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(doc, f, ensure_ascii=True, indent=2)
        f.write('\n')
    print('wrote', os.path.relpath(out, root), len(accept), 'accept', len(REJECT), 'reject')

if __name__ == '__main__':
    main()
