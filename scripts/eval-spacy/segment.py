"""Segment the LiteraryNLP fixtures with spaCy (en_core_web_sm), offline, for the Java comparison test.

Usage (through run.sh, which isolates HOME and every cache and forces offline mode):

    python -I segment.py <repo_root> <output_json>

Reads only fixtures/segmentation/{dev,confirmation}.json and the two story books
(fixtures/dev/lantern-ferry.book.json, fixtures/confirmation/salt-clerk.book.json), all invented text.
Writes one JSON file of derived data: sentences and tokens per segmentation case and sentence spans per
story paragraph, for two spaCy configurations:

  parser  sentence boundaries from the dependency parser (tok2vec + parser; the tagger, attribute
          ruler, lemmatizer and NER are excluded because they do not set boundaries; the script
          checks that the full default pipeline gives identical sentences and tokens)
  senter  the parser excluded and the statistical sentence recogniser enabled instead

Sentence strings are the spaCy sentence spans with surrounding whitespace removed (spaCy keeps
"\\r\\n" and spaces as tokens; LiteraryNLP sentences never include them); whitespace-only sentences are
dropped. Tokens exclude whitespace tokens. Offsets are UTF-16 code units, as in Java, so astral
characters such as an emoji count twice. No absolute path is written.
"""

import hashlib
import json
import platform
import sys
import time
from pathlib import Path

import spacy

SETS = ["dev", "confirmation"]
STORIES = {
    "dev/lantern-ferry": "fixtures/dev/lantern-ferry.book.json",
    "confirmation/salt-clerk": "fixtures/confirmation/salt-clerk.book.json",
}


def utf16(text, index):
    """UTF-16 offset of a Python (code point) index."""
    return len(text[:index].encode("utf-16-le")) // 2


def sentences(doc):
    """Stripped, non-empty sentence spans as (start, end) code-point offsets."""
    out = []
    for s in doc.sents:
        start, end = s.start_char, s.end_char
        chunk = doc.text[start:end]
        lead = len(chunk) - len(chunk.lstrip())
        trail = len(chunk) - len(chunk.rstrip())
        if start + lead < end - trail:
            out.append((start + lead, end - trail))
    return out


UNUSED = ["tagger", "attribute_ruler", "lemmatizer", "ner"]


def load(name):
    """The smallest pipeline that sets sentence boundaries; the unused components do not affect them."""
    if name == "full":
        return spacy.load("en_core_web_sm")
    if name == "parser":
        return spacy.load("en_core_web_sm", exclude=UNUSED)
    nlp = spacy.load("en_core_web_sm", exclude=["parser"] + UNUSED)
    nlp.enable_pipe("senter")
    return nlp


def sha256(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main():
    root = Path(sys.argv[1]).resolve()
    out_path = Path(sys.argv[2])
    inputs = {}
    cases = {}
    for s in SETS:
        rel = f"fixtures/segmentation/{s}.json"
        inputs[rel] = sha256(root / rel)
        cases[s] = json.loads((root / rel).read_text(encoding="utf-8"))["cases"]
    books = {}
    for key, rel in STORIES.items():
        inputs[rel] = sha256(root / rel)
        books[key] = json.loads((root / rel).read_text(encoding="utf-8"))

    configs = {}
    for name in ["parser", "senter"]:
        t0 = time.perf_counter()
        nlp = load(name)
        load_ms = (time.perf_counter() - t0) * 1000.0
        seg = {}
        for s in SETS:
            rows = []
            for c in cases[s]:
                doc = nlp(c["text"])
                spans = sentences(doc)
                rows.append({
                    "id": c["id"],
                    "sentences": [doc.text[a:b] for a, b in spans],
                    "tokens": [t.text for t in doc if not t.is_space],
                })
            seg[s] = rows
        stories = {}
        paragraphs = 0
        chars = 0
        for key, book in books.items():
            rows = []
            for ch in book["chapters"]:
                for p in ch["paragraphs"]:
                    text = p["text"]
                    if not text.strip():
                        continue
                    doc = nlp(text)
                    rows.append({
                        "p": p["id"],
                        "sentences": [[utf16(text, a), utf16(text, b)] for a, b in sentences(doc)],
                    })
            stories[key] = rows
        # Timing: every non-empty story paragraph of both books, warm, best of 5 passes.
        texts = [p["text"] for b in books.values() for ch in b["chapters"] for p in ch["paragraphs"]
                 if p["text"].strip()]
        paragraphs = len(texts)
        chars = sum(len(t) for t in texts)
        for t in texts:
            nlp(t)
        best = None
        for _ in range(5):
            t0 = time.perf_counter()
            for t in texts:
                nlp(t)
            ms = (time.perf_counter() - t0) * 1000.0
            best = ms if best is None or ms < best else best
        configs[name] = {
            "pipeline": nlp.pipe_names,
            "segmentation": seg,
            "stories": stories,
            "timing": {
                "modelLoadMs": round(load_ms, 1),
                "storyParagraphs": paragraphs,
                "storyCharacters": chars,
                "bestOfFivePassMs": round(best, 2),
            },
        }

    full = load("full")
    identical = True
    for s in SETS:
        for c, row in zip(cases[s], configs["parser"]["segmentation"][s]):
            doc = full(c["text"])
            if [doc.text[a:b] for a, b in sentences(doc)] != row["sentences"] or \
                    [t.text for t in doc if not t.is_space] != row["tokens"]:
                identical = False
    for key, book in books.items():
        texts = [p["text"] for ch in book["chapters"] for p in ch["paragraphs"] if p["text"].strip()]
        for text, row in zip(texts, configs["parser"]["stories"][key]):
            doc = full(text)
            if [[utf16(text, a), utf16(text, b)] for a, b in sentences(doc)] != row["sentences"]:
                identical = False
    configs["parser"]["identicalToFullPipeline"] = identical
    meta = full.meta
    out = {
        "schema": "literarynlp.eval.spacy-segmentation.v1",
        "note": "Derived from invented fixture text only. Regenerate with scripts/eval-spacy/run.sh.",
        "python": platform.python_version(),
        "machine": platform.machine(),
        "spacy": spacy.__version__,
        "model": "en_core_web_sm",
        "modelVersion": meta.get("version"),
        "modelLicense": meta.get("license"),
        "modelSources": [s.get("name") for s in meta.get("sources", [])],
        "inputs": inputs,
        "configs": configs,
    }
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(out, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"wrote {out_path.name}: spaCy {spacy.__version__}, en_core_web_sm {meta.get('version')}")


if __name__ == "__main__":
    main()
