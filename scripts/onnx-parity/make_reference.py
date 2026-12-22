"""Writes the tokenizer and embedding parity reference for literarynlp-onnx.

Reads a LOCAL all-MiniLM-L6-v2 ONNX export (never downloads anything) and, for a fixed list of
inputs, records what Hugging Face ``tokenizers`` produces from ``tokenizer.json`` (ids, type ids,
attention mask, pieces, word indices and offsets) and what Python ``onnxruntime`` produces from
``model.onnx`` after mean pooling with the attention mask and L2 normalisation (the
sentence-transformers convention for this model). The output is derived data only: no weights.

Offsets: ``tokenizers`` reports offsets in Unicode code points of the original string. Java strings
index UTF-16 code units, so both units are written. Special tokens have no span and are written
with ``null`` offsets.

Run through scripts/setup-onnx-parity.sh, which pins the tool versions.
"""

import argparse
import hashlib
import json
import os
import platform
import sys
import time
import unicodedata

import numpy as np
import onnxruntime as ort
import tokenizers
from tokenizers import Tokenizer, normalizers

MODEL_FILES = [
    "model.onnx",
    "tokenizer.json",
    "vocab.txt",
    "config.json",
    "tokenizer_config.json",
    "special_tokens_map.json",
]

LONG_PARAGRAPH = (
    "Mara Quill reached Harrowgate on 3 March 1871, two hours after dark. The sign above the inn "
    "read in black brushstrokes, and beneath it someone had painted a red lantern for travellers "
    "who could not read it. "
)

