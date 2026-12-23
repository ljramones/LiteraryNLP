#!/usr/bin/env python3
"""Checks that a labelled story's anchors resolve against its book, without any LiteraryNLP code.

Usage: python3 -I scripts/check-labels.py fixtures/<set>/<stem>.book.json [...]

For each book it reads the sibling .labels.json and .setting.json and reports every anchor that
does not resolve, every entity id that is not declared and every paragraph id that does not exist.
An anchor {"p", "text", "occ"} resolves the way the Java evaluator does: the occ-th match of text
in the paragraph, each search starting one character after the previous match (UTF-16 or code
points give the same occurrence count). Notes (non-NFC text, a date or ambiguity kind the
evaluator does not score) do not fail the check. Exit status 1 when anything is wrong.
"""
import json
import sys
import unicodedata
from pathlib import Path

KINDS = {
    "mention": {"PROPER", "NOMINAL", "TITLE"},
    "polarity": {"POSITIVE", "NEGATIVE"},
    "modality": {"ACTUAL", "SPECULATIVE", "HYPOTHETICAL", "FUTURE"},
    "stance": {"NARRATED", "WITNESSED", "HEARSAY", "REPORTED", "RECOLLECTION", "ASSERTED_BY_CHARACTER"},
    "date": {"ABSOLUTE", "ABSOLUTE_NO_YEAR", "MONTH", "YEAR", "RELATIVE", "DURATION", "ERA"},
    "temporal": {"TRAVEL", "AGE", "SEASON", "ERA_DATE"},
    "expected": {"WARNING", "NO_WARNING", "UNCERTAIN", "PRESERVED_AS_WRITTEN"},
    "promise": {"FULFILLED", "BROKEN", "OUTSTANDING"},
    "ambiguity": {"SPEAKER", "IDENTITY", "SAME_NAME"},
    "relation": {"SPOUSE", "SIBLING", "PARENT_OF", "CHILD_OF", "GRANDPARENT_OF", "AUNT_UNCLE_OF", "COUSIN",
                 "FRIEND", "ALIAS", "RELATED"},
}


def occurrences(text, needle):
    out, start = [], -1
    while True:
        start = text.find(needle, start + 1)
        if start < 0:
            return out
        out.append(start)


