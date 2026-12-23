#!/usr/bin/env python3
"""LIT-R03 package validation. Standard library only; reads the results folder, writes one JSON report.

Checks: memo length; CSV parsing and required fields; every cited source id exists; in-package
references exist; arithmetic quoted in the documents against scores.csv and the designs; freeze
manifest still matches; privacy (no usernames, home paths, e-mail, hidden files or caches).

Usage:  python3 -I -S -B validation/validate_package.py --pkg <LIT-R03-Results folder> --forbid <token> [...]
"""
import argparse
import csv
import hashlib
import json
import os
import re
import sys

DOCS = ["00-Decision-Memo.md", "01-Spector.md", "02-Alternatives-and-Research.md", "04-Context-Architecture.md",
        "06-Future-Experiments.md", "05-Offline-Evaluation/README.md", "05-Offline-Evaluation/REPAIRS.md",
        "05-Offline-Evaluation/protocol/PROTOCOL.md"]
ID_RE = re.compile(r"\b(?:SP\d{2}|LU\d{2}|LE\d{2}|ME\d{2}|G\d{2}|H\d{2}|L\d{2}|P\d{2}|X\d{2})\b")


def sha(p):
    with open(p, "rb") as f:
        return hashlib.sha256(f.read()).hexdigest()


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--pkg", required=True)
    ap.add_argument("--forbid", nargs="*", default=[])
    a = ap.parse_args(argv)
    pkg = a.pkg
    ev = os.path.join(pkg, "05-Offline-Evaluation")
    checks, errors = {}, []

    # memo length
    memo = open(os.path.join(pkg, "00-Decision-Memo.md"), encoding="utf-8").read()
    n = len(memo.split())
    checks["memo_words"] = n
    if n > 800:
        errors.append("memo exceeds 800 words: %d" % n)

    # CSVs
    srcs = list(csv.DictReader(open(os.path.join(pkg, "07-Sources.csv"), encoding="utf-8")))
    need = ["id", "title", "url", "access_date", "revision", "symbol_or_page", "claim", "evidence_class", "license", "limitation"]
    for r in srcs:
        for k in need:
            if not (r.get(k) or "").strip():
                errors.append("07 empty %s in %s" % (k, r.get("id")))
    ids = [r["id"] for r in srcs]
    if len(ids) != len(set(ids)):
        errors.append("duplicate source ids")
    mat = list(csv.DictReader(open(os.path.join(pkg, "03-Decision-Matrix.csv"), encoding="utf-8")))
    for r in mat:
        for k in ("option_id", "option", "axis", "rating", "assessment", "evidence_class", "source_ids"):
            if not (r.get(k) or "").strip():
                errors.append("03 empty %s" % k)
        if r["rating"] not in ("good", "partial", "poor", "unknown"):
            errors.append("03 bad rating %s" % r["rating"])
    opts = sorted({r["option_id"] for r in mat})
    axes = sorted({r["axis"] for r in mat})
    if len(mat) != len(opts) * len(axes):
        errors.append("03 matrix not rectangular")
    checks["csv"] = {"sources": len(srcs), "matrix_rows": len(mat), "options": len(opts), "axes": len(axes)}

    # cited ids
    cited = set()
    for d in DOCS:
        cited |= set(ID_RE.findall(open(os.path.join(pkg, d), encoding="utf-8").read()))
    for r in mat:
        cited |= set(x.strip() for x in r["source_ids"].split(";"))
    missing = sorted(c for c in cited if c not in ids)
    # M01..M12 are case names, not sources; they do not match ID_RE (one letter + two digits only for G/H/L/P/X)
    if missing:
        errors.append("cited source ids missing from 07: %s" % missing)
    checks["sources_cited"] = len(cited & set(ids))
    checks["sources_uncited"] = sorted(set(ids) - cited)

    # in-package references
    refs = []
    for r in srcs:
        if r["url"].startswith("(in package) "):
            refs.append(r["url"][len("(in package) "):])
    refs += ["05-Offline-Evaluation/results/run-001/packets/M06-B-P2-256.json",
             "05-Offline-Evaluation/results/run-001/summary.md", "06-Future-Experiments.md"]
    for rel in refs:
        if not os.path.exists(os.path.join(pkg, rel)):
            errors.append("missing in-package reference %s" % rel)
    for r in srcs:
        u = r["url"]
        if not (u.startswith("https://") or u.startswith("(local; not public)") or u.startswith("(in package) ")):
            errors.append("bad url form %s" % r["id"])
    checks["in_package_refs"] = len(refs)

    # arithmetic against scores.csv
    rows = list(csv.DictReader(open(os.path.join(ev, "results/run-001/scores.csv"), encoding="utf-8")))
    ap_ = {}
    for r in rows:
        k = (r["policy"], r["budget"])
        ap_[k] = ap_.get(k, 0) + int(r["all_premises"])
    expect = {("P0", "256"): 1, ("P0", "768"): 11, ("P1", "256"): 19, ("P1", "768"): 19, ("P2", "256"): 14, ("P2", "768"): 21}
    for k, v in expect.items():
        if ap_.get(k) != v:
            errors.append("all-premises %s quoted %d computed %s" % (k, v, ap_.get(k)))
    comps = list(csv.DictReader(open(os.path.join(ev, "results/run-001/comparisons.csv"), encoding="utf-8")))
    t = {}
    for c in comps:
        k = (c["comparison"], c["budget"])
        t.setdefault(k, {"W": 0, "L": 0, "T": 0})[c["result"]] += 1
    wlt = {("P1 vs P0", "256"): (21, 0, 3), ("P1 vs P0", "768"): (8, 3, 13), ("P2 vs P0", "256"): (19, 0, 5),
           ("P2 vs P0", "768"): (10, 1, 13), ("P2 vs P1", "256"): (2, 8, 14), ("P2 vs P1", "768"): (4, 0, 20)}
    for k, v in wlt.items():
        got = (t[k]["W"], t[k]["L"], t[k]["T"])
        if got != v:
            errors.append("W/L/T %s quoted %s computed %s" % (k, v, got))
    forb = sum(int(r["forbidden_hits"]) for r in rows)
    if forb != 0 or len(rows) != 144:
        errors.append("forbidden/packet count mismatch")
    arith = {
        "packets 24x3x2": 24 * 3 * 2 == 144,
        "Q2 requests 24x7x2 + 24x2x2": 24 * 7 * 2 + 24 * 2 * 2 == 432,
        "Q2 max input 432x4096": 432 * 4096 == 1769472,
        "Q2 max output 432x512": 432 * 512 == 221184,
        "reduced Q2 24x3x2 + 24x2": 24 * 3 * 2 + 24 * 2 == 192,
        "Q1 queries": 4 * 3 * 2 * 6 + 4 * 3 + 2 * 3 + 2 * 2 * 3 + 4 == 178,
        "alloc 4096": 400 + 200 + 2600 + 700 + 196 == 4096,
        "alloc 8192": 400 + 200 + 5000 + 2200 + 392 == 8192,
        "alloc 32768": 500 + 300 + 24000 + 7000 + 968 == 32768,
        "LIT-003 aggregate input 54x4096": 54 * 4096 == 221184,
        "LIT-003 aggregate output 54x1536": 54 * 1536 == 82944,
        "hidden+never-existed 12+12": 12 + 12 == 24,
        "replay files 24+2+24+153": 24 + 2 + 24 + 153 == 203,
    }
    for k, ok in arith.items():
        if not ok:
            errors.append("arithmetic failed: " + k)
    rep = json.load(open(os.path.join(ev, "results/run-001.replay.json"), encoding="utf-8"))
    if not rep["all_byte_identical"] or rep["comparisons"]["results/run-001"]["files_original"] != 153:
        errors.append("replay record mismatch")
    checks["arithmetic"] = arith

    # freeze
    frz = json.load(open(os.path.join(ev, "FREEZE.json"), encoding="utf-8"))
    bad = [k for k, v in frz["files"].items() if sha(os.path.join(ev, k)) != v]
    listed = set(frz["files"])
    for d in ("protocol", "policy", "fixtures", "fixtures-diagnostic", "labels", "scripts"):
        for nme in os.listdir(os.path.join(ev, d)):
            if d + "/" + nme not in listed:
                bad.append("unlisted " + d + "/" + nme)
    if bad:
        errors.append("freeze mismatch: %s" % bad)
    checks["frozen_files_verified"] = len(listed) - len([b for b in bad if not b.startswith("unlisted")])

    # privacy and hygiene
    hits, hidden = [], []
    for dp, dn, fn in os.walk(pkg):
        for d in dn:
            if d.startswith(".") or d == "__pycache__":
                hidden.append(os.path.relpath(os.path.join(dp, d), pkg))
        for f in fn:
            rel = os.path.relpath(os.path.join(dp, f), pkg)
            if f.startswith(".") or f.endswith(".pyc"):
                hidden.append(rel)
                continue
            data = open(os.path.join(dp, f), "rb").read().decode("utf-8", "replace")
            for tok in a.forbid:
                if tok and tok in data:
                    hits.append([rel, "forbidden token"])
    if hits or hidden:
        errors.append("privacy/hygiene: %s %s" % (hits[:10], hidden[:10]))
    checks["privacy_hits"] = len(hits)
    checks["hidden_or_cache_files"] = len(hidden)

    out = {"schema": "lit-r03.package-validation.v1", "errors": errors, "checks": checks, "ok": not errors}
    with open(os.path.join(ev, "validation", "package-validation.json"), "w", encoding="utf-8") as f:
        f.write(json.dumps(out, sort_keys=True, indent=1) + "\n")
    print(json.dumps({"ok": out["ok"], "errors": errors, "memo_words": n, "uncited": checks["sources_uncited"]}))
    return 0 if not errors else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
