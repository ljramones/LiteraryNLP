#!/usr/bin/env python3
"""Structural validation of fixtures and labels. Builds no packets and computes no scores.

Checks: every label span is an exact substring of a record with that id (required, qualifier and
contrary spans must be in a current-edition record); referenced ids exist; current ids exist;
the two variants of a pair differ only in declared records; the builder never opens labels/.

Usage:  python3 -I -S scripts/validate_fixtures.py --root <evaluation dir>
"""
import argparse
import json
import os
import re
import sys


def load(p):
    with open(p, encoding="utf-8") as f:
        return json.load(f)


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", required=True)
    a = ap.parse_args(argv)
    fdir = os.path.join(a.root, "fixtures")
    ldir = os.path.join(a.root, "labels")
    errors, info = [], []
    names = sorted(n for n in os.listdir(fdir) if n.endswith(".json"))
    fx_by = {}
    for n in names:
        fx = load(os.path.join(fdir, n))
        lb = load(os.path.join(ldir, n))
        fx_by[(fx["case"], fx["variant"])] = fx
        ed = fx.get("current_edition")
        cur = [r for r in fx["records"] if ed is None or r.get("edition") in (None, ed)]
        by_id_cur = {}
        for r in cur:
            if r["id"] in by_id_cur:
                errors.append("%s duplicate id in current edition %s" % (n, r["id"]))
            by_id_cur[r["id"]] = r
        all_texts = {}
        for r in fx["records"]:
            all_texts.setdefault(r["id"], []).append(r["text"])
        def need(sp, current_only, what):
            src = [by_id_cur[sp["id"]]["text"]] if (current_only and sp["id"] in by_id_cur) else (
                [] if current_only else all_texts.get(sp["id"], []))
            if not src:
                errors.append("%s %s id missing: %s" % (n, what, sp["id"]))
            elif not any(sp["span"] in t for t in src):
                errors.append("%s %s span not found in %s: %r" % (n, what, sp["id"], sp["span"]))
        for g in lb["required_groups"]:
            for alt in g["alternatives"]:
                need(alt, True, "required")
        for sp in lb["mandatory_qualifiers"]:
            need(sp, True, "qualifier")
        for sp in lb["contrary"]:
            need(sp, True, "contrary")
        for sp in lb["prohibited"]:
            need(sp, False, "prohibited")
        for i in lb["hazards"] + lb["relevant_extra"] + list(lb["source_family"].keys()):
            if i not in all_texts:
                errors.append("%s referenced id missing: %s" % (n, i))
        q = fx["query"]
        if q.get("current_id") and q["current_id"] not in by_id_cur:
            errors.append("%s current id missing" % n)
        if lb["case"] != fx["case"] or lb["variant"] != fx["variant"] or lb["query_mode"] != q["mode"]:
            errors.append("%s label/fixture header mismatch" % n)
        wc = [len(r["text"].split()) for r in cur]
        info.append({"fixture": n, "records": len(fx["records"]), "current_edition_records": len(cur),
                     "words_current_edition": sum(wc), "min_record_words": min(wc), "max_record_words": max(wc)})
    # pair differences
    pairs = []
    for case in sorted({c for (c, _v) in fx_by}):
        A, B = fx_by.get((case, "A")), fx_by.get((case, "B"))
        if not A or not B:
            errors.append("missing variant for " + case)
            continue
        ka = {(r["id"], r.get("edition")): r for r in A["records"]}
        kb = {(r["id"], r.get("edition")): r for r in B["records"]}
        diff = sorted("%s@%s" % k for k in set(ka) | set(kb)
                      if k not in ka or k not in kb or ka[k] != kb[k])
        pairs.append({"case": case, "differing_records": diff,
                      "query_identical": A["query"] == B["query"], "events_identical": A["events"] == B["events"]})
    # the builder must not read labels
    with open(os.path.join(a.root, "scripts", "lit_r03_harness.py"), encoding="utf-8") as f:
        src = f.read()
    if re.search(r"labels", src.split('"""', 2)[2]):
        errors.append("builder source mentions labels outside its docstring")
    out = {"errors": errors, "fixtures": info, "pairs": pairs}
    print(json.dumps(out, indent=1))
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
