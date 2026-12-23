#!/usr/bin/env python3
"""Run one scored LIT-R03 evaluation: verify the freeze, build 144 packets, score, controls, toys.

Usage:  python3 -I -S scripts/run_all.py --root <evaluation dir> --run-id run-001 [--allow-repair REPAIRS-ID]

Without --allow-repair every frozen file must match FREEZE.json. A repair run names its entry in
REPAIRS.md and records which frozen files differ from the freeze.
"""
import argparse
import hashlib
import json
import os
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import freeze as FZ  # noqa: E402


def sha_file(p):
    with open(p, "rb") as f:
        return hashlib.sha256(f.read()).hexdigest()


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", required=True)
    ap.add_argument("--run-id", required=True)
    ap.add_argument("--allow-repair", default=None)
    a = ap.parse_args(argv)
    root = os.path.abspath(a.root)
    frz = json.load(open(os.path.join(root, "FREEZE.json"), encoding="utf-8"))
    now = FZ.manifest(root)
    changed = sorted(k for k in set(now) | set(frz["files"]) if now.get(k) != frz["files"].get(k))
    if changed and not a.allow_repair:
        print(json.dumps({"refused": "frozen files changed", "files": changed}))
        return 3
    out = os.path.join(root, "results", a.run_id)
    if os.path.exists(out):
        print(json.dumps({"refused": "run directory exists", "run": a.run_id}))
        return 4
    os.makedirs(out)
    scripts = os.path.join(root, "scripts")
    steps = [
        ("build", ["lit_r03_harness.py", "--root", root, "--out", out]),
        ("score", ["score.py", "--root", root, "--run", out]),
        ("controls", ["controls.py", "--root", root, "--run", out]),
        ("toys", ["toy_lifecycle.py", "--root", root, "--run", out]),
    ]
    record = {"schema": "lit-r03.run.v1", "run_id": a.run_id,
              "python": sys.version.split()[0], "interpreter_flags": "-I -S -B",
              "freeze_sha256": sha_file(os.path.join(root, "FREEZE.json")),
              "repair": a.allow_repair, "files_changed_since_freeze": changed, "steps": []}
    for name, cmd in steps:
        p = subprocess.run([sys.executable, "-I", "-S", "-B", os.path.join(scripts, cmd[0])] + cmd[1:],
                           capture_output=True, text=True)
        record["steps"].append({"step": name, "script": "scripts/" + cmd[0], "exit": p.returncode,
                                "stdout": p.stdout.strip(),
                                "stderr_tail": p.stderr.strip()[-2000:].replace(root, "<root>")})
        if p.returncode != 0 and name != "build":
            break
    outputs = {}
    for dp, _dn, fn in os.walk(out):
        for n in sorted(fn):
            full = os.path.join(dp, n)
            rel = os.path.relpath(full, out)
            if rel.startswith("packets" + os.sep):
                continue
            outputs[rel] = sha_file(full)
    record["output_sha256"] = dict(sorted(outputs.items()))
    with open(os.path.join(out, "run-record.json"), "w", encoding="utf-8") as f:
        f.write(json.dumps(record, sort_keys=True, indent=1) + "\n")
    print(json.dumps({s["step"]: s["exit"] for s in record["steps"]}))
    return 0 if all(s["exit"] == 0 for s in record["steps"]) else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