# Hard cases: (id, text, note). Ids are stable; the Java tests key on them.
HARD_CASES = [
    ("curly-quotes", "\u201cYou\u2019ll want the crossing,\u201d Kenji said. \u2018Fine,\u2019 she said.",
     "curly double and single quotes, apostrophe as U+2019"),
    ("straight-quotes", "\"You'll want it,\" he said. 'Fine,' she said. Rock 'n' roll, O'Brien's.",
     "ASCII quotes and apostrophes"),
    ("em-dash", "She paused\u2014then ran\u2014faster than before \u2014 and stopped.",
     "em dashes with and without spaces"),
    ("en-dash-hyphen", "Pages 10\u201312 of a well-known, self-made man's ledger -- twice.",
     "en dash, hyphens, double hyphen"),
    ("ellipsis", "Wait\u2026 what... no. . . Fine\u2026", "U+2026 and three full stops"),
    ("zoe-nfc", "Zo\u00eb Brandt met her at the gate.", "Zoe with U+00EB (NFC)"),
    ("zoe-nfd", "Zoe\u0308 Brandt met her at the gate.", "Zoe with e + U+0308 (NFD)"),
    ("cjk-han", "The sign read \u6708\u898b\u5c4b in black brushstrokes.", "Han characters"),
    ("cjk-kana-hangul", "\u3072\u3089\u304c\u306a \u30ab\u30bf\u30ab\u30ca \ud55c\uad6d\uc5b4",
     "Hiragana, Katakana, Hangul (Hangul decomposes to jamo under NFD)"),
    ("cjk-extensions", "x\U0002A700x x\U0002B820x x\U0002B920x x\U00030000x x\uF900x x\u3007x",
     "between letters: Ext C (split), U+2B820 in the gap the reference skips (kept), U+2B920 (split), "
     "Ext G (kept), a compatibility ideograph (split, then NFD), U+3007 (kept)"),
    ("emoji-lantern", "a red lantern \U0001F3EE for travellers", "emoji alone between spaces"),
    ("emoji-attached", "lantern\U0001F3EElight and \U0001F3EE\U0001F3EE!", "emoji attached to letters"),
    ("emoji-sequences",
     "\U0001F469\u200D\U0001F469\u200D\U0001F467 \U0001F44D\U0001F3FD \U0001F1EF\U0001F1F5 1\uFE0F\u20E3 \u2764\uFE0F",
     "ZWJ family, skin tone modifier, flag, keycap, heart with VS16"),
    ("emoji-new", "melting \U0001FAE0 face", "emoji assigned in Unicode 14"),
    ("accented-names",
     "Ren\u00e9e Fa\u00e7ade, Bj\u00f8rn \u00c5ngstr\u00f6m, Dvo\u0159\u00e1k, \u0141ukasz, "
     "\u00d0or\u0111e, \u0130stanbul, \u0152UVRE, stra\u00dfe, na\u00efve caf\u00e9, Se\u00f1or Pe\u00f1a",
     "Latin letters with and without canonical decompositions"),
    ("combining-reorder", "e\u0301\u0323 a\u0323\u0301 o\u0328\u0304 x\u20dd",
     "stacked combining marks and an enclosing mark"),
    ("greek-sigma", "\u039f\u0394\u03a5\u03a3\u03a3\u0395\u03a5\u03a3 \u03a3 \u1f08\u03b8\u03ae\u03bd\u03b1",
     "capital sigma at word end, polytonic Greek"),
    ("turkish-i", "\u0130 \u0131 I i KIZILIRMAK", "dotted capital I, dotless i"),
    ("fullwidth-ligature", "\uff21\uff22\uff23\uff11\uff12\uff13 \ufb01ne \ufb02ow", "fullwidth Latin, ligatures"),
    ("rtl", "\u05e9\u05b8\u05c1\u05dc\u05d5\u05b9\u05dd \u0645\u064e\u0631\u0652\u062d\u064e\u0628\u064b\u0627",
     "Hebrew and Arabic with points"),
    ("indic-thai", "\u0928\u092e\u0938\u094d\u0924\u0947 \u0938\u094d\u0935\u093e\u0917\u0924 \u0e2a\u0e27\u0e31\u0e2a\u0e14\u0e35",
     "Devanagari (Mn and Mc marks) and Thai"),
    ("symbols", "$5, \u00a33 and \u20ac4; 3+4=7, x^2, ~tilde, `code`, |pipe|, <tag>, 50% & #1 @home \u00a9 \u00b0C",
     "ASCII punctuation that is not Unicode punctuation, currency and other symbols"),
    ("numbers-dates", "On 3 March 1871 at 11:30 p.m., Mr. Hale paid 1,250.75 florins (No. 7).",
     "numbers, abbreviations, times"),
    ("special-token-text", "[MASK] and [CLS] or [SEP] but not [unk] nor [ UNK ]",
     "literal special-token strings in raw text"),
    ("controls", "bell\u0007 soft\u00adhyphen zero\u200bwidth\ufeffbom nul\u0000x repl\ufffdx tab\u000bvt",
     "control and format characters that clean_text removes"),
    ("private-unassigned", "pua\ue000x unassigned\u0378x", "private use and unassigned code points"),
    ("whitespace-runs", "a    b\t\t c\n\n\nd \u00a0e\u3000f\u2028g\u2029h\u2003i\u0085j",
     "space runs, tabs, newlines, NBSP, ideographic space, line and paragraph separators, NEL"),
    ("crlf", "Arrived safely.\r\nThe ferryman crosses at dawn.\r\n\r\nTell no one.", "Windows line breaks"),
    ("empty", "", "empty string"),
    ("space", " ", "one space"),
    ("whitespace-only", " \t\r\n\u00a0\u3000 ", "whitespace only"),
    ("format-only", "\u200b\u200d\ufeff", "format characters only"),
    ("punct-only", "\u2026!?\u201c\u201d", "punctuation only"),
    ("word-100", "a" * 100, "a 100-character word (WordPiece limit is inclusive)"),
    ("word-101", "a" * 101 + " end", "a 101-character word becomes [UNK]"),
    ("word-100-accented", "e\u0301" * 50 + " " + "\u00e9" * 101,
     "limit counts normalised characters: 50 accents stripped, then 101 precomposed"),
    ("unk-word", "The \u2603snow\u2603man and \U0001F3EEx\u2603.", "unknown character inside a word"),
    ("long-wordpieces", "Antidisestablishmentarianism and floccinaucinihilipilification "
     "pneumonoultramicroscopicsilicovolcanoconiosis.", "many subwords per word"),
    ("long-128", LONG_PARAGRAPH * 4, "well over 128 wordpieces: truncated"),
    ("long-boundary", " ".join(["lantern"] * 126), "exactly 126 content tokens: fits without truncation"),
    ("long-boundary-plus", " ".join(["lantern"] * 127), "127 content tokens: one truncated"),
]


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def utf16_index(text, cp_index):
    return len(text[:cp_index].encode("utf-16-le")) // 2