def check(book_path):
    problems, notes = [], []
    stem = book_path.name[: -len(".book.json")]
    book = json.loads(book_path.read_text(encoding="utf-8"))
    labels = json.loads(book_path.with_name(stem + ".labels.json").read_text(encoding="utf-8"))
    setting = json.loads(book_path.with_name(stem + ".setting.json").read_text(encoding="utf-8"))
    paras = {}
    for ch in book["chapters"]:
        for p in ch["paragraphs"]:
            if p["id"] in paras:
                problems.append(f"duplicate paragraph id {p['id']}")
            paras[p["id"]] = p["text"]
            if unicodedata.normalize("NFC", p["text"]) != p["text"]:
                notes.append(f"{p['id']} is not NFC (allowed; say so in the labels if deliberate)")
    for doc in (labels, setting):
        if doc.get("documentId") != book.get("documentId"):
            problems.append(f"documentId mismatch: {doc.get('documentId')} vs {book.get('documentId')}")
    entities = {e["id"] for e in labels.get("entities", [])}

    def anchor(where, a, occ_default=1):
        p, text, occ = a.get("p"), a.get("text"), a.get("occ", occ_default)
        if p not in paras:
            problems.append(f"{where}: unknown paragraph {p}")
            return
        found = occurrences(paras[p], text)
        if len(found) < occ:
            problems.append(f"{where}: '{text}' occurrence {occ} not in {p} (found {len(found)})")

    def entity(where, e, allow_null=False):
        if e is None and allow_null:
            return
        if e not in entities:
            problems.append(f"{where}: undeclared entity {e!r}")

    def vocab(where, kind, value, allow_null=False):
        if value is None and allow_null:
            return
        if value not in KINDS[kind] and kind in ("date", "ambiguity"):
            notes.append(f"{where}: {kind} {value!r} is outside {sorted(KINDS[kind])}; it will be scored as a miss")
        elif value not in KINDS[kind]:
            problems.append(f"{where}: {kind} {value!r} not in {sorted(KINDS[kind])}")

    for i, m in enumerate(labels.get("mentions", [])):
        where = f"mentions[{i}]"
        anchor(where, m)
        entity(where, m.get("entity"))
        vocab(where, "mention", m.get("type"))
    for i, m in enumerate(labels.get("nonPersonNames", [])):
        anchor(f"nonPersonNames[{i}]", m)
    for i, q in enumerate(labels.get("quotes", [])):
        where = f"quotes[{i}]"
        anchor(where, q)
        entity(where, q.get("speaker"), allow_null=True)
        for key in ("candidates", "addressees", "notHearers", "possibleHearers"):
            for e in q.get(key, []):
                entity(f"{where}.{key}", e)
        if q.get("speaker") is None and not q.get("candidates"):
            problems.append(f"{where}: null speaker needs candidates")
    for i, ev in enumerate(labels.get("events", [])):
        where = f"events[{i}] {ev.get('id')}"
        anchor(where, {"p": ev.get("p"), "text": ev.get("trigger"), "occ": ev.get("occ", 1)})
        vocab(where, "polarity", ev.get("polarity"))
        vocab(where, "modality", ev.get("modality"))
        vocab(where, "stance", ev.get("stance"))
        if ev.get("subject") is not None:
            entity(where, ev.get("subject"))
        src = ev.get("source")
        if src not in ("NARRATOR", "UNKNOWN"):
            entity(where + ".source", src)
    for i, r in enumerate(labels.get("relationships", [])):
        where = f"relationships[{i}] {r.get('id')}"
        entity(where, r.get("a"))
        vocab(where, "relation", r.get("relation"))
        if r.get("relation") != "ALIAS":
            entity(where, r.get("b"))
        for j, a in enumerate(r.get("evidence", [])):
            anchor(f"{where}.evidence[{j}]", a)
    for i, t in enumerate(labels.get("temporal", [])):
        where = f"temporal[{i}] {t.get('id')}"
        vocab(where, "temporal", t.get("kind"))
        vocab(where, "expected", t.get("expected"))
        for p in t.get("evidence", []):
            if p not in paras:
                problems.append(f"{where}: unknown paragraph {p}")
        if "entity" in t:
            entity(where, t["entity"])
        if t.get("kind") == "ERA_DATE":
            if not any(t.get("text", "\0") in paras.get(p, "") for p in t.get("evidence", [])):
                problems.append(f"{where}: era text not in its evidence paragraph")
    for i, d in enumerate(labels.get("dates", [])):
        where = f"dates[{i}]"
        anchor(where, d)
        vocab(where, "date", d.get("kind"))
    for i, pr in enumerate(labels.get("promises", [])):
        where = f"promises[{i}] {pr.get('id')}"
        anchor(where, {"p": pr.get("p"), "text": pr.get("quote"), "occ": 1})
        entity(where, pr.get("promiser"))
        entity(where, pr.get("promisee"))
        vocab(where, "promise", pr.get("expected"))
        for key in ("fulfilledAt", "brokenAt"):
            if key in pr and pr[key] not in paras:
                problems.append(f"{where}: unknown paragraph {pr[key]}")
    for i, r in enumerate(labels.get("revelations", [])):
        where = f"revelations[{i}]"
        entity(where, r.get("entity"))
        if r.get("revealedAt") not in paras:
            problems.append(f"{where}: unknown paragraph {r.get('revealedAt')}")
        anchor(where, r.get("anchor", {}))
    for i, a in enumerate(labels.get("ambiguities", [])):
        where = f"ambiguities[{i}] {a.get('id')}"
        vocab(where, "ambiguity", a.get("kind"))
        if a.get("kind") in ("SPEAKER", "IDENTITY"):
            anchor(where, {"p": a.get("p"), "text": a.get("text"), "occ": 1})
            for e in a.get("candidates", []):
                entity(where, e)
        if a.get("kind") == "IDENTITY" and a.get("gold") is not None:
            entity(where, a.get("gold"))
        if a.get("kind") == "SAME_NAME":
            for e in a.get("entities", []):
                entity(where, e)
    spelling = labels.get("spelling", {})
    for i, c in enumerate(spelling.get("expectedCandidates", [])):
        for p in c.get("evidence", []):
            if p not in paras:
                problems.append(f"spelling.expectedCandidates[{i}]: unknown paragraph {p}")
    return problems, notes


def main(argv):
    bad = 0
    for arg in argv:
        problems, notes = check(Path(arg))
        print(f"{arg}: {'OK' if not problems else str(len(problems)) + ' problem(s)'}")
        for p in problems:
            print("  " + p)
        for n in notes:
            print("  note: " + n)
        bad += len(problems)
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
