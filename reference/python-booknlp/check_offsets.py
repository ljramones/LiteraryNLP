"""Sanity-check BookNLP .tokens offsets against the input text.

    python3 -I check_offsets.py <input.txt> <book.tokens>     # prints a JSON report

BookNLP reads the input with open(filename).read() (english_booknlp.py:339); under -X utf8
that is UTF-8 with universal-newline translation (CRLF and lone CR become LF). Its
byte_onset/byte_offset columns are spaCy character offsets (tok.idx, idx + len(text)) into
that string, i.e. Unicode code points, end-exclusive, despite the "byte" names.

For every token this checks whether the "word" column equals the slice [byte_onset,
byte_offset) of
  - "translated": the text as Python read it (UTF-8, newline translation)   <- expected
  - "raw": the file decoded as UTF-8 without newline translation (CR kept)
  - "utf8_bytes": the raw file bytes (to show the offsets are not byte offsets)
and how many tokens would get a different onset if offsets were UTF-16 code units
(what java.lang.String indices are) instead of code points.
Uses only the standard library; never writes anything.
"""

import json
import re
import sys
from bisect import bisect_left


def filter_ws(text):
    # Same as booknlp/common/pipelines.py SpacyPipeline.filter_ws (applied to the word column).
    text = re.sub(" ", "S", text)
    text = re.sub("[\n\r]", "N", text)
    return re.sub("\t", "T", text)


def read_tokens(path):
    with open(path, encoding="utf-8", newline="") as f:
        lines = f.read().split("\n")
    header = lines[0].split("\t")
    rows = []
    for line in lines[1:]:
        if line == "":
            continue
        cols = line.split("\t")
        if len(cols) != len(header):
            raise ValueError("bad row in %s: %r" % (path, line))
        rows.append(dict(zip(header, cols)))
    return header, rows


def main(input_path, tokens_path):
    raw_bytes = open(input_path, "rb").read()
    raw = raw_bytes.decode("utf-8")
    with open(input_path, encoding="utf-8") as f:  # newline=None: universal newlines
        translated = f.read()
    header, rows = read_tokens(tokens_path)

    cr_positions = [i for i, c in enumerate(raw) if c == "\r"]
    crlf = [p for p in cr_positions if raw[p + 1:p + 2] == "\n"]
    crlf_lf_translated = [p - k for k, p in enumerate(crlf)]  # index of each CRLF's LF after translation
    counts = {"translated": 0, "raw": 0, "utf8_bytes": 0, "length_consistent": 0}
    utf16_differs = 0
    first_raw_mismatch = None
    after_cr = after_cr_match_shifted = 0
    mismatches_translated = []

    for r in rows:
        word = r["word"]
        on, off = int(r["byte_onset"]), int(r["byte_offset"])
        if off - on == len(word):
            counts["length_consistent"] += 1
        if filter_ws(translated[on:off]) == word:
            counts["translated"] += 1
        else:
            mismatches_translated.append({"token": int(r["token_ID_within_document"]), "word": word,
                                          "onset": on, "offset": off, "slice": translated[on:off]})
        if filter_ws(raw[on:off]) == word:
            counts["raw"] += 1
        elif first_raw_mismatch is None:
            first_raw_mismatch = {"token": int(r["token_ID_within_document"]), "word": word,
                                  "onset": on, "offset": off, "raw_slice": raw[on:off]}
        if raw_bytes[on:off] == word.encode("utf-8"):
            counts["utf8_bytes"] += 1
        if len(translated[:on].encode("utf-16-le")) // 2 != on:
            utf16_differs += 1
        # Translated index i maps to raw index i + (number of CRLF pairs whose LF lies before i).
        shift = bisect_left(crlf_lf_translated, on)
        if shift:
            after_cr += 1
            if filter_ws(raw[on + shift:off + shift]) == word:
                after_cr_match_shifted += 1

    def line_of(idx):
        return raw.count("\n", 0, idx) + 1

    report = {
        "input": input_path,
        "tokens_file": tokens_path,
        "input_utf8_bytes": len(raw_bytes),
        "input_code_points_raw": len(raw),
        "input_code_points_translated": len(translated),
        "input_utf16_units_translated": len(translated.encode("utf-16-le")) // 2,
        "carriage_returns": [{"raw_code_point_index": p, "line": line_of(p),
                              "followed_by_lf": p + 1 < len(raw) and raw[p + 1] == "\n"}
                             for p in cr_positions],
        "tokens": len(rows),
        "match_translated_codepoints": counts["translated"],
        "match_raw_codepoints": counts["raw"],
        "match_utf8_byte_slices": counts["utf8_bytes"],
        "offset_minus_onset_equals_len_word": counts["length_consistent"],
        "tokens_after_crlf": after_cr,
        "tokens_after_crlf_matching_raw_when_shifted_by_crlf_count": after_cr_match_shifted,
        "first_raw_mismatch": first_raw_mismatch,
        "tokens_whose_utf16_onset_differs_from_codepoint_onset": utf16_differs,
        "mismatches_translated": mismatches_translated,
    }
    json.dump(report, sys.stdout, ensure_ascii=False, indent=2)
    sys.stdout.write("\n")
    return 0 if counts["translated"] == len(rows) else 1


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    sys.exit(main(sys.argv[1], sys.argv[2]))