def encode_record(tok, tok_full, text):
    enc = tok.encode(text)
    full = tok_full.encode(text)
    special = enc.special_tokens_mask
    spans_cp = []
    spans_u16 = []
    for i, (s, e) in enumerate(enc.offsets):
        if special[i]:
            spans_cp.append(None)
            spans_u16.append(None)
        else:
            spans_cp.append([s, e])
            spans_u16.append([utf16_index(text, s), utf16_index(text, e)])
    return {
        "ids": enc.ids,
        "typeIds": enc.type_ids,
        "attentionMask": enc.attention_mask,
        "pieces": enc.tokens,
        "words": enc.word_ids,
        "special": special,
        "spansCodePoints": spans_cp,
        "spansUtf16": spans_u16,
        "untruncatedLength": len(full.ids),
        "truncated": len(full.ids) > len(enc.ids),
    }


CHINESE_RANGES = [
    (0x4E00, 0x9FFF), (0x3400, 0x4DBF), (0x20000, 0x2A6DF), (0x2A700, 0x2B73F),
    (0x2B740, 0x2B81F), (0x2B920, 0x2CEAF), (0xF900, 0xFAFF), (0x2F800, 0x2FA1F),
]
BLOCK_BITS = 12


def is_chinese(cp):
    return any(lo <= cp <= hi for lo, hi in CHINESE_RANGES)


def all_code_points():
    return [cp for cp in range(0x110000) if not 0xD800 <= cp <= 0xDFFF]


def exhaustive_line(cp, text, enc):
    ids, spans, words = [], [], []
    for i, special in enumerate(enc.special_tokens_mask):
        if special:
            continue
        s, e = enc.offsets[i]
        ids.append(str(enc.ids[i]))
        spans.append(f"{utf16_index(text, s)}-{utf16_index(text, e)}")
        words.append(str(enc.word_ids[i]))
    return f"{cp:x}|{','.join(ids)}|{','.join(spans)}|{','.join(words)}\n"


def exhaustive(tok, tok_no_strip):
    """Encodes "a<c>b" for every code point except surrogates; digests the result per 4096-block.

    Also classifies each code point by what the reference does with it between two letters:
    C removed by clean_text, M removed by strip_accents (told apart with a second tokenizer whose
    normaliser keeps accents), W whitespace split, P isolated as punctuation (Chinese characters,
    isolated by the normaliser, are left out), otherwise kept inside the word. C, M and P are
    recorded only for code points without a canonical decomposition: for the others the reference
    classifies the decomposed characters, and so does the Java tokenizer.
    """
    cps = all_code_points()
    texts = ["a" + chr(cp) + "b" for cp in cps]
    encs = tok.encode_batch(texts)
    ab = tok.encode("ab").ids
    blocks = {}
    classes = {}
    for cp, text, enc in zip(cps, texts, encs):
        line = exhaustive_line(cp, text, enc)
        blocks.setdefault(cp >> BLOCK_BITS, hashlib.sha256()).update(line.encode("utf-8"))
        words = len({w for w in enc.word_ids if w is not None})
        decomposition = unicodedata.decomposition(chr(cp))
        if decomposition and not decomposition.startswith("<"):
            # The reference classifies the canonical decomposition, not the character, except for
            # whitespace, which the normaliser maps before decomposing (U+2000 and U+2001).
            if words == 2:
                classes[cp] = "W"
            continue
        if words == 1 and enc.ids == ab:
            classes[cp] = "R"  # split into C or M below
        elif words == 2:
            classes[cp] = "W"
        elif words == 3 and not is_chinese(cp):
            classes[cp] = "P"
        elif words not in (1, 3):
            raise SystemExit(f"unexpected split of U+{cp:04X}: {enc.tokens}")
    removed = sorted(cp for cp, k in classes.items() if k == "R")
    ab_no_strip = tok_no_strip.encode("ab").ids
    for cp, enc in zip(removed, tok_no_strip.encode_batch(["a" + chr(cp) + "b" for cp in removed])):
        classes[cp] = "C" if enc.ids == ab_no_strip else "M"
    digests = [{"block": b, "first": f"{b << BLOCK_BITS:x}", "sha256": h.hexdigest()}
               for b, h in sorted(blocks.items())]
    return {"context": "a<c>b", "codePoints": len(cps), "blockBits": BLOCK_BITS,
            "lineFormat": "hex code point|content ids|utf16 start-end spans|word indices, newline-terminated",
            "blocks": digests}, classes


