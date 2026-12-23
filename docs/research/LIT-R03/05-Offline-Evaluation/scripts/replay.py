#!/usr/bin/env python3
"""Clean-directory replay. Copies only protocol/, policy/, scripts/ and FREEZE.json into a fresh
directory, regenerates fixtures and labels, re-runs the named run, and compares bytes.

Usage:  python3 -I -S scripts/replay.py --root <evaluation dir> --dest <new empty dir> --run-id run-001
"""
import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys


def sha_file(p):
    with open(p, "rb") as f:
        return hashlib.sha256(f.read()).hexdigest()


def tree(base):
    out = {}
    for dp, _dn, fn in os.walk(base):
        for n in fn:
            if n.endswith(".pyc") or n.startswith("."):
                continue
            full = os.path.join(dp, n)
            out[os.path.relpath(full, base)] = sha_file(full)
    return out


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", required=True)
    ap.add_argument("--dest", required=True)
    ap.add_argument("--run-id", required=True)
    a = ap.parse_args(argv)
    root, dest = os.path.abspath(a.root), os.path.abspath(a.dest)
    if os.path.exists(dest):
        print(json.dumps({"refused": "destination exists"}))
        return 2
    os.makedirs(dest)
    for d in ("protocol", "policy", "scripts"):
        shutil.copytree(os.path.join(root, d), os.path.join(dest, d),
                        ignore=shutil.ignore_patterns("__pycache__", "*.pyc", ".*"))
    shutil.copy2(os.path.join(root, "FREEZE.json"), os.path.join(dest, "FREEZE.json"))
    os.makedirs(os.path.join(dest, "results"))
    py = [sys.executable, "-I", "-S", "-B"]
    rep = {"schema": "lit-r03.replay.v1", "run_id": a.run_id, "steps": []}
    for cmd in (["make_fixtures.py", "--root", dest],
                ["validate_fixtures.py", "--root", dest],
                ["run_all.py", "--root", dest, "--run-id", a.run_id]):
        p = subprocess.run(py + [os.path.join(dest, "scripts", cmd[0])] + cmd[1:], capture_output=True, text=True)
        rep["steps"].append({"script": cmd[0], "exit": p.returncode})
    comparisons = {}
    for d in ("fixtures", "fixtures-diagnostic", "labels", os.path.join("results", a.run_id)):
        ta, tb = tree(os.path.join(root, d)), tree(os.path.join(dest, d))
        diff = sorted(k for k in set(ta) | set(tb) if ta.get(k) != tb.get(k))
        comparisons[d.replace(os.sep, "/")] = {"files_original": len(ta), "files_replay": len(tb),
                                               "byte_identical": not diff, "differing": diff[:50]}
    rep["comparisons"] = comparisons
    rep["all_byte_identical"] = all(c["byte_identical"] for c in comparisons.values()) and all(
        s["exit"] == 0 for s in rep["steps"])
    with open(os.path.join(root, "results", a.run_id + ".replay.json"), "w", encoding="utf-8") as f:
        f.write(json.dumps(rep, sort_keys=True, indent=1) + "\n")
    print(json.dumps({"all_byte_identical": rep["all_byte_identical"],
                      "steps": [s["exit"] for s in rep["steps"]],
                      "compared": {k: v["files_original"] for k, v in comparisons.items()}}))
    return 0 if rep["all_byte_identical"] else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
