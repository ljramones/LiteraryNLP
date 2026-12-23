#!/usr/bin/env python3
"""Freeze manifest: sha256 of every protocol, policy, fixture, label and script file.
Written once before the first scored run. run_all.py refuses to score if any digest differs.

Usage:  python3 -I -S scripts/freeze.py --root <evaluation dir> --date YYYY-MM-DD
"""
import argparse
import hashlib
import json
import os
import sys

FROZEN_DIRS = ("protocol", "policy", "fixtures", "fixtures-diagnostic", "labels", "scripts")


def frozen_files(root):
    out = []
    for d in FROZEN_DIRS:
        base = os.path.join(root, d)
        for n in sorted(os.listdir(base)):
            p = os.path.join(base, n)
            if os.path.isfile(p) and not n.startswith(".") and not n.endswith(".pyc"):
                out.append(d + "/" + n)
    return out


def digest(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        h.update(f.read())
    return h.hexdigest()


def manifest(root):
    return {rel: digest(os.path.join(root, rel)) for rel in frozen_files(root)}


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", required=True)
    ap.add_argument("--date", required=True)
    a = ap.parse_args(argv)
    path = os.path.join(a.root, "FREEZE.json")
    if os.path.exists(path):
        print("FREEZE.json already exists; a freeze is written once", file=sys.stderr)
        return 2
    m = manifest(a.root)
    doc = {"schema": "lit-r03.freeze.v1", "frozen_on": a.date, "files": m,
           "note": "Written before the first scored run. Later repairs are versioned in REPAIRS.md with new run ids."}
    with open(path, "w", encoding="utf-8") as f:
        f.write(json.dumps(doc, sort_keys=True, indent=1) + "\n")
    print(json.dumps({"frozen_files": len(m)}))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