def write_class_table(path, classes, versions):
    ranges = []
    for cp in sorted(classes):
        k = classes[cp]
        if ranges and ranges[-1][1] == cp - 1 and ranges[-1][2] == k:
            ranges[-1][1] = cp
        else:
            ranges.append([cp, cp, k])
    with open(path, "w", encoding="utf-8") as f:
        f.write("# Character classes of the Hugging Face tokenizers BertNormalizer and BertPreTokenizer.\n")
        f.write(f"# Captured from tokenizers {versions['tokenizers']} by scripts/onnx-parity/make_reference.py:\n")
        f.write("# every code point was encoded between two letters (\"a<c>b\"); C, M and P are recorded only for code\n")
        f.write("# points without a canonical decomposition (the others are classified after NFD).\n")
        f.write("# Do not edit by hand; regenerate with scripts/setup-onnx-parity.sh.\n")
        f.write("# C removed by clean_text (control, format, private use, NUL, U+FFFD)\n")
        f.write("# M removed by strip_accents after NFD (non-spacing mark)\n")
        f.write("# W whitespace (split and dropped)   P punctuation (isolated; ASCII punctuation included)\n")
        f.write("# Code points not listed stay inside words. Format: class first-hex last-hex (inclusive).\n")
        for lo, hi, k in ranges:
            f.write(f"{k} {lo:04X} {hi:04X}\n")
    return len(ranges)


def embed(session, ids_batch, mask_batch, types_batch):
    feeds = {}
    names = [i.name for i in session.get_inputs()]
    if "input_ids" in names:
        feeds["input_ids"] = np.asarray(ids_batch, dtype=np.int64)
    if "attention_mask" in names:
        feeds["attention_mask"] = np.asarray(mask_batch, dtype=np.int64)
    if "token_type_ids" in names:
        feeds["token_type_ids"] = np.asarray(types_batch, dtype=np.int64)
    hidden = session.run(["last_hidden_state"], feeds)[0]  # [batch, seq, 384] float32
    mask = np.asarray(mask_batch, dtype=np.float64)[:, :, None]
    summed = (hidden.astype(np.float64) * mask).sum(axis=1)
    counts = np.clip(mask.sum(axis=1), 1e-9, None)
    mean = summed / counts
    norms = np.maximum(np.linalg.norm(mean, axis=1, keepdims=True), 1e-12)
    return mean / norms


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model-dir", required=True)
    ap.add_argument("--book", required=True)
    ap.add_argument("--book-label", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--class-table", required=True)
    args = ap.parse_args()

    model_dir = args.model_dir
    files = {}
    for name in MODEL_FILES:
        p = os.path.join(model_dir, name)
        files[name] = {"sha256": sha256(p), "bytes": os.path.getsize(p)}

    tok = Tokenizer.from_file(os.path.join(model_dir, "tokenizer.json"))
    tok.no_padding()
    truncation = dict(tok.truncation) if tok.truncation else None
    tok_full = Tokenizer.from_file(os.path.join(model_dir, "tokenizer.json"))
    tok_full.no_padding()
    tok_full.no_truncation()

    with open(args.book, encoding="utf-8") as f:
        book = json.load(f)
    inputs = []
    for ch in book["chapters"]:
        for p in ch["paragraphs"]:
            if p["text"]:
                inputs.append({"id": "dev:" + p["id"], "source": "book", "note": "", "text": p["text"]})
    for cid, text, note in HARD_CASES:
        inputs.append({"id": "hard:" + cid, "source": "hard-case", "note": note, "text": text})

    for item in inputs:
        item["nfc"] = unicodedata.is_normalized("NFC", item["text"])
        item["encoding"] = encode_record(tok, tok_full, item["text"])

    tok_no_strip = Tokenizer.from_file(os.path.join(model_dir, "tokenizer.json"))
    tok_no_strip.no_padding()
    tok_no_strip.normalizer = normalizers.BertNormalizer(
        clean_text=True, handle_chinese_chars=True, strip_accents=False, lowercase=True)
    exhaustive_ref, classes = exhaustive(tok, tok_no_strip)
    table_ranges = write_class_table(args.class_table, classes, {"tokenizers": tokenizers.__version__})
    exhaustive_ref["classTableRanges"] = table_ranges
    exhaustive_ref["classTableSha256"] = sha256(args.class_table)

    opts = ort.SessionOptions()
    t0 = time.perf_counter()
    session = ort.InferenceSession(os.path.join(model_dir, "model.onnx"), sess_options=opts,
                                   providers=["CPUExecutionProvider"])
    load_ms = (time.perf_counter() - t0) * 1000.0

    singles = []
    for item in inputs:
        e = item["encoding"]
        v = embed(session, [e["ids"]], [e["attentionMask"]], [e["typeIds"]])[0]
        singles.append(v)
        item["embedding"] = [float(f"{x:.9g}") for x in v]

    # Python's own padded-batch vs single difference, to put the Java tolerance in context.
    width = max(len(i["encoding"]["ids"]) for i in inputs)
    ids_b, mask_b, type_b = [], [], []
    for item in inputs:
        e = item["encoding"]
        pad = width - len(e["ids"])
        ids_b.append(e["ids"] + [0] * pad)
        mask_b.append(e["attentionMask"] + [0] * pad)
        type_b.append(e["typeIds"] + [0] * pad)
    batched = embed(session, ids_b, mask_b, type_b)
    batch_abs = float(np.max(np.abs(batched - np.stack(singles))))
    batch_cos = float(np.min(np.sum(batched * np.stack(singles), axis=1)))

    out = {
        "schema": "literarynlp.onnx-parity.v1",
        "description": "Reference ids, offsets and pooled embeddings for all-MiniLM-L6-v2; derived data only.",
        "model": {
            "name": "sentence-transformers/all-MiniLM-L6-v2 (ONNX export from the Chroma cache)",
            "files": files,
            "inputs": [{"name": i.name, "type": i.type, "shape": [str(d) for d in i.shape]}
                       for i in session.get_inputs()],
            "outputs": [{"name": o.name, "type": o.type, "shape": [str(d) for d in o.shape]}
                        for o in session.get_outputs()],
            "pooling": "mean over last_hidden_state weighted by attention_mask, then L2 normalisation",
        },
        "tokenizer": {
            "truncation": truncation,
            "padding": "disabled for the reference (tokenizer.json pads to 128; mean pooling ignores padding)",
            "offsetUnits": "spansCodePoints from tokenizers; spansUtf16 converted here",
            "unicodedata": unicodedata.unidata_version,
            "exhaustive": exhaustive_ref,
        },
        "tools": {
            "python": platform.python_version(),
            "tokenizers": tokenizers.__version__,
            "onnxruntime": ort.__version__,
            "numpy": np.__version__,
            "platform": f"{platform.system()} {platform.release()} {platform.machine()}",
            "onnxruntimeProviders": session.get_providers(),
        },
        "source": {"book": args.book_label, "bookSha256": sha256(args.book)},
        "pythonStats": {
            "paddedBatchVsSingleMaxAbsDiff": batch_abs,
            "paddedBatchVsSingleMinCosine": batch_cos,
            "embeddingDigits": "9 significant digits (round-trips float32)",
        },
        "inputs": inputs,
    }
    # One line per header key and per input keeps diffs reviewable; ASCII escapes keep invisible
    # distinctions (NFD marks, NBSP, CR) explicit.
    lines = ["{"]
    for key, value in out.items():
        if key != "inputs":
            lines.append(f" {json.dumps(key)}: {json.dumps(value, ensure_ascii=True)},")
    lines.append(' "inputs": [')
    lines.append(",\n".join("  " + json.dumps(i, ensure_ascii=True) for i in inputs))
    lines.append(" ]")
    lines.append("}")
    with open(args.out, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    # Timings stay out of the file so that regenerating it is byte-for-byte reproducible.
    print(f"{len(inputs)} inputs; python session load {load_ms:.1f} ms; padded-batch vs single max abs diff "
          f"{batch_abs:.3g}, min cosine {batch_cos:.9f}", file=sys.stderr)


if __name__ == "__main__":
    main()
